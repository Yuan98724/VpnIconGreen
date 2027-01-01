package io.github.yuan98724.vpnicongreen;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.telephony.SubscriptionManager;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;
import static io.github.yuan98724.vpnicongreen.IconTracker.id;
import static io.github.yuan98724.vpnicongreen.BarOptions.*;
import io.github.yuan98724.vpnicongreen.BarSlots.Item;
import static io.github.yuan98724.vpnicongreen.BarOptions.Tune.*;

/**
 * A drawable owned by one status bar. Keep subscriptions, native layout and icon indexes intact.
 * Clip originals only when the replacement fits. Detach or a failed plan restores their bounds.
 */
final class BarRenderer extends Drawable implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnPreDrawListener, ViewTreeObserver.OnGlobalLayoutListener {
    private static final String TAG = "VpnIconGreen";
    private static final Rect EMPTY = new Rect();
    private static final int NORMAL = 0, SIGNALS = 1, RATE = 2, TIME = 3, RING = 4, WIRELESS = 5;

    private final ViewGroup host;
    private final Consumer<String> report;
    private final BarSlots slots = new BarSlots();
    private final Map<View, Rect> clips = new IdentityHashMap<>();
    private final ArrayList<Part> plan = new ArrayList<>();
    private final Paint digits = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint signalPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path wifiPoint = new android.graphics.Path();
    private final Paint filter = new Paint();
    private final int[] origin = new int[2];
    private final float[] point = new float[2];
    private final Rect textBounds = new Rect();
    private final float dp;
    private boolean dead, dirty = true, layout = true, warned, compact;
    private String lastLayout = "", lastSignal = "";
    private String lastSlots = "", up = "↑ —", down = "↓ —", time = "";
    private int route, color = Color.WHITE, defaultSub = -1;
    private Rules palette = Rules.DEFAULTS;
    private BarOptions options = SAFE;

    // Use one owner for the entire row, even when several nested views match.
    static int contextOf(View v) {
        String n = id(v), cls = v.getClass().getSimpleName();
        if (cls.endsWith("KeyguardStatusBarView") || n.equals("keyguard_status_bar")
                || n.equals("keyguard_status_bar_view") || n.equals("lockscreen_status_bar")) return 2;
        if (cls.equals("MiuiNotificationHeaderView")
                || cls.endsWith("ControlCenterHeader") || cls.endsWith("NotificationShadeHeaderView")
                || cls.endsWith("ShadeHeaderView") || cls.endsWith("QuickStatusBarHeader")
                || cls.endsWith("ControlCenterHeaderView") || cls.endsWith("ControlCenterStatusBarView")
                || n.equals("control_center_status_bar_view") || n.equals("cc_status_bar")
                || n.equals("cc_header") || n.equals("control_center_status_bar") || n.equals("control_center_header")
                || n.equals("normal_control_center_header") || n.equals("shade_header")
                || n.equals("qs_header") || n.equals("quick_status_bar_header")
                || n.equals("notification_header_view") || n.equals("notification_shade_header")) return 3;
        if (cls.endsWith("PhoneStatusBarView") || n.equals("status_bar") || n.equals("status_bar_contents")) return 1;
        if (cls.endsWith("StatusIconContainer") || n.equals("system_icons") || n.equals("status_icons_container")
                || n.equals("statusicons") || n.equals("status_icons") || n.equals("keyguard_status_icons")
                || n.equals("right_status_icons") || n.equals("status_icon_area")
                || n.equals("control_center_status_icons")) return 4;
        return 0;
    }

    static boolean isRoot(ViewGroup v) { return contextOf(v) != 0 && ancestor(v) == null; }

    static ViewGroup ancestor(View v) {
        ViewGroup found = null;
        for (int i = 0; i < 24 && v.getParent() instanceof ViewGroup; i++) {
            ViewGroup p = (ViewGroup) v.getParent();
            int kind = contextOf(p);
            if (kind > 0 && (kind < 4 || found == null || contextOf(found) == 4)) found = p;
            v = p;
        }
        return found;
    }

    private final int context;
    private long transitionUntil;

    void transition(boolean edge) {
        if (dead) return;
        transitionUntil = android.os.SystemClock.uptimeMillis() + 240;
        if (edge) {
            layout = dirty = true;
            host.invalidate();
        }
    }

    private int foreground(TextView clock) {
        if (clock != null) return clock.getCurrentTextColor();
        TextView hint = slots.foregroundHint;
        if (hint != null && hint.isShown() && hint.getAlpha() > 0)
            return hint.getCurrentTextColor() | 0xff000000;
        // HyperOS often uses a dark blurred header even with a light system theme.
        // A standalone status icon tray can also live outside the named header.
        if (context != 1) return Color.WHITE;
        return (host.getResources().getConfiguration().uiMode & 0x30) == 0x20 ? Color.WHITE : 0xff26272a;
    }
    private int percent = -1;
    private boolean charging;
    private String batteryText = "";

