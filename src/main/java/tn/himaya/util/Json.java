package tn.himaya.util;

import java.util.Locale;

/** Mini constructeur JSON (aucune dépendance externe). */
public final class Json {
    private Json() {}

    public static String q(String s) {
        if (s == null) return "null";
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    public static String n(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return "null";
        return String.format(Locale.ROOT, "%.5f", d);
    }

    public static Obj obj() { return new Obj(); }
    public static Arr arr() { return new Arr(); }

    public static final class Obj {
        private final StringBuilder sb = new StringBuilder("{");
        private boolean first = true;

        private Obj key(String k) {
            if (!first) sb.append(',');
            first = false;
            sb.append(q(k)).append(':');
            return this;
        }

        public Obj put(String k, String v) { key(k); sb.append(q(v)); return this; }
        public Obj put(String k, double v) { key(k); sb.append(n(v)); return this; }
        public Obj put(String k, long v) { key(k); sb.append(v); return this; }
        public Obj put(String k, boolean v) { key(k); sb.append(v); return this; }
        public Obj putNull(String k) { key(k); sb.append("null"); return this; }
        public Obj raw(String k, String json) { key(k); sb.append(json); return this; }
        public String build() { return sb.toString() + "}"; }
    }

    public static final class Arr {
        private final StringBuilder sb = new StringBuilder("[");
        private boolean first = true;

        public Arr raw(String json) {
            if (!first) sb.append(',');
            first = false;
            sb.append(json);
            return this;
        }

        public Arr add(long v) { return raw(Long.toString(v)); }
        public String build() { return sb.toString() + "]"; }
    }
}
