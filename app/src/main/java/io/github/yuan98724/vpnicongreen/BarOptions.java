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
    static final int AUTO = 0, LEFT = 1, RIGHT = 2;
    static final BarOptions DEFAULT = new BarOptions(STACK | SPEED | BOTH, "HH:mm", "");
    static final BarOptions SAFE = new BarOptions(0, "HH:mm", "");
    private static final Pattern SLOT = Pattern.compile("[a-z][a-z0-9_]{0,47}");
    final int flags;
    final String format;
    final Map<String, Integer> sides;

    BarOptions(int flags, String format, String encoded) {
        this.flags = flags & 63;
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
        return new BarOptions(flags, format, b.toString());
    }

    BarOptions toggle(int flag, boolean value) {
        return new BarOptions(value ? flags | flag : flags & ~flag, format, encode());
    }

    BarOptions clock(String pattern) {
        return new BarOptions(flags | CLOCK, pattern, encode());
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
