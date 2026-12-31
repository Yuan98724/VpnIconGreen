package io.github.yuan98724.vpnicongreen;

import static io.github.yuan98724.vpnicongreen.Rules.*;
import java.util.Arrays;

public final class RuleTest {
    private static int count;
    private static void eq(Object expected, Object actual) {
        count++;
        if (!expected.equals(actual)) throw new AssertionError(count + " expected " + expected + " got " + actual);
    }
    private static void routeIs(int expected, Integer... networks) {
        eq(expected, route(Arrays.asList(networks)));
    }
    public static void main(String[] args) {
        routeIs(0);
        routeIs(0, WIFI, MOBILE);
        routeIs(0, VPN);
        routeIs(WIFI, VPN, WIFI, MOBILE);
        routeIs(MOBILE, VPN, MOBILE);
        routeIs(MOBILE, VPN | MOBILE, WIFI);
        routeIs(WIFI, VPN | WIFI, MOBILE);
        routeIs(0, VPN | WIRED, MOBILE);
        routeIs(0, VPN, WIRED);
        routeIs(WIFI, VPN | WIFI, VPN | MOBILE);
        routeIs(MOBILE, VPN | MOBILE, MOBILE);
        routeIs(0, MOBILE);
        for (int flags = 0; flags <= ALL; flags++) {
            Rules r = new Rules(0xff125678, 0xff345678, flags);
            for (int target : new int[]{WIFI,MOBILE,TYPE}) {
                for (int route : new int[]{0,WIFI,MOBILE}) {
                    boolean active = (flags & target) != 0 && route == (target == TYPE ? MOBILE : target);
                    eq(active ? r.light : 0, r.tint(target, route, false));
                    eq(active ? r.dark : 0, r.tint(target, route, true));
                }
            }
        }
        eq(GREEN, DEFAULTS.light);
        eq(GREEN, DEFAULTS.withColor(true, 0).light);
        eq(0xff000000, DEFAULTS.withColor(true, 0).dark);
        eq(WIFI | TYPE, DEFAULTS.withFlag(MOBILE, false).enabled);
        eq("#00ABEF", hex(parse(" #00aBeF ")));
        eq("#FFFFFF", hex(parse("ffffff")));
        for (String invalid : new String[]{"", "#123", "#00000000", "FF00FG", "0123456", "-FFFFF"}) {
            try { parse(invalid); throw new AssertionError(invalid); }
            catch (IllegalArgumentException expected) { count++; }
        }
        eq(WIFI, icon("wifi_signal", "wifi_group statusicons"));
        eq(MOBILE, icon("mobile_signal", "mobile_combo system_icons"));
        eq(MOBILE, icon("mobile_signal_2", "system_icon_area"));
        eq(TYPE, icon("network_type_text", "mobile_group signal_cluster"));
        eq(TYPE, icon("mobile_type", "mobile_group system_icons"));
        for (String id : new String[]{"vpn","wifi_out","mobile_in","battery","mobile_roaming","no_sim","clock"})
            eq(0, icon(id, "mobile_group system_icons"));
        for (String parent : new String[]{"qs_panel system_icons", "vpn system_icons", "notification_icon_area system_icons", "root"})
            eq(0, icon("wifi_icon", parent));
        System.out.println("PASS " + count + " rule checks");
    }
}