    void battery(int value, boolean plugged) {
        if (dead || (percent == value && charging == plugged)) return;
        percent = value;
        charging = plugged;
        batteryText = Integer.toString(value);
        dirty = true;
        host.invalidate();
        invalidateSelf();
    }

    BarRenderer(ViewGroup host, Consumer<String> report) {
        this.host = host;
        context = contextOf(host);
        Diagnostics.event("host=" + context + " view=" + host.getClass().getSimpleName());
        this.report = report;
        dp = host.getResources().getDisplayMetrics().density;
        digits.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        digits.setTextSize(9 * dp);
        arrow.setStrokeCap(Paint.Cap.ROUND);
        arrow.setStrokeWidth(.95f * dp);
        digits.setTextAlign(Paint.Align.RIGHT);
        host.addOnAttachStateChangeListener(this);
        host.getViewTreeObserver().addOnGlobalLayoutListener(this);
        host.getViewTreeObserver().addOnPreDrawListener(this);
        host.getOverlay().add(this);
    }

    boolean alive() { return !dead; }

    void configure(BarOptions options, Rules colors, int route) {
        if (dead) return;
        this.options = options;
        this.palette = colors;
        this.route = route;
        textStyle(digits, "network_speed", 7.5f);
        textStyle(badge, "mobile", 6.7f);
        textStyle(generation, "wifi", 7f);
        textStyle(numeral, "battery", 9.2f);
        numeral.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(face(options.style("clock")));
        try { defaultSub = SubscriptionManager.getDefaultDataSubscriptionId(); }
        catch (RuntimeException denied) { defaultSub = -1; }
        dirty = layout = true;
        tick(up, down);
    }

    void tick(String up, String down) {
        if (dead) return;
        this.up = up.replace(" ", "");
        this.down = down.replace(" ", "");
        if (options.has(CLOCK)) {
            String value = options.time(System.currentTimeMillis());
            if (!value.equals(time)) { time = value; dirty = true; }
        }
        host.invalidate();
        invalidateSelf();
    }

    @Override public void onGlobalLayout() { layout = dirty = true; }
    @Override public void onViewAttachedToWindow(View view) {}
    @Override public void onViewDetachedFromWindow(View view) { close(); }

    void close() {
        if (dead) return;
        dead = true;
        restore();
        plan.clear();
        host.removeOnAttachStateChangeListener(this);
        if (host.getViewTreeObserver().isAlive()) {
            host.getViewTreeObserver().removeOnPreDrawListener(this);
            host.getViewTreeObserver().removeOnGlobalLayoutListener(this);
        }
        host.getOverlay().remove(this);
    }

    private void fail(Throwable e) {
        Diagnostics.error("renderer", e);
        Log.w(TAG, "Returning to stock status bar: " + e.getClass().getSimpleName());
        close();
    }

    private void restore() {
        for (Map.Entry<View, Rect> entry : clips.entrySet()) {
            View v = entry.getKey();
            if (EMPTY.equals(v.getClipBounds())) v.setClipBounds(entry.getValue());
        }
        clips.clear();
    }

    private void clip(View v) {
        if (v == null) return;
        if (clips.containsKey(v) && EMPTY.equals(v.getClipBounds())) return;
        clips.put(v, v.getClipBounds());
        v.setClipBounds(EMPTY);
    }

    private boolean animating() { return android.os.SystemClock.uptimeMillis() < transitionUntil; }

    @Override public boolean onPreDraw() {
        if (dead) return true;
        try {
            if (host.getWidth() <= 0 || host.getHeight() <= 0 || (context == 1 && host.getHeight() > 140 * dp && !animating())
                    || (context == 4 && host.getHeight() > 150 * dp && !animating())) {
                restore(); plan.clear(); dirty = true; return true;
            }
            if (layout) {
                setBounds(0, 0, host.getWidth(), host.getHeight());
                slots.inspect(host, context);
                String keys = String.join(",", slots.names) + "|" + String.join(",", slots.parts);
                if (!slots.names.isEmpty() && !keys.equals(lastSlots)) {
                    lastSlots = keys;
                    report.accept(keys);
                    Diagnostics.event("slots=" + String.join(",", slots.names));
                    if (!warned) Log.i(TAG, "Status bar slots " + keys);
                }
                layout = false;
            }
            host.getLocationInWindow(origin);
            boolean refresh = false;
            TextView clock = null;
            for (Item item : slots.items) {
                if (item.locate(host, point)) dirty = true;
                if (item.showing && item.view.isDirty()) refresh = true;
                if (item.showing && item.key.equals("wifi") && item.generation != null
                        && (!usable(item.signal) || !usable(item.generation))) {
                    // Some ROMs toggle the number without laying out its parent again.
                    layout = dirty = true;
                }
                if (options.has(STACK) && item.showing && item.glyph != null && item.glyph.update()) dirty = true;
                if (clips.containsKey(item.view) && !EMPTY.equals(item.view.getClipBounds())) dirty = true;
                if (item.showing && item.key.equals("clock") && item.view instanceof TextView) {
                    clock = (TextView)item.view;
                }
            }
            int next = foreground(clock);
            if (next != color) {
                color = next;
                refresh = true;
            }
            if (dirty) {
                dirty = false;
                rebuild();
                refresh = true;
            }
            if (refresh && !plan.isEmpty()) invalidateSelf();
        } catch (Throwable error) { fail(error); }
        return true;
    }

