package io.github.yuan98724.vpnicongreen;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Immutable SystemUI options. Shared validation for the editor, provider and renderer. */
final class BarOptions {
    static final int STACK = 1, SPEED = 2, DOWN_FIRST = 4, BOTH = 8, CLOCK = 16, INVERT_SIM = 32;
    static final int STOCK_BATTERY = 64;
    static final int AUTO = 0, LEFT = 1, RIGHT = 2;
    static final BarOptions DEFAULT = new BarOptions(STACK | SPEED | BOTH, "HH:mm", "");
    static final BarOptions SAFE = new BarOptions(STOCK_BATTERY, "HH:mm", "");
    private static final Pattern SLOT = Pattern.compile("[a-z][a-z0-9_]{0,47}");
    final int flags;
    final String format;
    final Map<String, Integer> sides;

    // Existing installs have no bit 64. Opt out of the ring explicitly, preserving older flags.
    boolean ring() { return !has(STOCK_BATTERY); }

    static final class Tune {
        static final int X=0, Y=1, SIZE=2, FONT=3, WEIGHT=4, LOOK=5, ORDER=6, UP=7, DOWN=8, GAP=9;
        static final int STROKE=10, FAMILY=11, NUMBER_COLOR=12, RING_COLOR=13;
        private static final int[] MIN = {-160,-16,50,55,3,0,-50,0,0,-15,16,0,0,0};
        private static final int[] MAX = {160,16,180,165,9,2,50,0,0,35,70,3,0,0};
        static final Tune BASE = new Tune(new int[]{0,0,100,100,5,0,0,0,0,0,38,0,0,0});
        private final int[] values;
        private Tune(int[] fields) { values = fields; }
        int get(int i) { return values[i]; }
        float scale() { return get(SIZE) / 100f; }
        float font() { return get(FONT) / 100f; }
        Tune with(int index, int value) {
            int[] next = values.clone();
            next[index] = index == UP || index == DOWN || index == NUMBER_COLOR || index == RING_COLOR ? (value == 0 ? 0 : 0xff000000 | value)
                    : Math.max(MIN[index], Math.min(MAX[index], value));
            return new Tune(next);
        }
        boolean standard() { return java.util.Arrays.equals(values, BASE.values); }
        static Tune parse(String raw) {
            String[] input = raw.split(",", -1);
            if (input.length != 10 && input.length != MIN.length) return BASE;
            Tune t = BASE;
            try {
                for (int i=0; i<input.length; i++) t = t.with(i, Integer.parseInt(input[i]));
            } catch (NumberFormatException invalid) { return BASE; }
            return t;
        }
        void write(StringBuilder out) {
            for (int i=0; i<values.length; i++) {
                if (i > 0) out.append(',');
                out.append(values[i]);
            }
        }
    }

