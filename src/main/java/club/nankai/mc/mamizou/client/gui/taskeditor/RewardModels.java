package club.nankai.mc.mamizou.client.gui.taskeditor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 1: 奖励结构化解析（支持多条，兼容旧单条写法）
 * <p>
 * 标准保存格式（后续 UI 使用）：
 * { "_list":[ {type:"item",item:"minecraft:diamond",count:1}, {...} ] }
 * <p>
 * 兼容：
 * { "type":"item", "item":"minecraft:stone", "count":1 }
 */
public final class RewardModels {
    private RewardModels() {
    }

    /**
     * 解析 reward Map 为列表。
     *
     * @param reward 存储层 Map
     */
    public static List<RewardEntry> parseRewardMap(Map<String, Object> reward) {
        List<RewardEntry> list = new ArrayList<>();
        if (reward == null || reward.isEmpty()) return list;

        if (reward.containsKey("_list")) {
            Object l = reward.get("_list");
            if (l instanceof List<?> rawList) {
                for (Object o : rawList) {
                    if (o instanceof Map<?, ?> mm) {
                        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) mm;
                        list.add(RewardEntry.fromMap(m));
                    }
                }
            }
        } else if (reward.containsKey("type")) {
            list.add(RewardEntry.fromMap(reward));
        }
        return list;
    }

    /**
     * 序列化列表 -> 统一 Map 形式（永远使用 _list）
     */
    public static Map<String, Object> toRewardMap(List<RewardEntry> entries) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> arr = new ArrayList<>();
        for (RewardEntry e : entries) {
            if (e.type == null || e.type.isBlank()) continue;
            arr.add(e.toMap());
        }
        out.put("_list", arr);
        return out;
    }

    public static final class RewardEntry {
        public String type = "item";          // item/xp/command
        public String itemId = "minecraft:stone";
        public int count = 1;                 // item 或 xp 的数值
        public String cmd = "";
        public boolean asPlayer = false;

        public static RewardEntry fromMap(Map<String, Object> map) {
            RewardEntry r = new RewardEntry();
            if (map == null) return r;
            Object t = map.get("type");
            if (t instanceof String s) r.type = s;
            switch (r.type) {
                case "item" -> {
                    Object item = map.get("item");
                    if (item instanceof String s) r.itemId = s;
                    Object cnt = map.get("count");
                    if (cnt instanceof Number n) r.count = Math.max(1, n.intValue());
                }
                case "xp" -> {
                    Object v = map.get("value");
                    if (v instanceof Number n) r.count = Math.max(1, n.intValue());
                }
                case "command" -> {
                    Object c = map.get("cmd");
                    if (c instanceof String s) r.cmd = s;
                    Object ap = map.get("as_player");
                    if (ap instanceof Boolean b) r.asPlayer = b;
                }
            }
            return r;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", type);
            switch (type) {
                case "item" -> {
                    m.put("item", itemId == null || itemId.isBlank() ? "minecraft:stone" : itemId);
                    m.put("count", Math.max(1, count));
                }
                case "xp" -> m.put("value", Math.max(1, count));
                case "command" -> {
                    m.put("cmd", cmd == null ? "" : cmd);
                    m.put("as_player", asPlayer);
                }
            }
            return m;
        }
    }
}