    private final class Part {
        final int type;
        final Item item, peer;
        final String key;
        final float width;
        final Tune tune;
        final float zoom;
        int order;
        final Paint textPaint;
        float extent() { return width * zoom; }
        final boolean left;
        float x, center;
        Item fadeWith;

        Part(int kind, String slot, Item item, Item peer, float w, boolean left) {
            this.type = kind; this.key = slot; this.item = item; this.peer = peer;
            this.width = w; this.left = left;
            tune = options.style(slot);
            zoom = tune.scale() * (kind != RING && kind != RATE && tune.get(LOOK) == 2 ? 1.1f : 1);
            int base = slot.equals("clock") ? -1 : slot.equals("battery") ? 1 : 0;
            order = base;
            textPaint = item != null && item.view instanceof TextView
                    && (tune.get(WEIGHT) != 5 || tune.get(FONT) != 100) ? new Paint(Paint.ANTI_ALIAS_FLAG) : null;
            if (textPaint != null) textPaint.setTypeface(face(tune));
        }
    }

    private static boolean hotspot(String key) {
        return key.equals("hotspot") || key.equals("wifi_hotspot") || key.equals("wifi_ap")
                || key.equals("tethering") || key.equals("hotspot_wifi") || key.equals("wifi_tether");
    }

    private boolean left(String key, boolean original) {
        int side = options.side(key);
        return side == AUTO ? original : side == LEFT;
    }

    private boolean isLeft(Item i) { return i.x + i.w / 2 < host.getWidth() / 2; }

    private static boolean usable(View v) {
        return v != null && v.isShown() && v.getWidth() > 0 && v.getHeight() > 0;
    }

    private Item data;
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint numeral = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint generation = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path triangle = new android.graphics.Path();

