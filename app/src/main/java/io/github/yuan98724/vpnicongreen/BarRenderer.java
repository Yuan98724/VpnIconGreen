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

/**
 * A drawable owned by one status bar. Keep subscriptions, native layout and icon indexes intact.
 * Clip originals only when the replacement fits. Detach or a failed plan restores their bounds.
 */
final class BarRenderer extends Drawable implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnPreDrawListener, ViewTreeObserver.OnGlobalLayoutListener {
    private static final String TAG = "VpnIconGreen";
    private static final Rect EMPTY = new Rect();
    private static final int NORMAL = 0, SIGNALS = 1, RATE = 2, TIME = 3;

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
    private final int[] origin = new int[2], pos = new int[2];
    private final float dp;
    private boolean dead, dirty = true, layout = true, warned, compact;
    private String lastLayout = "", lastSignal = "";
    private String lastSlots = "", up = "↑ —", down = "↓ —", time = "";
    private int route, color = Color.WHITE, defaultSub = -1;
    private Rules palette = Rules.DEFAULTS;
    private BarOptions options = SAFE;

    private static boolean excluded(View v) {
        for (int i = 0; i < 20 && v instanceof ViewGroup; i++) {
            String name = id(v);
            if (name.contains("keyguard") || name.contains("control_center") || name.contains("shade_header")
                    || name.contains("quick_settings") || name.contains("lockscreen")) return true;
            if (!(v.getParent() instanceof View)) return false;
            v = (View) v.getParent();
        }
        return false;
    }

    static boolean isRoot(ViewGroup v) {
        String cls = v.getClass().getSimpleName();
        if (cls.endsWith("PhoneStatusBarView")) return !excluded(v) && ancestor(v) == null;
        String name = id(v);
        if (!name.equals("status_bar") && !name.equals("status_bar_contents")) return false;
        return !excluded(v) && ancestor(v) == null;
    }

    static ViewGroup ancestor(View v) {
        ViewGroup found = null;
        for (int i = 0; i < 20 && v.getParent() instanceof ViewGroup; i++) {
            ViewGroup p = (ViewGroup) v.getParent();
            String name = id(p);
            if (name.contains("keyguard") || name.contains("control_center")
                    || name.contains("shade_header") || name.contains("quick_settings")) return null;
            if (p.getClass().getSimpleName().endsWith("PhoneStatusBarView")) found = p;
            if (name.equals("status_bar") || name.equals("status_bar_contents")) found = p;
            v = p;
        }
        return found;
    }

    BarRenderer(ViewGroup host, Consumer<String> report) {
        this.host = host;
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
        try { defaultSub = SubscriptionManager.getDefaultDataSubscriptionId(); }
        catch (RuntimeException denied) { defaultSub = -1; }
        dirty = layout = true;
        tick(up, down);
    }

