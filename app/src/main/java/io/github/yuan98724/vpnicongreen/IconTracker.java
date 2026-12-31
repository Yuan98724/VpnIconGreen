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
    private Rules rules = Rules.DEFAULTS;
    private int route;

    private static String id(View view) {
        if (view.getId() <= 0) return "";
        try {
            return view.getResources().getResourceEntryName(view.getId()).toLowerCase(Locale.ROOT);
        } catch (RuntimeException missingId) {
            return "";
        }
    }

    void attach(View v) {
        if (v instanceof ViewGroup || views.containsKey(v)) return;
        String name = id(v);
        if (!(v instanceof ImageView || v instanceof TextView)
                && !name.contains("type") && !name.contains("signal")) return;
        if (!name.isEmpty() && !name.equals("icon") && !name.startsWith("wifi")
                && !name.startsWith("mobile") && !name.startsWith("wlan")
                && !name.contains("signal") && !name.contains("type")) return;
        StringBuilder path = new StringBuilder();
        View parent = v;
        for (int i = 0; i < 12 && parent.getParent() instanceof View; i++) {
            parent = (View) parent.getParent();
            path.append(id(parent)).append(' ');
        }
        int kind = Rules.icon(name, path.toString());
        if (kind == 0 || (name.isEmpty() && !(v instanceof ImageView))) return;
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
        this.rules = rules;
        this.route = route;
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
