package io.github.yuan98724.vpnicongreen;

import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import java.util.TreeSet;
import static io.github.yuan98724.vpnicongreen.IconTracker.id;

/** Read the display slots without changing IconManager's child indexes or subscription bindings. */
final class BarSlots {
    static final class Item {
        final View view;
        final String key;
        final View signal, generation;
        final SignalGlyph glyph;
        final ArrayList<View> badges = new ArrayList<>();
        boolean hasServiceMarker;
        int x, y, w, h;
        float alpha;
        boolean showing;

        Item(View v, String key) {
            view = v;
            this.key = key;
            boolean wifi = key.equals("wifi");
            View badge = wifi ? wirelessPart(v, true) : null;
            View radio = wifi ? wirelessPart(v, false) : null;
            boolean pair = badge != null && radio != null && pairOnly(v, radio, badge);
            generation = pair ? badge : null;
            signal = key.equals("mobile") ? leaf(v, Rules.MOBILE) : pair ? radio : wifi ? wifiLeaf(v) : null;
            glyph = signal == null ? null : new SignalGlyph(signal, wifi);
            if (!wifi && signal != null) collectBadges(v);
        }

        // Some OS4 builds draw a second "A" or "+" as a separate badge.
        private void collectBadges(View v) {
            if (v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0) return;
            if (v instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) v;
                for (int i = 0; i < group.getChildCount(); i++) collectBadges(group.getChildAt(i));
                return;
            }
            if (v instanceof ImageView && ((ImageView) v).getDrawable() == null) return;
            if (v instanceof TextView && ((TextView) v).length() == 0) return;
            String name = id(v);
            if (Rules.icon(name, "system_icons") == Rules.TYPE && v.getWidth() > 0 && v.getHeight() > 0)
                badges.add(v);
            if (name.equals("mobile_satellite") || name.equals("mobile_roaming")
                    || name.equals("mobile_small_roam") || name.equals("mobile_volte_no_service"))
                hasServiceMarker = true;
        }

        int subscription() {
            try { return view.getClass().getField("subId").getInt(view); }
            catch (Exception unavailable) { return -1; }
        }

        // Use host-local coordinates. Window coordinates already include the shade's
        // zoom and would scale/translate the overlay twice during a pull gesture.
        static boolean offset(View view, ViewGroup host, float[] point) {
            point[0] = point[1] = 0;
            for (View child=view; child!=host; ) {
                if (!(child.getParent() instanceof View)) return false;
                View parent = (View) child.getParent();
                if (!child.getMatrix().isIdentity()) child.getMatrix().mapPoints(point);
                point[0] += child.getLeft() - parent.getScrollX();
                point[1] += child.getTop() - parent.getScrollY();
                child = parent;
            }
            return true;
        }

