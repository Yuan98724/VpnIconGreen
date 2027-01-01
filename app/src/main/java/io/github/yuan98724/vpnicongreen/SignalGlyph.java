package io.github.yuan98724.vpnicongreen;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One read-only signal source per slot. Never change SystemUI's subscriptions or drawables. */
final class SignalGlyph {
    private static final Pattern CELL = Pattern.compile(
            "stat_sys_signal_([0-5])(?:_no_voice)?(?:_dark|_light|_tint)?");
    private static final Pattern WLAN = Pattern.compile(
            "(?:stat_sys|ic)_wifi_signal_([0-4])(?:_dark|_light|_tint)?");
    // Installed only inside the SystemUI process, for image views without Xiaomi's resource tag.
    static ToIntFunction<ImageView> imageResource;
    interface Sample { int bars(); }

    private final ImageView image;
    private final boolean wifi;
    private Drawable previous;
    private int previousId, packed = -1;
    int level = -1;
    String source = "missing";

    SignalGlyph(View view, boolean wifi) {
        image = view instanceof ImageView ? (ImageView) view : null;
        this.wifi = wifi;
    }

    static int decode(String name, boolean wifi) {
        Matcher match = (wifi ? WLAN : CELL).matcher(name);
        if (!match.matches()) return -1;
        return Math.min(4, match.group(1).charAt(0) - '0');
    }

    boolean update() {
        if (image == null) return false;
        Drawable d = image.getDrawable();
        Object tag = image.getTag();
        int id = tag instanceof Integer ? (Integer) tag : 0;
        int state = d == null ? -1 : d.getLevel();
        if (previous == d && previousId == id && packed == state) return false;
        previous = d;
        previousId = id;
        packed = state;
        int old = level;
        level = -1;
        source = "missing";
        if (d instanceof Sample) {
            level = ((Sample) d).bars();
            source = "sample";
        } else if (d != null) {
            String name = resourceName(id);
            if (name.isEmpty() && imageResource != null) name = resourceName(imageResource.applyAsInt(image));
            if (!name.isEmpty()) {
                level = decode(name, wifi);
                // The log needs to explain ROM fallbacks, not record signal history.
                source = level >= 0 ? "resource" :
                        name.matches("(?:stat_sys_|ic_)[a-z0-9_]{1,60}") ? name : "unrecognized";
            } else if (!wifi && d.getClass().getSimpleName().equals("SignalDrawable")
                    && (state >>> 16) == 0 && ((state >> 8) & 255) == 5 && (state & 255) <= 4) {
                level = state & 255;
                source = "drawable";
            } else source = "untagged";
        }
        return level != old;
    }

    private String resourceName(int id) {
        if (id <= 0) return "";
        try {
            android.content.res.Resources res = image.getResources();
            return "drawable".equals(res.getResourceTypeName(id)) ? res.getResourceEntryName(id) : "";
        } catch (android.content.res.Resources.NotFoundException ignored) {
            return "";
        }
    }

    int ink(int tint, int fallback) {
        if (tint != 0) return tint;
        ColorStateList list = image.getImageTintList();
        if (list != null) return list.getColorForState(image.getDrawableState(), fallback);
        Drawable d = image.getDrawable();
        return d instanceof ColorDrawable ? ((ColorDrawable)d).getColor() : fallback;
    }

    // Dimensions measured from the reference, matching MonwF/customiuizer's thick variant.
    // Both rows occupy the same 55 x 37 ink box. Inverting swaps sources, never the geometry.
    private static final int[] COLUMNS = {0, 15, 30, 46};
    static void dual(Canvas c, Paint paint, float x, float width, int top, int bottom, int a, int b) {
        int save = c.save();
        float unit = width / 55f;
        c.translate(x, -18.5f * unit);
        c.scale(unit, unit);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 4; i++) {
            float left = COLUMNS[i];
            shade(paint, a, top > i);
            c.drawRoundRect(left, 12 - i * 4, left + 9, 24, 3, 3, paint);
            shade(paint, b, bottom > i);
            c.drawRoundRect(left, 28, left + 9, 37, 3, 3, paint);
        }
        c.restoreToCount(save);
    }

    private static void shade(Paint p, int color, boolean on) {
        p.setColor(color);
        if (!on) p.setAlpha(Math.round(p.getAlpha() * .32f));
    }

    static void wifi(Canvas c, Paint p, Path point, float cx, float cy, float width, int bars, int ink) {
        int save = c.save();
        c.translate(cx, cy);
        c.scale(width / 51f, width / 51f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(7);
        shade(p, ink, bars >= 4);
        c.drawArc(-33, -15.5f, 33, 50.5f, 229, 82, false, p);
        shade(p, ink, bars >= 2);
        c.drawArc(-19.5f, -2, 19.5f, 37, 230, 80, false, p);
        shade(p, ink, bars >= 1);
        p.setStyle(Paint.Style.FILL);
        point.rewind();
        point.moveTo(-6, 10);
        point.quadTo(0, 5, 6, 10);
        point.quadTo(8, 11.5f, 6, 14);
        point.lineTo(2, 18);
        point.quadTo(0, 20, -2, 18);
        point.lineTo(-6, 14);
        point.quadTo(-8, 11.5f, -6, 10);
        point.close();
        c.drawPath(point, p);
        c.restoreToCount(save);
    }
}
