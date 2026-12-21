package com.yuel.app.core.yus;

import java.util.ArrayList;
import java.util.List;

/** YU盾 报告容器：每项含标题、明细、权重与告警标记。 */
public final class YuShieldReport {
    public static final class Item {
        public final String title, detail;
        public final int weight, level;
        public Item(String t, String d, int w, int l) { title=t; detail=d; weight=w; level=l; }
    }
    private final List<Item> items = new ArrayList<>();
    public void add(String t, String d, int level) {
        items.add(new Item(t, com.yuel.app.core.yec.YecStabilityGuard.limitText(d),
                YuShieldPolicy.levelWeight(level), level));
    }
    public List<Item> items() { return new ArrayList<>(items); }
    public int size() { return items.size(); }
    public String brief() {
        int score = 0;
        for (Item i : items) score += i.weight;
        return "YU盾 报告 " + items.size() + " 项 · 风险权重 " + score;
    }
}
