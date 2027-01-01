package io.github.yuan98724.vpnicongreen;

import android.content.res.Configuration;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import java.util.WeakHashMap;

/** Main thread only. Values and detach listeners do not keep the keys alive. */
final class IconTracker implements View.OnAttachStateChangeListener {
    private static final class Target {
        final int kind;
        int applied;
        Target(int kind) { this.kind = kind; }
    }

    private final WeakHashMap<View, Target> views = new WeakHashMap<>();
    private final WeakHashMap<ViewGroup, java.lang.ref.WeakReference<BarRenderer>> bars = new WeakHashMap<>();
    private BarOptions options = BarOptions.SAFE;
    java.util.function.Consumer<String> reporter;
    private String up = "↑ —", down = "↓ —";

    void watch(ViewGroup root) {
        java.lang.ref.WeakReference<BarRenderer> ref = bars.get(root);
        if (ref != null && ref.get() != null && ref.get().alive()) return;
        BarRenderer bar = new BarRenderer(root, slots -> {
            if (reporter != null) reporter.accept(slots);
        });
        bars.put(root, new java.lang.ref.WeakReference<>(bar));
        bar.battery(percent, charging);
        bar.configure(options, rules, route);
        bar.tick(up, down);
    }

    private float previousExpansion = -1;
    // HyperOS can swap the header row without a layout request. Read the bound
    // icons again at both ends, never write the system's expansion or animation.
    void expansion(float progress) {
        if (progress == previousExpansion || !(progress >= 0 && progress <= 1)) return;
        boolean edge = previousExpansion <= .001f || previousExpansion >= .999f
                || progress <= .001f || progress >= .999f;
        previousExpansion = progress;
        for (java.lang.ref.WeakReference<BarRenderer> ref : bars.values()) {
            BarRenderer renderer = ref.get();
            if (renderer != null) renderer.transition(edge);
        }
    }

    private int percent = -1;
    private boolean charging;

    void battery(int level, boolean plugged) {
        if (percent == level && charging == plugged) return;
        percent = level;
        charging = plugged;
        for (java.lang.ref.WeakReference<BarRenderer> ref : bars.values()) {
            BarRenderer bar = ref.get();
            if (bar != null) bar.battery(level, plugged);
        }
    }

    void tick(String up, String down) {
        this.up = up;
        this.down = down;
        for (java.lang.ref.WeakReference<BarRenderer> ref : bars.values()) {
            BarRenderer bar = ref.get();
            if (bar != null) bar.tick(up, down);
        }
    }

    private Rules rules = Rules.DEFAULTS;
    private int route;

    static String id(View view) {
        if (view.getId() <= 0) return "";
        try {
            return view.getResources().getResourceEntryName(view.getId()).toLowerCase(Locale.ROOT);
        } catch (RuntimeException missingId) {
            return "";
        }
    }

    void attach(View v) {
        if (v instanceof ViewGroup) {
            if (BarRenderer.isRoot((ViewGroup) v)) watch((ViewGroup) v);
            return;
        }
        if (views.containsKey(v)) return;
        String name = id(v);
        if (name.equals("clock") || name.equals("mobile_signal") || name.equals("wifi_signal")) {
            ViewGroup root = BarRenderer.ancestor(v);
            if (root != null) watch(root);
        }
        if (!(v instanceof ImageView || v instanceof TextView)
                && !name.contains("type") && !name.contains("signal") && !name.startsWith("wifi") && !name.startsWith("mobile")) return;
        if (!name.isEmpty() && !name.equals("icon") && !name.startsWith("wifi")
                && !name.startsWith("mobile") && !name.startsWith("wlan")
                && !name.contains("signal") && !name.contains("type")) return;
        StringBuilder path = new StringBuilder();
        View parent = v;
        for (int i = 0; i < 12 && parent.getParent() instanceof View; i++) {
            parent = (View) parent.getParent();
            if (parent instanceof ViewGroup && bars.containsKey((ViewGroup)parent)) {
                path.append("system_icons ");
                break;
            }
            path.append(id(parent)).append(' ');
            if (parent.getClass().getSimpleName().endsWith("StatusIconContainer")) path.append("statusiconcontainer ");
        }
        int kind = Rules.icon(name, path.toString());
        if (kind == 0 || (name.isEmpty() && !(v instanceof ImageView))) return;
        Diagnostics.event("target=" + name + " kind=" + kind);
        Target target = new Target(kind);
        views.put(v, target);
        v.addOnAttachStateChangeListener(this);
        apply(v, target);
    }

    @Override public void onViewAttachedToWindow(View v) { }
    @Override public void onViewDetachedFromWindow(View v) {
        Target old = views.remove(v);
        v.removeOnAttachStateChangeListener(this);
        if (old != null) reset(v, old);
    }

    void update(Rules rules, int route) {
        update(rules, route, options);
    }

    void update(Rules rules, int route, BarOptions options) {
        this.options = options;
        this.rules = rules;
        this.route = route;
        for (java.lang.ref.WeakReference<BarRenderer> ref : bars.values()) {
            BarRenderer bar = ref.get();
            if (bar != null) bar.configure(options, rules, route);
        }
        for (View v : new ArrayList<>(views.keySet())) {
            Target target = views.get(v);
            if (target != null && v != null) apply(v, target);
        }
    }

    private void apply(View v, Target target) {
        try {
            int mask = v.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            int tint = rules.tint(target.kind, route, mask == Configuration.UI_MODE_NIGHT_YES);
            if (tint == 0) {
                reset(v, target);
                return;
            }
            int layer = v.getLayerType();
            // Respect an existing custom layer. Never edit the drawable or text color:
            // the ROM can continue to change both while our temporary layer is on.
            if (layer != View.LAYER_TYPE_NONE && (target.applied == 0
                    || layer != View.LAYER_TYPE_HARDWARE || target.applied == tint)) return;
            Paint paint = new Paint();
            paint.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN));
            v.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
            target.applied = tint;
        } catch (RuntimeException unavailable) {
            reset(v, target);
        }
    }

    private static void reset(View v, Target target) {
        try {
            if (target.applied != 0 && v.getLayerType() == View.LAYER_TYPE_HARDWARE) {
                v.setLayerType(View.LAYER_TYPE_NONE, null);
            }
        } catch (RuntimeException ignored) {
            // A ROM-specific view must never interrupt SystemUI teardown.
        }
        target.applied = 0;
    }

    int size() { return views.size(); }
}
