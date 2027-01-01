package io.github.yuan98724.vpnicongreen;

import java.util.Locale;

/** Pure decisions shared between the preview, SystemUI and host tests. */
final class Rules {
    static final int WIFI = 1, MOBILE = 2, TYPE = 4, ALL = WIFI | MOBILE | TYPE;
    static final int VPN = 8, WIRED = 16;
    static final int GREEN = 0xff4caf50;
    static final Rules DEFAULTS = new Rules(GREEN, GREEN, ALL);

    final int light, dark, enabled;

    Rules(int light, int dark, int enabled) {
        this.light = light | 0xff000000;
        this.dark = dark | 0xff000000;
        this.enabled = enabled & ALL;
    }

    Rules withColor(boolean night, int color) {
        return new Rules(night ? light : color, night ? color : dark, enabled);
    }

    Rules withFlag(int flag, boolean value) {
        return new Rules(light, dark, value ? enabled | flag : enabled & ~flag);
    }

    // A zero result leaves Android's own rendering in control.
    int tint(int icon, int route, boolean night) {
        if ((enabled & icon) == 0) return 0;
        if (route != VPN && (route == WIFI ? icon != WIFI : route != MOBILE || icon == WIFI)) return 0;
        return night ? dark : light;
    }

    static int route(Iterable<Integer> networks) {
        int vpn = 0, physical = 0;
        for (int network : networks) {
            if ((network & VPN) != 0) vpn |= network;
            else physical |= network;
        }
        if (vpn == 0) return 0;
        // Some ROMs report the VPN underlay directly. Others expose it separately.
        int via = (vpn & (WIFI | MOBILE | WIRED)) == 0 ? physical : vpn;
        if ((via & WIFI) != 0) return WIFI;
        return (via & MOBILE) != 0 ? MOBILE : 0;
    }

    static int parse(String text) {
        String s = text.trim();
        if (!s.matches("#?[a-fA-F0-9]{6}")) throw new IllegalArgumentException();
        return Integer.parseInt(s.substring(s.length() - 6), 16) | 0xff000000;
    }

    static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xffffff);
    }

    // Match an individual leaf, never a whole status bar group or a notification.
    static int icon(String name, String ancestors) {
        if (ancestors.contains("notification") || ancestors.contains("quick_settings")
                || ancestors.contains("qs_panel") || ancestors.contains("vpn")
                || ancestors.contains("shade_header")) return 0;
        if (!(ancestors.contains("system_icon_area") || ancestors.contains("system_icons")
                || ancestors.contains("statusicons") || ancestors.contains("status_icons")
                || ancestors.contains("signal_cluster") || ancestors.contains("statusiconcontainer")
                || ancestors.contains("status_bar_contents"))) return 0;
        switch (name) {
            case "wifi_standard_num": case "wifi_standard_number": case "wifi_sign":
            case "wifi_standard_image": case "wifi_standard_textview": case "wifi_standard_label":
            case "wifi_standard": case "wifi_standard_icon": case "wifi_standard_text":
            case "wifi_generation": case "wifi_number": case "wifi_type": case "wifi_standard_view":
            case "wifi_version": case "wifi_type_icon": case "wifi_badge": case "wifi_signal_standard":
            case "wifi": case "wifi_signal": case "wifi_icon": case "wifi_signal_icon":
            case "wlan_signal": case "wlan_icon": case "wifi_strength":
                return WIFI;
            case "mobile_signal": case "mobile_signal_icon": case "mobile_signal_1":
            case "mobile_signal_2": case "mobile_signal1": case "mobile_signal2":
            case "cellular_signal": case "mobile_strength": case "mobile_icon":
            case "phone_signal": case "signal_icon": case "mobile_signal_single":
            case "mobile_signal_dual": case "mobile_signal_dual_1": case "mobile_signal_dual_2":
                return MOBILE;
            case "mobile_special_5ga": case "mobile_special_5g_a": case "mobile_type_5g":
            case "mobile_5g_plus": case "mobile_network_type_icon": case "mobile_type_plus":
            case "mobile_special_5g": case "mobile_5g": case "mobile_5ga": case "mobile_5g_a":
            case "mobile_network_type_single": case "mobile_type_single_text":
            case "mobile_type": case "mobile_type_icon": case "mobile_type_text":
            case "mobile_type_single": case "mobile_type_left": case "mobile_type_right":
            case "mobile_type_1": case "mobile_type_2": case "network_type":
            case "network_type_icon": case "network_type_text": case "mobile_network_type":
            case "data_type": case "mobile_type_image": case "mobile_type_label":
                return TYPE;
            case "icon": case "signal": case "":
                if (ancestors.contains("wifi_group") || ancestors.contains("wifi_combo")) return WIFI;
                if (ancestors.contains("mobile_type_container")) return TYPE;
                if (!name.isEmpty() && ancestors.contains("mobile_group")) return MOBILE;
                break;
        }
        return 0;
    }
}