    private static Typeface face(Tune t) {
        Typeface family;
        switch (t.get(FAMILY)) {
            case 1: family = Typeface.create("sans-serif-condensed", Typeface.NORMAL); break;
            case 2: family = Typeface.SERIF; break;
            case 3: family = Typeface.MONOSPACE; break;
            default: family = Typeface.SANS_SERIF;
        }
        if (android.os.Build.VERSION.SDK_INT >= 28)
            return Typeface.create(family, t.get(WEIGHT) * 100, false);
        return Typeface.create(family, t.get(WEIGHT) >= 6 ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void textStyle(Paint p, String key, float size) {
        Tune t = options.style(key);
        p.setTypeface(face(t));
        p.setTextSize(size * t.font() * dp);
    }

    private float badgeWidth() {
        float width = 0;
        if (data == null) return width;
        for (View v : data.badges) width += Math.min(v.getWidth(), 28 * dp);
        return width;
    }

    private void trace(String value) {
        if (!lastLayout.equals(value)) {
            lastLayout = value;
            Diagnostics.event("host=" + context + " layout=" + value);
        }
    }

    private static String signalSource(Item item) {
        if (item.hasServiceMarker) return "special";
        if (!usable(item.signal)) return "hidden";
        return item.glyph.source;
    }

    private void rebuild() {
        plan.clear();
        compact = false;
        ArrayList<Item> shown = new ArrayList<>();
        Item clock = null, speed = null, first = null, second = null, battery = null, wifi = null;
        int sims = 0;
        for (Item item : slots.items) {
            if (!item.showing) continue;
            shown.add(item);
            if (item.key.equals("clock")) clock = item;
            if (item.key.equals("network_speed")) speed = item;
            if (item.key.equals("battery") && (battery == null || item.alpha > battery.alpha
                    || (item.alpha == battery.alpha && item.w > battery.w))) battery = item;
            if (item.key.equals("wifi") && (wifi == null || item.alpha> wifi.alpha)) wifi = item;
            if (item.key.equals("mobile")) {
                if (sims == 0) first = item;
                else if (sims == 1) second = item;
                sims++;
            }
        }
        if (shown.isEmpty()) { trace("noTargets"); restore(); return; }
        if (context != 1 && sims == 4) {
            // During a header cross-fade, select a whole tray by opacity. Preserve
            // subscription order within the tray. Never invent a missing SIM.
            Item candidate = first;
            for (Item item : shown)
                if (item.key.equals("mobile") && item.alpha > candidate.alpha) candidate = item;
            Item a = null, b = null;
            int count = 0;
            for (Item item : shown) {
                if (!item.key.equals("mobile") || item.view.getParent()!=candidate.view.getParent()) continue;
                if (count++ == 0) a = item; else b = item;
            }
            if (count == 2) { first=a; second=b; sims=2; }
        }
        shown.sort(Comparator.comparingInt(i -> i.x));
        data = null;
        boolean stack = options.has(STACK) && sims == 2 && usable(first.signal) && usable(second.signal)
                && !first.hasServiceMarker && !second.hasServiceMarker
                && first.glyph.level >= 0 && second.glyph.level >= 0;
        if (options.has(STACK) && sims == 2) {
            String sources = signalSource(first) + "/" + signalSource(second);
            if (!lastSignal.equals(sources)) Diagnostics.event("dualSource=" + sources);
            lastSignal = sources;
        } else lastSignal = "";
        if (stack) {
            int a = first.subscription(), b = second.subscription();
            if (a >= 0 && a == b) stack = false;
            boolean secondData = b >= 0 && b == defaultSub;
            data = secondData ? second : first;
            if (data.badges.isEmpty()) data = secondData ? first : second;
            if (secondData != options.has(INVERT_SIM)) {
                Item swap = first; first = second; second = swap;
            }
        }
        boolean ringEnabled = options.ring() && battery != null && percent >= 0 && percent <= 100;
        boolean pair = options.has(STACK) && wifi != null && usable(wifi.signal) && usable(wifi.generation);
        boolean local = context != 1 && host.getWidth() < 250 * dp;
        boolean header = context != 1;
        boolean customClock = clock != null && clock.view instanceof TextView && options.has(CLOCK);
        boolean customSpeed = options.has(SPEED) && (speed != null || clock != null ||
                (context != 1 && (sims > 0 || wifi != null)));
        if (!stack && !customClock && !customSpeed && !pair && !ringEnabled && options.sides.isEmpty() && options.styles.isEmpty()) { trace("native sims=" + sims); restore(); return; }

        float leftEdge = Math.max(host.getPaddingLeft(), 4 * dp);
        float rightEdge = host.getWidth() - Math.max(host.getPaddingRight(), 4 * dp);
        Item start = shown.get(0), end = shown.get(shown.size() - 1);
        if (isLeft(start)) leftEdge = Math.max(leftEdge, Math.min(start.x, 32 * dp));
        if (!isLeft(end)) rightEdge = Math.min(rightEdge, Math.max(end.x + end.w, host.getWidth() - 32 * dp));
        Item anchor = battery != null ? battery : first != null ? first : end;
        Item lineAnchor = !header && clock != null ? clock : anchor;
        float baseline = lineAnchor.y + lineAnchor.h / 2f;
        baseline = Math.max(0,Math.min(host.getHeight(),baseline));
        float margin = dp * 1.5f;
        boolean inserted = false;
        if (customClock && clock.view instanceof TextView) {
            TextView nativeClock = (TextView) clock.view;
            label.setTextSize(Math.max(10 * dp, Math.min(17 * dp, nativeClock.getTextSize())) * options.style("clock").font());
        }
        for (Item item : shown) {
            if (item.key.equals("network_speed") && customSpeed) continue;
            if (stack && item.key.equals("mobile") && item != first) continue;
            if (ringEnabled && item.key.equals("battery") && item != battery) continue;
            if (pair && header && item.key.equals("wifi") && item!=wifi) continue;
            boolean left = left(item.key, !local && isLeft(item));
            int type = NORMAL;
            float width = item.w;
            if (item == clock && customClock) {
                type = TIME;
                width = label.measureText(time) + 2 * dp;
            } else if (stack && item == first) {
                type = SIGNALS;
                width = 21 * dp;
            } else if (item == battery && ringEnabled) {
                type = RING;
                width = 21 * dp;
            } else if (item == wifi && pair) {
                type = WIRELESS;
                width = 20.5f * dp;
            } else if (item.view instanceof TextView) {
                width *= options.style(item.key).font();
            }
            Part p = new Part(type, item.key, item, type == SIGNALS ? second : null, width, left);
            p.center = header && !left ? baseline : item.y + item.h / 2f;
            plan.add(p);
            if (type != NORMAL || left != isLeft(item) || !p.tune.standard()) inserted = true;
        }
        if (customSpeed) {
            boolean left = left("network_speed", !local && (speed == null ? clock != null && !header : isLeft(speed)));
            Part rate = new Part(RATE, "network_speed", speed, null,
                    digits.measureText("888M/s") + (options.style("network_speed").get(LOOK) == 2 ? 2 : 7) * dp, left);
            rate.center = baseline;
            if (speed==null) rate.fadeWith = !header && left && clock!=null ? clock : anchor;
            int index = left && clock != null && !plan.isEmpty() && plan.get(0).key.equals("clock") ? 1 : 0;
            if (!left) {
                // Keep small system indicators (especially the hotspot) on the outside
                // of the speed + radios + battery block. Explicit order shifts run last.
                index = plan.size();
                for (int j=0; j<plan.size(); j++) {
                    Part q = plan.get(j);
                    if (!q.left && (q.key.equals("mobile") || q.key.equals("wifi") || q.key.equals("battery"))) {
                        index=j; break;
                    }
                }
                for (int j=index; j<plan.size(); j++) {
                    Part q = plan.get(j);
                    if (!q.left && hotspot(q.key)) {
                        plan.remove(j);
                        plan.add(index++,q);
                    }
                }
            }
            plan.add(index, rate);
            inserted = true;
        }
        if (!inserted) { restore(); plan.clear(); return; }
        plan.sort(Comparator.comparingInt(p -> p.order));
        int leftIndex = 0, rightIndex = 0;
        for (Part part : plan) {
            int pos = part.left ? leftIndex++ : rightIndex++;
            int shift = part.tune.get(ORDER);
            part.order = (pos + shift) * 2 + Integer.signum(shift);
        }
        plan.sort(Comparator.comparingInt(p -> p.order));
        float lw = 0, rw = 0;
        for (Part part : plan) {
            if (part.left) lw += part.extent() + margin; else rw += part.extent() + margin;
        }
        float mid = host.getWidth() / 2f;
        float gapStart = mid - 18 * dp, gapEnd = mid + 18 * dp;
        if (android.os.Build.VERSION.SDK_INT >= 28 && host.getRootWindowInsets() != null) {
            android.view.DisplayCutout cutout = host.getRootWindowInsets().getDisplayCutout();
            if (cutout != null) {
                for (Rect rect : cutout.getBoundingRects()) {
                    if (rect.bottom <= origin[1] || rect.top >= origin[1] + host.getHeight()) continue;
                    if (rect.left - origin[0] < mid && rect.right - origin[0] > mid) {
                        gapStart = Math.min(gapStart, rect.left - origin[0] - 3 * dp);
                        gapEnd = Math.max(gapEnd, rect.right - origin[0] + 3 * dp);
                    } else if (rect.right - origin[0] <= mid) {
                        leftEdge = Math.max(leftEdge, rect.right - origin[0] + 3 * dp);
                    } else {
                        rightEdge = Math.min(rightEdge, rect.left - origin[0] - 3 * dp);
                    }
                }
            }
        }
        // A shallow tray has no camera in its own coordinate system. If a full
        // header has a single right row below the camera, let it grow toward the date.
        if (header && !local && lw == 0 && baseline > 48 * dp && gapEnd == mid + 18 * dp)
            gapEnd = mid - 22 * dp;
        if (local) {
            leftEdge = host.getPaddingLeft();
            rightEdge = host.getWidth() - host.getPaddingRight();
            gapStart = gapEnd = leftEdge + (rightEdge - leftEdge) * lw / Math.max(1, lw + rw);
        }
        float roomL = gapStart - leftEdge, roomR = rightEdge - gapEnd;
        // Standalone ROM trays can be measured to exactly the sum of their native icons.
        // Drop an added readout before giving up on all the other replacements.
        if (local && speed == null && customSpeed && (lw + rw) * .72f > rightEdge - leftEdge) {
            for (int j = plan.size() - 1; j>=0; j--) {
                Part part = plan.get(j);
                if (part.type != RATE) continue;
                if (part.left) lw -= part.extent() + margin;
                else rw -= part.extent() + margin;
                plan.remove(j);
            }
            customSpeed = false;
            roomL = (rightEdge-leftEdge) * lw / Math.max(1,lw+rw);
            roomR = (rightEdge-leftEdge) - roomL;
            gapStart = gapEnd = leftEdge + roomL;
        }
        float scaleL = lw < 1 ? 1 : Math.min(1, roomL / lw);
        float scaleR = rw < 1 ? 1 : Math.min(1, roomR / rw);
        if (scaleL < .72f || scaleR < .72f) {
            // When one side is crowded, preserve stock positions and keep the signal block inside the original pair.
            plan.clear();
            if (stack && Math.abs(first.x - second.x) <= Math.max(first.w, second.w) + dp * 4) {
                Part p = new Part(SIGNALS, "mobile", first, second,
                        Math.min(first.w + second.w, 21 * dp), false);
                p.x = Math.min(first.x, second.x) + (first.w + second.w - p.width) / 2;
                p.center = first.y + first.h / 2f;
                plan.add(p);
            }
            // Never switch the entire row back to the rectangular battery and
            // horizontal SIMs for a few frames just because the header is crowded.
            if (ringEnabled) addInPlace(RING, battery, 21);
            if (pair) addInPlace(WIRELESS, wifi, 20.5f);
            if (customSpeed && speed != null) addInPlace(RATE, speed, digits.measureText("888M/s")/dp + 7);
            trace("crowded sims=" + sims + " stack=" + (!plan.isEmpty() && plan.get(0).type==SIGNALS)
                    + " ring=" + ringEnabled
                    + " requiredPx=" + (int) lw + "/" + (int) rw + " availablePx=" + (int) roomL + "/" + (int) roomR);
            if (!warned) Log.w(TAG, "Crowded status bar, preserving native positions");
            warned = true;
        } else {
            trace("custom sims=" + sims + " stack=" + stack + " ring=" + ringEnabled + " wifiBadge=" + pair
                    + " glyph=" + (stack ? "barsDots" : "native")
                    + " speed=" + customSpeed + " clock=" + customClock + " pins=" + options.sides.size());
            compact = true;
            float lx = leftEdge, rx = rightEdge - rw * scaleR + margin * scaleR;
            for (Part p : plan) {
                float scale = p.left ? scaleL : scaleR;
                float base = p.left ? lx : rx;
                float min = p.left ? leftEdge : gapEnd, max = (p.left ? gapStart : rightEdge) - p.extent() * scale;
                p.x = Math.max(min, Math.min(max, base + dp * p.tune.get(X)));
                float half = Math.min(10 * dp * scale * p.zoom, host.getHeight() / 2f);
                p.center = Math.max(half, Math.min(host.getHeight() - half, p.center + dp * p.tune.get(Y)));
                if (p.left) lx += (p.extent() + margin) * scale;
                else rx += (p.extent() + margin) * scale;
            }
            leftScale = scaleL;
            rightScale = scaleR;
        }
        // Retain existing clips across frames to avoid an invalidate/layout loop.
        IdentityHashMap<View, Boolean> needed = new IdentityHashMap<>();
        for (Part p : plan) {
            if (p.item != null) needed.put(p.item.view, true);
            if (p.peer != null) needed.put(p.peer.view, true);
        }
        boolean drawnStack = stack && (compact || (!plan.isEmpty() && plan.get(0).type == SIGNALS));
        for (Item i : shown) {
            if ((ringEnabled && i.key.equals("battery")) || (compact && customSpeed && i.key.equals("network_speed"))
                    || (drawnStack && i.key.equals("mobile"))
                    || (compact && pair && header && i.key.equals("wifi")))
                needed.put(i.view, true);
        }
        for (View old : new ArrayList<>(clips.keySet())) {
            if (!needed.containsKey(old)) {
                Rect original = clips.remove(old);
                if (EMPTY.equals(old.getClipBounds())) old.setClipBounds(original);
            }
        }
        for (View v : needed.keySet()) clip(v);
    }

    private void addInPlace(int kind, Item item, float widthDp) {
        Part p = new Part(kind, item.key, item, null, widthDp * dp, false);
        float occupied = Math.min(p.width, item.w);
        p.x = item.x + (item.w - occupied) * .5f;
        p.center = item.y + item.h * .5f;
        plan.add(p);
    }

    private float leftScale = 1, rightScale = 1;

    private int tint(int kind) {
        boolean night = (host.getResources().getConfiguration().uiMode & 0x30) == 0x20;
        return palette.tint(kind, route, night);
    }

    private void drawScaled(Canvas c, View v, float x, float y, float w, float h, int tint) {
        if (v.getWidth() <= 0 || v.getHeight() <= 0 || h <= 0 || w <= 0) return;
        int save = c.save();
        try {
            c.translate(x, y);
            c.scale(w / v.getWidth(), h / v.getHeight());
            if (tint != 0) {
                filter.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN));
                c.saveLayer(0, 0, v.getWidth(), v.getHeight(), filter);
            }
            c.translate(-v.getScrollX(), -v.getScrollY());
            v.draw(c);
        } finally { c.restoreToCount(save); }
    }

