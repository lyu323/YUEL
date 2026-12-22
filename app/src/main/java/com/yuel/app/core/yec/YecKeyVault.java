package com.yuel.app.core.yec;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.ByteBuffer;
import java.security.KeyStore;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Keystore 主密钥锚 + 内容密钥封装（Keystore 密钥不可导出，故封装随机内容密钥）。 */
public final class YecKeyVault {
    private static final String ALIAS = "yuel_yec_master", PREF = "yuel_yec_vault";
    private static final String K_WRAPPED = "wrapped", K_NONCE = "nonce", K_SALT = "salt", K_RAW = "raw";
    private static final String K_EPOCH = "epoch";
    private static volatile byte[] cached = null;
    private static volatile String mode = "未初始化";

    private YecKeyVault() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static SecretKey master() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(ALIAS)) {
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).setRandomizedEncryptionRequired(true).build());
            kg.generateKey();
        }
        return (SecretKey) ks.getKey(ALIAS, null);
    }

    /** 安装级固定身份（HKDF 派生，不随进程变化） */
    public static String identity(Context c) {
        SharedPreferences p = prefs(c);
        String s = p.getString(K_SALT, "");
        if (s.isEmpty()) {
            byte[] r = new byte[16]; new SecureRandom().nextBytes(r);
            s = Base64.encodeToString(r, Base64.NO_WRAP);
            p.edit().putString(K_SALT, s).apply();
        }
        byte[] id = YecCipher.hkdf(Base64.decode(s, Base64.NO_WRAP),
                "yuel-identity-salt".getBytes(), "yuel-identity-v1".getBytes(), 16);
        return YecCipher.hex(id).substring(0, Math.min(16, YecCipher.hex(id).length()));
    }

    public static synchronized byte[] contentKey(Context c) {
        if (cached != null) return cached;
        try {
            SharedPreferences p = prefs(c);
            String wrapped = p.getString(K_WRAPPED, "");
            String nonce = p.getString(K_NONCE, "");
            if (wrapped.isEmpty() || nonce.isEmpty()) {
                byte[] raw = new byte[YecCipher.KEY_LEN];
                new SecureRandom().nextBytes(raw);
                Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
                ci.init(Cipher.ENCRYPT_MODE, master());
                byte[] iv = ci.getIV();
                byte[] enc = ci.doFinal(raw);
                p.edit().putString(K_WRAPPED, Base64.encodeToString(enc, Base64.NO_WRAP))
                        .putString(K_NONCE, Base64.encodeToString(iv, Base64.NO_WRAP)).apply();
                cached = raw; mode = "keystore-aes256-gcm";
                return cached;
            }
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.DECRYPT_MODE, master(),
                    new GCMParameterSpec(128, Base64.decode(nonce, Base64.NO_WRAP)));
            cached = ci.doFinal(Base64.decode(wrapped, Base64.NO_WRAP));
            mode = "keystore-aes256-gcm";
            return cached;
        } catch (Exception e) {
            // 极少数 ROM Keystore 不可用：降级为应用私有随机密钥（仍不走明文传输）
            SharedPreferences p = prefs(c);
            String raw = p.getString(K_RAW, "");
            if (raw.isEmpty()) {
                byte[] r = new byte[YecCipher.KEY_LEN]; new SecureRandom().nextBytes(r);
                raw = Base64.encodeToString(r, Base64.NO_WRAP);
                p.edit().putString(K_RAW, raw).apply();
            }
            cached = Base64.decode(raw, Base64.NO_WRAP);
            mode = "keystore-degraded-private";
            return cached;
        }
    }

    /** 3.1.0 安装纪元：重装 / 清数据后必变，用于隔离防重放窗口，杜绝序号回退造成的永久拒收死锁。 */
    public static synchronized String epoch(Context c) {
        SharedPreferences p = prefs(c);
        String e = p.getString(K_EPOCH, "");
        if (e.isEmpty()) {
            byte[] r = new byte[8]; new SecureRandom().nextBytes(r);
            e = YecCipher.hex(r);
            p.edit().putString(K_EPOCH, e).apply();
        }
        return e;
    }
    /** 实时通话媒体帧专用会话密钥（由局域网协议密钥 HKDF 派生，双方一致） */
    public static byte[] voipKey() {
        return YecCipher.hkdf(lanKey(), "yuel-voip-salt-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                "yuel-voip-aes256gcm-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8), YecCipher.KEY_LEN);
    }
    /** 控制包/信令防篡改 MAC 密钥 */
    public static byte[] macKey() {
        return YecCipher.hkdf(lanKey(), "yuel-mac-salt-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                "yuel-mac-hmacsha256-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8), YecCipher.KEY_LEN);
    }

    /** 局域网协议级共享会话密钥：所有 YUEL 安装一致，仅用于跨设备 msg 域封装。
     *  设备本地 contentKey 仍由 AndroidKeyStore 保管，用于本地封装与自检，二者职责分离。 */
    public static byte[] lanKey() {
        return YecCipher.hkdf("YUEL/2.2.0-LAN-PROTOCOL-IKM".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                "yuel-lan-salt-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                "yuel-lan-msg-aes256gcm-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                YecCipher.KEY_LEN);
    }

    public static String mode(Context c) { contentKey(c); return mode; }
    public static String status(Context c) {
        return "YecKeyVault · 主密钥 " + mode(c) + " · 身份 " + identity(c)
                + " · 局域网共享密钥 " + (lanKey().length == YecCipher.KEY_LEN ? "就绪" : "异常")
                + " · 安装纪元 " + epoch(c) + " · 通话密钥 " + (voipKey().length == 32 ? "就绪" : "异常");
    }
}