    void tick(String up, String down) {
        if (dead) return;
        this.up = up;
        this.down = down;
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

    @Override public boolean onPreDraw() {
        if (dead) return true;
        try {
            if (host.getWidth() <= 0 || host.getHeight() <= 0 || host.getHeight() > 100 * dp) {
                restore(); plan.clear(); dirty = true; return true;
            }
            if (layout) {
                setBounds(0, 0, host.getWidth(), host.getHeight());
                slots.inspect(host);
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
            for (Item item : slots.items) {
                if (item.locate(host, origin, pos)) dirty = true;
                if (item.showing && item.view.isDirty()) refresh = true;
                if (options.has(STACK) && item.showing && item.glyph != null && item.glyph.update()) dirty = true;
                if (clips.containsKey(item.view) && !EMPTY.equals(item.view.getClipBounds())) dirty = true;
                if (item.showing && item.key.equals("clock") && item.view instanceof TextView) {
                    int current = ((TextView) item.view).getCurrentTextColor();
                    if (current != color) { color = current; refresh = true; }
                }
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

    private static final class Part {
        final int type;
        final Item item, peer;
        final String key;
        final float width;
        final boolean left;
        float x, center;

        Part(int kind, String slot, Item item, Item peer, float w, boolean left) {
            this.type = kind; this.key = slot; this.item = item; this.peer = peer;
            this.width = w; this.left = left;
        }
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
    private float labelWidth;

    private float badgeWidth() {
        float width = 0;
        if (data == null) return width;
        for (View v : data.badges) width += Math.min(v.getWidth(), 28 * dp);
        return width;
    }

    private void trace(String value) {
        if (!lastLayout.equals(value)) {
            lastLayout = value;
            Diagnostics.event("layout=" + value);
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
        Item clock = null, speed = null, first = null, second = null;
        int sims = 0;
        for (Item item : slots.items) {
            if (!item.showing) continue;
            shown.add(item);
            if (item.key.equals("clock")) clock = item;
            if (item.key.equals("network_speed")) speed = item;
            if (item.key.equals("mobile")) {
                if (sims == 0) first = item;
                else if (sims == 1) second = item;
                sims++;
            }
        }
        // Never add a speed readout while the operating system has hidden the status bar.
        if (shown.isEmpty() || (clock == null && speed == null && sims == 0)) { trace("noTargets"); restore(); return; }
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
        labelWidth = Math.min(badgeWidth(), 37 * dp);
        boolean customClock = clock != null && clock.view instanceof TextView && options.has(CLOCK);
        boolean customSpeed = options.has(SPEED) && (speed != null || clock != null);
        if (!stack && !customClock && !customSpeed && options.sides.isEmpty()) { trace("native sims=" + sims); restore(); return; }

        float leftEdge = Math.max(host.getPaddingLeft(), 4 * dp);
        float rightEdge = host.getWidth() - Math.max(host.getPaddingRight(), 4 * dp);
        Item start = shown.get(0), end = shown.get(shown.size() - 1);
        if (isLeft(start)) leftEdge = Math.max(leftEdge, Math.min(start.x, 32 * dp));
        if (!isLeft(end)) rightEdge = Math.min(rightEdge, Math.max(end.x + end.w, host.getWidth() - 32 * dp));
        float baseline = clock != null ? clock.y + clock.h / 2f : end.y + end.h / 2f;
        if (baseline < 8 * dp || baseline > host.getHeight() - 8 * dp) baseline = host.getHeight() / 2f;
        float margin = dp * 1.5f;
        boolean inserted = false;
        if (customClock && clock.view instanceof TextView) {
            TextView nativeClock = (TextView) clock.view;
            label.setTypeface(digits.getTypeface());
            label.setTextSize(Math.max(10 * dp, Math.min(17 * dp, nativeClock.getTextSize())));
        }
        for (Item item : shown) {
            if (item == speed && customSpeed) continue;
            if (stack && item == second) continue;
            boolean left = left(item.key, isLeft(item));
            int type = NORMAL;
            float width = item.w;
            if (item == clock && customClock) {
                type = TIME;
                width = label.measureText(time) + 2 * dp;
            } else if (stack && item == first) {
                type = SIGNALS;
                width = 20 * dp + labelWidth;
            }
            Part p = new Part(type, item.key, item, type == SIGNALS ? second : null, width, left);
            p.center = item.y + item.h / 2f;
            plan.add(p);
            if (type != NORMAL || left != isLeft(item)) inserted = true;
        }
        if (customSpeed) {
            boolean left = left("network_speed", speed == null || isLeft(speed));
            Part rate = new Part(RATE, "network_speed", speed, null,
                    digits.measureText("888 M/s") + 10 * dp, left);
            rate.center = baseline;
            int index = left && clock != null && !plan.isEmpty() && plan.get(0).key.equals("clock") ? 1 : 0;
            plan.add(index, rate);
            inserted = true;
        }
        if (!inserted) { restore(); plan.clear(); return; }
        // Keep time at the start of its side and battery at the end of its side.
        plan.sort(Comparator.comparingInt(p -> p.key.equals("clock") ? -1 : p.key.equals("battery") ? 1 : 0));
        float lw = 0, rw = 0;
        for (Part part : plan) {
            if (part.left) lw += part.width + margin; else rw += part.width + margin;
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
        float roomL = gapStart - leftEdge, roomR = rightEdge - gapEnd;
        float scaleL = Math.min(1, roomL / Math.max(1, lw)), scaleR = Math.min(1, roomR / Math.max(1, rw));
        if (scaleL < .72f || scaleR < .72f) {
            // When one side is crowded, preserve stock positions and keep the signal block inside the original pair.
            plan.clear();
            if (stack && Math.abs(first.x - second.x) <= Math.max(first.w, second.w) + dp * 4) {
                Part p = new Part(SIGNALS, "mobile", first, second,
                        Math.min(first.w + second.w, 20 * dp + labelWidth), false);
                p.x = Math.min(first.x, second.x) + (first.w + second.w - p.width) / 2;
                p.center = first.y + first.h / 2f;
                plan.add(p);
            }
            trace("crowded sims=" + sims + " stack=" + !plan.isEmpty()
                    + " requiredPx=" + (int) lw + "/" + (int) rw + " availablePx=" + (int) roomL + "/" + (int) roomR);
            if (!warned) Log.w(TAG, "Crowded status bar, preserving native positions");
            warned = true;
        } else {
            trace("custom sims=" + sims + " stack=" + stack + " badgePx=" + (int)labelWidth
                    + " glyph=" + (stack ? "barsDots" : "native")
                    + " speed=" + customSpeed + " clock=" + customClock + " pins=" + options.sides.size());
            compact = true;
            float lx = leftEdge, rx = rightEdge - rw * scaleR + margin * scaleR;
            for (Part p : plan) {
                float scale = p.left ? scaleL : scaleR;
                p.x = p.left ? lx : rx;
                if (p.left) lx += (p.width + margin) * scale;
                else rx += (p.width + margin) * scale;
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
        for (View old : new ArrayList<>(clips.keySet())) {
            if (!needed.containsKey(old)) {
                Rect original = clips.remove(old);
                if (EMPTY.equals(old.getClipBounds())) old.setClipBounds(original);
            }
        }
        for (View v : needed.keySet()) clip(v);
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

    private void stack(Canvas c, Part p) {
        float width = Math.min(p.width, 18.5f * dp);
        float offset = p.width - width;
        if (data != null && offset > dp && labelWidth > 0) {
            float x = 0, factor = (offset - dp) / Math.max(1, badgeWidth());
            for (View v : data.badges) {
                float h = Math.min(v.getHeight(), 18 * dp);
                float w = Math.min(v.getWidth(), 28 * dp) * factor;
                drawScaled(c, v, x, -h / 2, w, h, tint(Rules.TYPE));
                x += w;
            }
        }
        int tint = tint(Rules.MOBILE);
        SignalGlyph a = p.item.glyph, b = p.peer.glyph;
        SignalGlyph.dual(c, signalPaint, offset, width, a.level, b.level,
                a.ink(tint, color), b.ink(tint, color));
    }

    private boolean drawWifi(Canvas c, Item item) {
        if (!options.has(STACK) || item.glyph == null || item.glyph.level < 0
                || !usable(item.signal) || item.signal.getAlpha() < 1f) return false;
        View signal = item.signal;
        signal.getLocationInWindow(pos);
        float x = pos[0] - origin[0] - item.x;
        float y = pos[1] - origin[1] - item.y - item.h / 2f;
        int w = signal.getWidth(), h = signal.getHeight();
        if (x < 0 || x + w > item.w || w < 12 * dp || h < 10 * dp) return false;
        if (signal != item.view) {
            int save = c.save();
            c.clipOutRect(x, y, x + w, y + h);
            drawScaled(c, item.view, 0, -item.h / 2f, item.w, item.h, 0);
            c.restoreToCount(save);
        }
        SignalGlyph.wifi(c, signalPaint, wifiPoint, x + w / 2f, y + h / 2f,
                Math.min(17f * dp, Math.min(w, h * 1.3f)), item.glyph.level, item.glyph.ink(tint(Rules.WIFI), color));
        return true;
    }

    private void line(Canvas c, String value, float x, float cy) {
        // Draw arrows in a fixed column, independent of the ROM's symbol font.
        arrow.setColor(color);
        float direction = value.startsWith("↓") ? 1f : -1f;
        float tip = cy + direction * 3.1f * dp, tail = cy - direction * 3.1f * dp;
        float shoulder = tip - direction * 2.1f * dp;
        c.drawLine(4 * dp, tail, 4 * dp, tip, arrow);
        c.drawLine(2 * dp, shoulder, 4 * dp, tip, arrow);
        c.drawLine(6 * dp, shoulder, 4 * dp, tip, arrow);
        int start = value.length() >= 2 && value.charAt(1) == ' ' ? 2 : 0;
        float available = Math.max(dp, x - 8 * dp);
        digits.setTextScaleX(Math.min(1, available / Math.max(1, digits.measureText(value, start, value.length()))));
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
                    float scale = compact ? (p.left ? leftScale : rightScale) : 1;
                    c.scale(scale, scale);
                    if (p.item != null && p.item.alpha < 1)
                        c.saveLayerAlpha(0, -p.center / scale, p.width, host.getHeight() / scale,
                                Math.round(p.item.alpha * 255));
                    switch (p.type) {
                        case RATE:
                            boolean flip = options.has(DOWN_FIRST);
                            line(c, flip ? down : up, p.width - dp, -4.95f * dp);
                            line(c, flip ? up : down, p.width - dp, 4.95f * dp);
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
                            drawScaled(c, p.item.view, 0, -p.item.h / 2f, p.width, p.item.h, tint);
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
