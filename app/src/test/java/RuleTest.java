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
        for (int flags = 0; flags <= ALL; flags++) {
            for (int target : new int[]{WIFI,MOBILE,TYPE}) {
                Rules r = new Rules(0xff124578, 0xff781234, flags);
                eq((target & flags) == 0 ? 0 : r.light, r.tint(target, VPN, false));
                eq((target & flags) == 0 ? 0 : r.dark, r.tint(target, VPN, true));
            }
        }
        for (String s : new String[]{"mobile_type_single","mobile_special_5g","mobile_5ga","mobile_type_plus"})
            eq(TYPE, icon(s, "mobile_signal_container miuistatusiconcontainer"));
        for (String s : new String[]{"wifi_standard","wifi_standard_num","wifi_version","wifi_standard_icon"})
            eq(WIFI, icon(s, "wifi_group status_bar_contents"));
        for (String s : new String[]{"HH:mm:ss","E HH:mm","M月d日 HH:mm","a h:mm","HH '时' mm"})
            eq(true, BarOptions.validFormat(s));
        for (String s : new String[]{"", "xxx?", "invalid!", "HH:mm '", "HH:mm\nss", " "})
            eq(false, BarOptions.validFormat(s));
        BarOptions o = BarOptions.DEFAULT;
        eq(true, o.has(BarOptions.BOTH));
        eq(true, o.has(BarOptions.SPEED));
        eq(true, o.has(BarOptions.STACK));
        eq(1000L, o.cadence());
        eq(0L, BarOptions.SAFE.cadence());
        eq(60000L, BarOptions.SAFE.clock("HH:mm").cadence());
        eq(1000L, BarOptions.SAFE.clock("HH:mm:ss").cadence());
        for (int flag = 1; flag <= 32; flag *= 2) {
            eq(true, o.toggle(flag, true).has(flag));
            eq(false, o.toggle(flag, false).has(flag));
        }
        o = o.pin("notifications",2).pin("notification_1",1).pin("wifi",1).pin("clock",2);
        eq(1, o.side("notification_1"));
        eq(2, o.side("notification_2"));
        eq(2, o.pin("notification_1", 0).side("notification_1"));
        eq(0, o.pin("wifi",0).side("wifi"));
        eq(1, new BarOptions(o.flags,o.format,o.encode()).side("wifi"));
        eq(2, new BarOptions(o.flags,o.format,o.encode()).side("clock"));
        eq(0, o.pin("a,b",1).side("a,b"));
        eq(0, new BarOptions(255,"bad!", "9wifi,1invalid-name,2,").sides.size());
        eq("HH:mm", new BarOptions(0,"invalid!",null).format);
        eq(true, new BarOptions(11,"HH:mm","").ring());
        eq(false, BarOptions.SAFE.ring());
        BarOptions.Tune slider = BarOptions.Tune.BASE.with(0, -21).with(1, 9).with(2, 125)
                .with(3, 86).with(4, 6).with(5, 2).with(6, 7).with(7, 0xff345678).with(8, 0xff865432).with(9, 12);
        BarOptions custom = o.tune("network_speed", slider).tune("battery", slider.with(0, 12))
                .toggle(BarOptions.STOCK_BATTERY,true).pin("alarm_clock", 2).clock("HH:mm");
        BarOptions copy = new BarOptions(custom.flags, custom.format, custom.encode(), custom.serializeStyles());
        for (int i=0;i<10;i++) eq(slider.get(i), copy.style("network_speed").get(i));
        eq(false, copy.ring());
        eq(12, copy.style("battery").get(0));
        eq(-21, copy.style("network_speed").get(0));
        eq(0, copy.style("mobile").get(0));
        eq(1, copy.tune("battery",BarOptions.Tune.BASE).styles.size());
        eq(0, new BarOptions(11,"HH:mm","", "a=b;bad/key=1;mobile=1,2,3,4,5,6,7,8,9,error").styles.size());
        eq(160, slider.with(0,200).get(0));
        eq(50, slider.with(2,-5000).get(2));
        eq(0, slider.with(7,0).get(7));
        eq(3, slider.with(4,1).get(4));
        eq(2, slider.with(5,17).get(5));
        eq(0xff345678, copy.tune("notifications", slider).style("notification_3").get(7));
        BarOptions saved = new BarOptions(11,"HH:mm","","battery=0,0,120,94,4,2,0,0,0,0;network_speed=3,0,90,100,4,2,0,-65536,0,0;");
        eq(49,saved.style("battery").get(10));
        eq(120,saved.style("battery").get(2));
        eq(2,saved.style("network_speed").get(5));
        eq(0xffff0000,saved.style("network_speed").get(7));
        eq(25,new BarOptions(11,"HH:mm","","battery=0,0,100,100,5,1,0,0,0,0;").style("battery").get(10));
        BarOptions.Tune battery = slider.with(10,50).with(11,3).with(12,0xff12fedd).with(13,0xfffe8911);
        BarOptions round = new BarOptions(11,"HH:mm","",saved.tune("battery",battery).serializeStyles());
        for (int i=0;i<14;i++) eq(battery.get(i),round.style("battery").get(i));
        eq(16,battery.with(10,0).get(10));
        eq(70,battery.with(10,999).get(10));
        eq(3,battery.with(11,999).get(11));
        eq(0,battery.with(12,0).get(12));
        eq(0xff000000,battery.with(13,0xff000000).get(13));
        BarOptions.Rate rate = new BarOptions.Rate();
        rate.sample(1000,0,100);
        eq("↑ —", rate.up);
        rate.sample(1512,1048576,600);
        eq("↑ 1.0 K/s", rate.up);
        eq("↓ 2.0 M/s", rate.down);
        rate.sample(1512,1048576,2600);
        eq("↑ 0 B/s", rate.up);
        rate.sample(1512,1,3600);
        eq("↓ —", rate.down);
        rate.sample(-1,-1,4600);
        eq("↑ —", rate.up);
        rate.sample(2,1,5600);
        eq("↓ —", rate.down);
        rate.sample(1026,2049,7600);
        eq("↑ 512 B/s", rate.up);
        eq("↓ 1.0 K/s", rate.down);
        System.out.println("PASS " + count + " rule checks");
    }
}