    private void paintBadge(Canvas c, View v, Paint paint, float x, float y, float width, int tint) {
        if (v instanceof TextView) {
            CharSequence text = ((TextView)v).getText();
            if (text.length()==0) return;
            paint.setColor(panelInk(((TextView)v).getCurrentTextColor(), tint));
            paint.setTextScaleX(1);
            float actual = paint.measureText(text, 0, text.length());
            paint.setTextScaleX(Math.min(1, width / Math.max(actual, 1)));
            c.drawText(text, 0, text.length(), x, y - (paint.ascent()+paint.descent())/2f, paint);
            paint.setTextScaleX(1);
        } else {
            float height = Math.min(paint.getTextSize(), v.getHeight());
            drawScaled(c, v, x, y - height/2, width, height, tint);
        }
    }

    private void stack(Canvas c, Part p) {
        float width = Math.min(p.width - dp, 18.5f * dp);
        if (data != null && !data.badges.isEmpty()) {
            float x = .25f * dp;
            float factor = Math.min(11.75f * dp, p.width) / Math.max(1, badgeWidth());
            float y = -7.7f * dp - Math.max(0, badge.getTextSize() - 6.7f * dp) * .32f;
            for (View v : data.badges) {
                float w = Math.min(v.getWidth(), 28 * dp) * factor;
                paintBadge(c, v, badge, x, y, w, tint(Rules.TYPE));
                x += w;
            }
        }
        int tint = tint(Rules.MOBILE);
        SignalGlyph a = p.item.glyph, b = p.peer.glyph;
        if (data != null && !data.badges.isEmpty()) c.translate(0, .85f * dp);
        SignalGlyph.dual(c, signalPaint, p.width - width, width, a.level, b.level,
                signalColor(a,tint), signalColor(b,tint));
    }

