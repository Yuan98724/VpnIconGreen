package io.github.yuan98724.vpnicongreen;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A miniature SystemUI hierarchy using the same renderer, slot parser and tint code. */
final class Preview extends FrameLayout {
    private final IconTracker tracker = new IconTracker();
    private final TextView clock, network, generation;
    private final LinearLayout tray, wifi;
    private final ImageView vpn;
    private final SampleSlot hotspot;
    private boolean focusHotspot;
    private SampleSlot sample;

    // A neutral placeholder when the ROM-specific drawable is not available in this app.
    public static final class SampleSlot extends ImageView {
        final String slot;
        SampleSlot(Context c, String slot) { super(c); this.slot = slot; }
        public String getSlot() { return slot; }
    }

    void focusSlot(String slot, int ink) {
        if (slot.equals("hotspot")) { focusHotspot=true; return; }
        if (slot.equals("clock") || slot.equals("mobile") || slot.equals("network_speed")
                || slot.equals("wifi") || slot.equals("vpn") || slot.equals("battery")) return;
        sample = new SampleSlot(getContext(), slot);
        sample.setImageResource(slot.equals("bluetooth") ? android.R.drawable.stat_sys_data_bluetooth
                : slot.equals("alarm_clock") ? android.R.drawable.ic_lock_idle_alarm : android.R.drawable.ic_dialog_info);
        sample.setColorFilter(ink);
        tray.addView(sample, 0, new LinearLayout.LayoutParams(dp(14), dp(14)));
    }
    private final Glyph key = new Glyph(0), bars1 = new Glyph(1), bars2 = new Glyph(2),
            fan = new Glyph(3), battery = new Glyph(4), link = new Glyph(5);
    private BarOptions options = BarOptions.DEFAULT;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            tracker.tick("↑ 26 K/s", "↓ 1.8 M/s");
            if (options.has(BarOptions.CLOCK) && isAttachedToWindow())
                postDelayed(this, 1000 - System.currentTimeMillis() % 1000);
        }
    };

    Preview(Context c) {
        super(c);
        setId(R.id.status_bar_contents);
        clock = text(R.id.clock, "09:41", 14);
        addView(clock, new LayoutParams(-2, dp(24), Gravity.CENTER_VERTICAL | Gravity.LEFT));
        tray = group(R.id.system_icons);
        addView(tray, new LayoutParams(-2, dp(25), Gravity.CENTER_VERTICAL | Gravity.RIGHT));
        vpn = picture(R.id.vpn, key);
        tray.addView(vpn, dp(18), dp(17));
        hotspot = new SampleSlot(c, "hotspot");
        hotspot.setImageDrawable(link);
        hotspot.setScaleType(ImageView.ScaleType.FIT_XY);
        tray.addView(hotspot,dp(17),dp(16));
        LinearLayout first = group(R.id.mobile_combo);
        network = text(R.id.mobile_type_single, "5G-A", 10);
        first.addView(network, dp(26), dp(18));
        first.addView(picture(R.id.mobile_signal, bars1), dp(18), dp(16));
        tray.addView(first);
        LinearLayout second = group(R.id.mobile_combo);
        second.addView(picture(R.id.mobile_signal, bars2), dp(18), dp(16));
        tray.addView(second);
        wifi = group(R.id.wifi_combo);
        wifi.setPadding(dp(4), 0, dp(1), 0);
        wifi.addView(picture(R.id.wifi_signal, fan), dp(17), dp(16));
        generation = text(R.id.wifi_standard, "7", 10);
        wifi.addView(generation, dp(7), dp(18));
        tray.addView(wifi);
        tray.addView(picture(R.id.battery, battery), dp(24), dp(16));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        tracker.battery(83, false);
        register(this);
        removeCallbacks(refresh);
        post(refresh);
    }

    private void register(View view) {
        tracker.attach(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) register(group.getChildAt(i));
        }
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }

    void show(Rules rules, BarOptions options, boolean night, boolean connected, int ink, boolean wireless) {
        this.options = options;
        bars2.strength = wireless ? 4 : 2;
        clock.setTextColor(ink);
        network.setTextColor(ink);
        generation.setTextColor(ink);
        for (Glyph glyph : new Glyph[]{key, bars1, bars2, fan, battery, link}) {
            glyph.ink = ink;
            glyph.invalidateSelf();
        }
        vpn.setVisibility(connected ? VISIBLE : GONE);
        boolean tether = focusHotspot || !wireless;
        hotspot.setVisibility(tether ? VISIBLE : GONE);
        wifi.setVisibility(!tether ? VISIBLE : GONE);
        if (tether && options.side("network_speed")==BarOptions.AUTO)
            options=options.pin("network_speed",BarOptions.RIGHT);
        int active = options.has(BarOptions.BOTH) ? Rules.VPN : wireless ? Rules.WIFI : Rules.MOBILE;
        int color = night ? rules.dark : rules.light;
        tracker.update(new Rules(color, color, rules.enabled), connected ? active : 0, options);
        removeCallbacks(refresh);
        post(refresh);
        requestLayout();
    }

    private LinearLayout group(int id) {
        LinearLayout v = new LinearLayout(getContext());
        v.setId(id);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private TextView text(int id, String value, int size) {
        TextView v = new TextView(getContext());
        v.setId(id);
        v.setText(value);
        v.setSingleLine();
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private ImageView picture(int id, Glyph image) {
        ImageView v = new ImageView(getContext());
        v.setId(id);
        v.setImageDrawable(image);
        v.setScaleType(ImageView.ScaleType.FIT_XY);
        return v;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    // Only the editor supplies sample levels.
    private static final class Glyph extends Drawable implements SignalGlyph.Sample {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();
        final int type;
        int ink, strength = 4;
        @Override public int bars() { return type == 3 ? 3 : strength; }
        Glyph(int type) { this.type = type; }
        @Override public void draw(Canvas c) {
            c.save();
            c.scale(getBounds().width() / 20f, getBounds().height() / 18f);
            p.setColor(ink);
            p.setStyle(Paint.Style.FILL);
            if (type == 0) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2);
                c.drawCircle(5, 9, 3, p);
                c.drawLine(8, 9, 17, 9, p);
                c.drawLine(15, 9, 15, 12, p);
            } else if (type == 1 || type == 2) {
                for (int i = 0; i < 4; i++) {
                    if (i >= bars()) p.setAlpha(72);
                    c.drawRoundRect(i * 5 + .5f, 12.8f - 4 * i, i * 5 + 4.2f, 17.3f, 1, 1, p);
                }
            } else if (type == 5) {
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.1f);
                for (int i=0; i<2; i++) {
                    path.rewind();
                    path.moveTo(9,13);
                    path.lineTo(7,13);
                    path.cubicTo(1,13,1,5,7,5);
                    path.lineTo(9,5);
                    c.drawPath(path,p);
                    c.rotate(180,10,9);
                }
                c.drawLine(7,9,13,9,p);
            } else if (type == 3) {
                SignalGlyph.wifi(c, p, path, 10, 9, 20, bars(), ink);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.3f);
                c.drawRoundRect(2, 3, 17, 15, 3, 3, p);
                c.drawLine(19, 7, 19, 11, p);
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(3.7f, 5, 13.8f, 13, 1, 1, p);
            }
            c.restore();
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