    final Map<String,Tune> styles;
    Tune style(String key) {
        Tune selected = styles.get(key);
        if (selected == null && key.startsWith("notification_")) selected = styles.get("notifications");
        return selected == null ? Tune.BASE : selected;
    }
    BarOptions tune(String key, Tune t) {
        Map<String,Tune> updated = new LinkedHashMap<>(styles);
        if (t.standard()) updated.remove(key);
        else if (validSlot(key) && (updated.size() < 256 || updated.containsKey(key))) updated.put(key,t);
        return new BarOptions(flags, format, encode(), updated);
    }
    String serializeStyles() {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String,Tune> e : styles.entrySet()) {
            out.append(e.getKey()).append('=');
            e.getValue().write(out);
            out.append(';');
        }
        return out.toString();
    }
    private static Map<String,Tune> readStyles(String raw) {
        Map<String,Tune> parsed = new LinkedHashMap<>();
        if (raw != null && raw.length() <= 32768) {
            for (String row : raw.split(";")) {
                int sep = row.indexOf('=');
                if (sep < 1 || parsed.size() >= 256) continue;
                String key = row.substring(0, sep);
                if (!validSlot(key)) continue;
                String payload = row.substring(sep + 1);
                Tune value = Tune.parse(payload);
                // Pre-205 batteries used the generic appearance selector for three ring widths.
                if (key.equals("battery") && value.get(Tune.LOOK) != 0 && payload.split(",",-1).length == 10)
                    value = value.with(Tune.STROKE, value.get(Tune.LOOK) == 1 ? 25 : 49).with(Tune.LOOK,0);
                if (!value.standard()) parsed.put(key, value);
            }
        }
        return parsed;
    }
    BarOptions(int flags, String format, String encoded) {
        this(flags, format, encoded, Collections.emptyMap());
    }
    BarOptions(int flags, String format, String encoded, String raw) {
        this(flags, format, encoded, readStyles(raw));
    }
    private BarOptions(int flags, String format, String encoded, Map<String,Tune> styles) {
        this.styles = Collections.unmodifiableMap(styles);
        this.flags = flags & 127;
        this.format = validFormat(format) ? format : "HH:mm";
        Map<String, Integer> parsed = new LinkedHashMap<>();
        if (encoded != null && encoded.length() <= 8192) {
            for (String item : encoded.split(",")) {
                if (item.length() < 2 || parsed.size() >= 128) continue;
                String key = item.substring(1);
                if (validSlot(key) && (item.charAt(0) == '1' || item.charAt(0) == '2'))
                    parsed.put(key, item.charAt(0) - '0');
            }
        }
        sides = Collections.unmodifiableMap(parsed);
    }

    static boolean validSlot(String slot) {
        return slot != null && SLOT.matcher(slot).matches();
    }

    boolean has(int flag) { return (flags & flag) != 0; }

    int side(String slot) {
        Integer v = sides.get(slot);
        if (v == null && slot.startsWith("notification_")) v = sides.get("notifications");
        return v == null ? AUTO : v;
    }

    String encode() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String,Integer> e : sides.entrySet())
            b.append(e.getValue()).append(e.getKey()).append(',');
        return b.toString();
    }

    BarOptions pin(String slot, int side) {
        Map<String,Integer> map = new LinkedHashMap<>(sides);
        map.remove(slot);
        StringBuilder b = new StringBuilder();
        if (side != AUTO && validSlot(slot)) b.append(side).append(slot).append(',');
        for (Map.Entry<String,Integer> e : map.entrySet())
            b.append(e.getValue()).append(e.getKey()).append(',');
        return new BarOptions(flags, format, b.toString(), styles);
    }

    BarOptions toggle(int flag, boolean value) {
        return new BarOptions(value ? flags | flag : flags & ~flag, format, encode(), styles);
    }

    BarOptions clock(String pattern) {
        return new BarOptions(flags | CLOCK, pattern, encode(), styles);
    }

    static boolean validFormat(String pattern) {
        if (pattern == null || pattern.trim().isEmpty() || pattern.length() > 40
                || pattern.contains("\n") || pattern.contains("\r")) return false;
        try {
            String sample = new SimpleDateFormat(pattern, Locale.SIMPLIFIED_CHINESE).format(new Date());
            return !sample.trim().isEmpty() && sample.length() <= 32;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    String time(long millis) {
        try {
            return new SimpleDateFormat(format, Locale.SIMPLIFIED_CHINESE).format(new Date(millis));
        } catch (IllegalArgumentException invalid) {
            return new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(millis));
        }
    }

    long cadence() {
        if (has(SPEED) || (has(CLOCK) && (format.contains("s") || format.contains("S")))) return 1000;
        return has(CLOCK) ? 60000 : 0;
    }

    static final class Rate {
        private long tx = -1, rx, at;
        String up = "↑ —", down = "↓ —";

        void sample(long sent, long received, long now) {
            if (sent < 0 || received < 0 || tx < 0 || now <= at || sent < tx || received < rx) {
                up = "↑ —";
                down = "↓ —";
            } else {
                up = "↑ " + human((sent - tx) * 1000.0 / (now - at));
                down = "↓ " + human((received - rx) * 1000.0 / (now - at));
            }
            tx = sent < 0 || received < 0 ? -1 : sent;
            rx = received;
            at = now;
        }

        static String human(double rate) {
            int i = 0;
            while (rate >= 1024 && i < 3) { rate /= 1024; i++; }
            String number = i > 0 && rate < 10 ? String.format(Locale.ROOT, "%.1f", rate)
                    : Long.toString(Math.round(rate));
            return number + " " + new String[]{"B", "K", "M", "G"}[i] + "/s";
        }
    }
}