        boolean locate(ViewGroup host, float[] point) {
            boolean attached = offset(view, host, point);
            int l = Math.round(point[0]), t = Math.round(point[1]);
            View p = view;
            float opacity = 1;
            while (p != host) {
                if (p.getVisibility() != View.VISIBLE || p.getScaleX() < .01f
                        || !(p.getParent() instanceof View)) { opacity = 0; break; }
                opacity *= p.getAlpha();
                p = (View) p.getParent();
            }
            int width = view.getWidth(), height = view.getHeight();
            boolean visible = attached && opacity > 0f && width > 1 && height > 0
                    && l < host.getWidth() && l + width > 0 && t < host.getHeight() && t + height > 0;
            boolean changed = visible != showing || l != x || t != y || width != w || height != h || opacity != alpha;
            x = l; y = t; w = width; h = height; alpha = opacity; showing = visible;
            return changed;
        }
    }

    final ArrayList<Item> items = new ArrayList<>();
    final TreeSet<String> names = new TreeSet<>();
    final TreeSet<String> parts = new TreeSet<>();
    private int notifications;

    private void collectParts(View v) {
        String name = id(v);
        if (BarOptions.validSlot(name) && parts.size() < 90) parts.add(name);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectParts(g.getChildAt(i));
        }
    }

    private static View wirelessPart(View v, boolean number) {
        if (v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0) return null;
        if (v instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup)v;
            for (int i=0; i<parent.getChildCount(); i++) {
                View part = wirelessPart(parent.getChildAt(i), number);
                if (part != null) return part;
            }
            return null;
        }
        if (v instanceof ImageView && ((ImageView)v).getDrawable() == null) return null;
        if (v instanceof TextView && ((TextView)v).length() == 0) return null;
        String name = id(v);
        if (Rules.icon(name, "system_icons") != Rules.WIFI) return null;
        boolean digit = name.contains("standard") || name.contains("generation") || name.contains("number")
                || name.equals("wifi_type") || name.equals("wifi_version") || name.equals("wifi_badge");
        return digit == number && (number || v instanceof ImageView) ? v : null;
    }

    private static boolean pairOnly(View v, View radio, View number) {
        if (v == radio || v == number || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0) return true;
        if (v instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup)v;
            for (int i=0; i<parent.getChildCount(); i++)
                if (!pairOnly(parent.getChildAt(i),radio,number)) return false;
            return true;
        }
        return v.getWidth() == 0 || v.getHeight() == 0
                || (v instanceof ImageView && ((ImageView)v).getDrawable() == null)
                || (v instanceof TextView && ((TextView)v).length()==0);
    }

    // Preserve combined glyphs, generation numbers and overlay badges. Only replace
    // a dedicated Wi-Fi image if no visible sibling shares its drawing area.
    private static View wifiLeaf(View view) {
        View v = leaf(view, Rules.WIFI);
        if (!(v instanceof ImageView) || !id(v).matches("wifi_signal|wifi_icon|wifi_signal_icon|wlan_signal|wifi_strength"))
            return null;
        for (View child = v; child != view; ) {
            if (!(child.getParent() instanceof ViewGroup)) return null;
            ViewGroup parent = (ViewGroup)child.getParent();
            for (int j = 0; j < parent.getChildCount(); j++) {
                View peer = parent.getChildAt(j);
                if (child != peer && peer.getVisibility() == View.VISIBLE && peer.getAlpha() > 0
                        && child.getRight() > peer.getLeft() && child.getLeft() < peer.getRight()
                        && child.getTop() < peer.getBottom() && child.getBottom() > peer.getTop()) return null;
            }
            child = parent;
        }
        return v;
    }

    private static View leaf(View v, int kind) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = leaf(group.getChildAt(i), kind);
                if (found != null) return found;
            }
            return null;
        }
        if (Rules.icon(id(v), "system_icons") != kind) return null;
        if (v instanceof ImageView && ((ImageView) v).getDrawable() == null) return null;
        if (v instanceof TextView && ((TextView) v).length() == 0) return null;
        return v;
    }

    static String canonical(String slot) {
        if (slot == null) return "";
        String key = slot.toLowerCase(Locale.ROOT).replace('-', '_');
        if (key.equals("demo_wifi") || key.equals("wlan") || key.equals("wifi_combo")) return "wifi";
        if (key.equals("demo_mobile") || key.equals("mobile_combo") || key.equals("cellular")) return "mobile";
        if (key.equals("speed") || key.equals("netspeed") || key.equals("network_speed_view")) return "network_speed";
        if (key.equals("alarm")) return "alarm_clock";
        if (key.equals("battery_view") || key.equals("battery_meter_view")) return "battery";
        return BarOptions.validSlot(key) ? key : "";
    }

    private static String slot(View v) {
        try {
            Object key = v.getClass().getMethod("getSlot").invoke(v);
            if (key instanceof String) return canonical((String) key);
        } catch (Exception absent) { /* Older SystemUI views only expose the resource ID. */ }
        return "";
    }

    private void add(View v, String key) {
        if (!BarOptions.validSlot(key)) return;
        items.add(new Item(v, key));
        names.add(key);
        if (key.equals("mobile") || key.equals("wifi")) collectParts(v);
    }

    private int context;
    TextView foregroundHint;
    // Read only a system label's color. The visible text never leaves SystemUI.
    private static boolean reference(String id) {
        return id.equals("date") || id.equals("date_view") || id.equals("carrier_text")
                || id.equals("keyguard_carrier_text") || id.equals("clock")
                || id.equals("header_date") || id.equals("control_center_date");
    }

    void inspect(ViewGroup host, int context) {
        this.context = context;
        foregroundHint = null;
        items.clear(); names.clear(); parts.clear(); notifications = 0;
        for (int i = 0; i < host.getChildCount(); i++) walk(host.getChildAt(i), context == 4, false, 0);
    }

    private void walk(View v, boolean tray, boolean notices, int depth) {
        if (depth > 18) return;
        String name = id(v);
        String cls = v.getClass().getSimpleName();
        if (context != 1 && v instanceof TextView && reference(name) && v.getVisibility()==View.VISIBLE)
            foregroundHint = (TextView)v;
        if (context != 1 && (name.contains("qs_tile") || name.contains("brightness")
                || name.contains("media_player") || name.contains("carrier_group")
                || name.contains("notification_stack") || name.contains("notification_icon_area")
                || name.contains("clock_switch") || name.contains("big_clock") || name.contains("large_clock")
                || name.contains("user_switch") || name.contains("date_view") || name.contains("emergency"))) return;
        if (name.contains("privacy") || name.contains("cutout") || name.contains("ongoing_call")
                || name.contains("island") || name.contains("heads_up") || name.contains("lights_out")
                || name.equals("dot")) return;
        if (notices && (v instanceof ImageView || cls.contains("StatusBarIconView"))) {
            add(v, "notification_" + (++notifications));
            return;
        }
        boolean iconHost = name.equals("statusicons") || name.equals("status_icons")
                || name.equals("keyguard_status_icons") || name.equals("control_center_status_icons")
                || name.equals("status_icons_container") || name.equals("status_bar_icons")
                || cls.endsWith("StatusIconContainer");
        boolean notificationHost = notices || name.equals("notification_icon_area_inner") || name.equals("notificationicons") || name.equals("notification_icons")
                || name.equals("notification_icon_area") || cls.contains("NotificationIconContainer");
        if (!notificationHost && !iconHost) {
            String key = "";
            if ((name.equals("clock") || name.equals("status_bar_clock") || cls.equals("MiuiClock"))
                    && v instanceof TextView && (context == 1 || ((TextView)v).getTextSize() <= 20 * v.getResources().getDisplayMetrics().density)) key = "clock";
            else if (cls.contains("BatteryMeterView") || name.equals("battery") || name.equals("battery_view") || name.equals("battery_meter_view")) key = "battery";
            else if (cls.contains("NetworkSpeedView") || name.equals("network_speed")) key = "network_speed";
            else if (cls.contains("StatusBarMobileView") || name.equals("mobile_combo")
                    || name.equals("mobile_group")) key = "mobile";
            else if (cls.contains("StatusBarWifiView") || name.equals("wifi_combo")
                    || name.equals("wifi_group")) key = "wifi";
            else if (name.equals("battery_percent") || name.equals("battery_percentage")) key = "battery";
            else if (tray || cls.contains("StatusBarIconView")) {
                key = slot(v);
                if (key.isEmpty() && (v instanceof ImageView || v instanceof TextView)) {
                    key = canonical(name);
                    if (name.equals("mobile_signal")) key = "mobile";
                    if (name.equals("wifi_signal")) key = "wifi";
                }
            }
            if (key.isEmpty() && tray && !name.isEmpty() && v instanceof ViewGroup
                    && !name.contains("container") && !name.contains("group")
                    && !name.contains("system_icon") && !name.equals("status_bar_contents"))
                key = canonical(name);
            if (!key.isEmpty()) {
                if (!key.contains("privacy") && !key.equals("camera") && !key.equals("microphone"))
                    add(v, key);
                return;
            }
        }
        if (!(v instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) v;
        boolean icons = iconHost || name.equals("system_icons") || name.equals("system_icon_area");
        for (int i = 0; i < group.getChildCount(); i++)
            walk(group.getChildAt(i), icons, notificationHost, depth + 1);
    }
}