    private int signalColor(SignalGlyph glyph, int tint) {
        return panelInk(glyph.ink(tint,color),tint);
    }

    private int panelInk(int ink, int tint) {
        if (tint != 0) return tint;
        if (context == 1) return ink;
        int r = Color.red(ink), g = Color.green(ink), b = Color.blue(ink);
        // A neutral image tint can reflect the app below the shade. Use the
        // local panel foreground, keeping explicit VPN and vendor colors.
        return Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b)) < 32 ? color : ink;
    }

    private void wireless(Canvas c, Item i) {
        int tint = tint(Rules.WIFI);
        if (i.glyph.level >= 0) {
            SignalGlyph.wifi(c, signalPaint, wifiPoint, 10.6f * dp, -1.1f * dp,
                    17.5f * dp, i.glyph.level, signalColor(i.glyph,tint));
        } else {
            drawScaled(c, i.signal, 2 * dp, -9.6f * dp, 17.5f * dp, 17 * dp, tint);
        }
        paintBadge(c, i.generation, generation, 1.5f * dp, 4.4f * dp, 5.8f * dp, tint);
    }

    private void batteryRing(Canvas c, Part p) {
        float cx = p.width / 2, stroke = p.tune.get(STROKE) * .05f * dp;
        float r = 10 * dp - stroke * .5f;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(stroke);
        ring.setStrokeCap(Paint.Cap.ROUND);
        ring.setColor(color);
        ring.setAlpha(78);
        c.drawCircle(cx, 0, r, ring);
        int selected = p.tune.get(RING_COLOR);
        ring.setColor(charging ? 0xff20bd7c : percent <= 15 ? 0xffef5253 : selected != 0 ? selected : color);
        if (percent > 0) c.drawArc(cx-r, -r, cx+r, r, -90, 3.6f * percent, false, ring);
        int text = p.tune.get(NUMBER_COLOR);
        numeral.setColor(text != 0 ? text : color);
        // Fit the ink bounds (including serifs) inside the inner circle, even for 100.
        numeral.getTextBounds(batteryText, 0, batteryText.length(), textBounds);
        float radius = (float)Math.hypot(textBounds.width(), textBounds.height()) * .5f;
        float size = Math.min(1, (r - stroke * .5f - .35f*dp) / Math.max(1, radius));
        int save = c.save();
        c.translate(cx,0);
        c.scale(size, size);
        c.drawText(batteryText, 0, -textBounds.exactCenterY(), numeral);
        c.restoreToCount(save);
    }

    private boolean drawWifi(Canvas c, Item item) {
        if (!options.has(STACK) || item.glyph == null || item.glyph.level < 0
                || !usable(item.signal) || item.signal.getAlpha() < 1f) return false;
        View signal = item.signal;
        if (!Item.offset(signal, host, point)) return false;
        float x = point[0] - item.x;
        float y = point[1] - item.y - item.h / 2f;
        int w = signal.getWidth(), h = signal.getHeight();
        if (x < 0 || x + w > item.w || w < 12 * dp || h < 10 * dp) return false;
        if (signal != item.view) {
            int save = c.save();
            c.clipOutRect(x, y, x + w, y + h);
            drawScaled(c, item.view, 0, -item.h / 2f, item.w, item.h, 0);
            c.restoreToCount(save);
        }
        SignalGlyph.wifi(c, signalPaint, wifiPoint, x + w / 2f, y + h / 2f,
                Math.min(17f * dp, Math.min(w, h * 1.3f)), item.glyph.level, signalColor(item.glyph,tint(Rules.WIFI)));
        return true;
    }

    private void line(Canvas c, String value, Part part, float cy) {
        Tune t = part.tune;
        boolean download = value.startsWith("↓");
        int selected = t.get(download ? DOWN : UP);
        int ink = selected == 0 ? color : selected;
        digits.setColor(ink);
        arrow.setColor(ink);
        float direction = download ? 1 : -1;
        float k = digits.getTextSize() / 7.5f;
        float tip = cy + direction * 2.25f * k;
        float tail = cy - direction * 2.25f * k;
        float cx = 2.8f * dp;
        if (t.get(LOOK) == 0) {
            triangle.rewind();
            triangle.moveTo(cx, tip);
            triangle.lineTo(cx - 2.05f * k, tail + direction * .65f * k);
            triangle.lineTo(cx + 2.05f * k, tail + direction * .65f * k);
            triangle.close();
            c.drawPath(triangle, arrow);
        } else if (t.get(LOOK) == 1) {
            arrow.setStrokeWidth(k * (.48f + t.get(WEIGHT) * .08f));
            float corner = tip - direction * 1.65f * k;
            c.drawLine(cx, tail, cx, tip, arrow);
            c.drawLine(cx - 1.65f * k, corner, cx, tip, arrow);
            c.drawLine(cx + 1.65f * k, corner, cx, tip, arrow);
        }
        int start = value.startsWith("↑") || download ? 1 : 0;
        float x = part.width - .5f*dp;
        float available = Math.max(dp, x - (t.get(LOOK)==2 ? 0 : cx + 3*k));
        digits.setTextScaleX(Math.min(1, available / Math.max(1, digits.measureText(value,start,value.length()))));
        c.drawText(value, start, value.length(), x, cy - (digits.ascent() + digits.descent()) / 2, digits);
        digits.setTextScaleX(1f);
    }

    @Override public void draw(Canvas c) {
        if (dead || plan.isEmpty()) return;
        try {
            digits.setColor(color);
            label.setColor(color);
            for (Part p : plan) {
                int save = c.save();
                try {
                    c.translate(p.x, p.center);
                    float scale = compact ? (p.left ? leftScale : rightScale) * p.zoom
                            : p.type == SIGNALS ? 1 : Math.min(1, p.item.w / p.width);
                    if (p.type == RING || p.type == RATE || p.type == SIGNALS || p.type == WIRELESS) {
                        float height = p.type == RATE ? (2.25f * digits.getTextSize() + Math.max(0,p.tune.get(GAP))*.1f*dp)
                                : p.type == SIGNALS ? Math.max(20*dp, 15.4f*dp + badge.getTextSize()) : 20*dp;
                        scale = Math.min(scale, host.getHeight()/height);
                        float half = height * scale / 2;
                        c.translate(0, Math.max(half,Math.min(host.getHeight()-half,p.center))-p.center);
                    }
                    c.scale(scale, scale);
                    float opacity = p.fadeWith != null ? p.fadeWith.alpha : p.item == null ? 1 : p.item.alpha;
                    boolean styled = p.type != RATE && p.type != RING;
                    if (styled && p.tune.get(LOOK) == 1) opacity *= .6f;
                    if (opacity < 1) c.saveLayerAlpha(0, -p.center / scale, p.width,
                            (host.getHeight() - p.center) / scale, Math.round(255*opacity));
                    if (styled && p.tune.get(LOOK) == 2 && p.type == NORMAL &&
                            !p.key.equals("mobile") && !p.key.equals("wifi")) {
                        filter.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
                        c.saveLayer(0, -p.center/scale, p.width, (host.getHeight()-p.center)/scale, filter);
                    }
                    switch (p.type) {
                        case RING:
                            batteryRing(c, p);
                            break;
                        case WIRELESS:
                            wireless(c, p.item);
                            break;
                        case RATE:
                            boolean flip = options.has(DOWN_FIRST);
                            float dy = (digits.getTextSize() * 1.03f + p.tune.get(GAP) * .1f * dp) / 2;
                            line(c, flip ? down : up, p, -dy);
                            line(c, flip ? up : down, p, dy);
                            break;
                        case TIME:
                            c.drawText(time, dp, -(label.ascent() + label.descent()) / 2, label);
                            break;
                        case SIGNALS:
                            stack(c, p);
                            break;
                        default:
                            if (p.key.equals("wifi") && drawWifi(c, p.item)) break;
                            int tint = p.key.equals("wifi") && !(p.item.view instanceof ViewGroup)
                                    ? tint(Rules.WIFI) : p.key.equals("mobile") && !(p.item.view instanceof ViewGroup)
                                    ? tint(Rules.MOBILE) : 0;
                            if (p.item.view instanceof TextView && (p.tune.get(WEIGHT) != 5 || p.tune.get(FONT) != 100)) {
                                TextView tv = (TextView)p.item.view;
                                CharSequence text = tv.getText();
                                Paint textPaint = p.textPaint;
                                textPaint.setTextSize(tv.getTextSize() * p.tune.font());
                                textPaint.setColor(tint == 0 ? tv.getCurrentTextColor() : tint);
                                textPaint.setTextScaleX(1);
                                textPaint.setTextScaleX(Math.min(1, p.width / Math.max(1, textPaint.measureText(text,0,text.length()))));
                                c.drawText(text, 0, text.length(), 0, -(textPaint.ascent()+textPaint.descent())/2, textPaint);
                                break;
                            }
                            float h = p.item.h;
                            drawScaled(c, p.item.view, 0, -h / 2f, p.width, h, tint);
                    }
                } finally { c.restoreToCount(save); }
            }
        } catch (Throwable error) {
            host.post(() -> fail(error));
        }
    }

    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter f) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
