package club.nankai.mc.mamizou.client.gui.taskeditor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 1: 结构化解析阶段单目标（保持与现有 JSON 兼容，不改 UI）。
 * <p>
 * 支持的类型：
 * - dialogue: {type:"dialogue", npc?:"...", times?:int}
 * - kill:     {type:"kill", target:"minecraft:zombie", count:int}
 * - collect:  {type:"collect", items:[{item:"...",count:int}, ...]} 兼容旧格式单 item/count
 * <p>
 * 未识别 / 解析失败：归入 Raw 模型（保留原 Map）。
 */
public final class ObjectiveModels {

    private ObjectiveModels() {
    }

    public static ObjectiveModel parse(Map<String, Object> map) {
        if (map == null || map.isEmpty()) {
            Raw r = new Raw();
            r.raw = new LinkedHashMap<>();
            return r;
        }
        Object t = map.get("type");
        if (!(t instanceof String ts)) {
            Raw r = new Raw();
            r.raw = map;
            return r;
        }
        switch (ts) {
            case "dialogue" -> {
                Dialogue d = new Dialogue();
                Object npc = map.get("npc");
                if (npc instanceof String s) d.npcOverride = s;
                Object npcId = map.get("npc_id");
                if (d.npcOverride.isBlank() && npcId instanceof String s2) d.npcOverride = s2;
                Object times = map.get("times");
                if (times instanceof Number n) d.times = Math.max(1, n.intValue());
                return d;
            }
            case "kill" -> {
                Kill k = new Kill();
                Object target = map.get("target");
                if (target instanceof String s) k.target = s;
                Object cnt = map.get("count");
                if (cnt instanceof Number n) k.count = Math.max(1, n.intValue());
                return k;
            }
            case "collect" -> {
                Collect c = new Collect();
                Object items = map.get("items");
                if (items instanceof List<?> list) {
                    for (Object o : list) {
                        if (o instanceof Map<?, ?> mm) {
                            Map<String, Object> em = (Map<String, Object>) mm;
                            Collect.CollectItem ci = new Collect.CollectItem();
                            Object id = em.get("item");
                            if (id instanceof String s) ci.itemId = s;
                            Object co = em.get("count");
                            if (co instanceof Number n) ci.count = Math.max(1, n.intValue());
                            c.items.add(ci);
                        }
                    }
                } else {
                    Collect.CollectItem ci = new Collect.CollectItem();
                    Object id = map.get("item");
                    if (id instanceof String s) ci.itemId = s;
                    Object co = map.get("count");
                    if (co instanceof Number n) ci.count = Math.max(1, n.intValue());
                    c.items.add(ci);
                }
                return c;
            }
            default -> {
                Raw r = new Raw();
                r.raw = map;
                return r;
            }
        }
    }

    /* ----------- 工具：深拷贝 ----------- */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> deepCopy(Map<String, Object> in) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (in == null) return out;
        for (var e : in.entrySet()) {
            Object v = e.getValue();
            if (v instanceof Map<?, ?> mm) {
                out.put(e.getKey(), deepCopy((Map<String, Object>) mm));
            } else if (v instanceof List<?> list) {
                List<Object> nl = new ArrayList<>();
                for (Object x : list) {
                    if (x instanceof Map<?, ?> xm) nl.add(deepCopy((Map<String, Object>) xm));
                    else nl.add(x);
                }
                out.put(e.getKey(), nl);
            } else {
                out.put(e.getKey(), v);
            }
        }
        return out;
    }

    /* ----------- 基础接口 ----------- */
    public sealed interface ObjectiveModel permits Dialogue, Kill, Collect, Raw {
        String type();

        Map<String, Object> toMap();  // 序列化回存储层
    }

    /* ----------- Dialogue ----------- */
    public static final class Dialogue implements ObjectiveModel {
        public String npcOverride = "";
        public int times = 1;

        @Override
        public String type() {
            return "dialogue";
        }

        @Override
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", "dialogue");
            if (npcOverride != null && !npcOverride.isBlank()) m.put("npc", npcOverride);
            m.put("times", Math.max(1, times));
            return m;
        }
    }

    /* ----------- Kill ----------- */
    public static final class Kill implements ObjectiveModel {
        public String target = "minecraft:zombie";
        public int count = 1;

        @Override
        public String type() {
            return "kill";
        }

        @Override
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", "kill");
            m.put("target", target == null || target.isBlank() ? "minecraft:zombie" : target);
            m.put("count", Math.max(1, count));
            return m;
        }
    }

    /* ----------- Collect ----------- */
    public static final class Collect implements ObjectiveModel {
        public final List<CollectItem> items = new ArrayList<>();

        @Override
        public String type() {
            return "collect";
        }

        @Override
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", "collect");
            List<Map<String, Object>> arr = new ArrayList<>();
            for (CollectItem it : items) {
                if (it.itemId == null || it.itemId.isBlank()) continue;
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("item", it.itemId);
                entry.put("count", Math.max(1, it.count));
                arr.add(entry);
            }
            m.put("items", arr);
            return m;
        }

        public static final class CollectItem {
            public String itemId = "minecraft:stone";
            public int count = 1;
        }
    }

    public static final class Raw implements ObjectiveModel {
        public Map<String, Object> raw = new LinkedHashMap<>();

        @Override
        public String type() {
            Object t = raw.get("type");
            return t instanceof String s ? s : "raw";
        }

        @Override
        public Map<String, Object> toMap() {
            return deepCopy(raw);
        }
    }
}