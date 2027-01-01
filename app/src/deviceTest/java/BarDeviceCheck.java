package io.github.yuan98724.vpnicongreen;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.util.Log;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static io.github.yuan98724.vpnicongreen.BarOptions.*;

/** On-device checks for the visual layout, including restore after detaching the bar. */
final class BarDeviceCheck {
    private static final int SIM_A = 0xfff08010, SIM_B = 0xffee11bb, WIFI = 0xff1d3bdd;
    private static final int BADGE = 0xff00aaff, KEY = 0xffef0101, EXTRA = 0xffa020fa;
    private static final int VPN = 0xff00dd66, NOTICE = 0xffaaaadd, GENERATION = 0xffaac100;
    private final Rules colors = new Rules(VPN, VPN, Rules.ALL);
    private final IconTracker tracker = new IconTracker();
    private final Activity context;
    private final FrameLayout bar;
    private LinearLayout first, second, wireless, tray;
    private View extra;
    private ImageView signal, wifi, plus, notice;
    private TextView label;
    private int posX, posY, step, uploadTop, uploadBottom;
    private BarOptions options = DEFAULT;
    private String observed = "";

    BarDeviceCheck(Activity c) {
        context = c;
        bar = new FrameLayout(c);
    }

    private int dp(int n) { return Math.round(context.getResources().getDisplayMetrics().density * n); }

    void start() {
        FrameLayout screen = new FrameLayout(context);
        screen.addView(bar, new FrameLayout.LayoutParams(-1, dp(42), Gravity.CENTER));
        bar.setBackgroundColor(Color.BLACK);
        bar.setId(R.id.status_bar_contents);
        LinearLayout left = row(R.id.notification_icons);
        notice = icon(0, NOTICE);
        left.addView(notice, dp(12), dp(14));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, dp(32), Gravity.LEFT | Gravity.CENTER_VERTICAL);
        params.leftMargin = dp(55);
        bar.addView(left, params);
        TextView clock = text(R.id.clock, "09:41", Color.WHITE);
        bar.addView(clock, new FrameLayout.LayoutParams(dp(49), dp(22), Gravity.LEFT | Gravity.CENTER_VERTICAL));
        tray = row(R.id.system_icons);
        bar.addView(tray, new FrameLayout.LayoutParams(-2, dp(28), Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        tray.addView(icon(R.id.vpn, KEY), dp(12), dp(14));
        first = row(R.id.mobile_combo);
        label = text(R.id.mobile_type_single, "5G", BADGE);
        first.addView(label, dp(18), dp(14));
        plus = icon(R.id.mobile_special_5g, EXTRA);
        first.addView(plus, dp(5), dp(8));
        signal = icon(R.id.mobile_signal, SIM_A);
        first.addView(signal, dp(17), dp(14));
        tray.addView(first);
        second = row(R.id.mobile_combo);
        second.addView(icon(R.id.mobile_signal, SIM_B), dp(17), dp(14));
        tray.addView(second);
        wireless = row(R.id.wifi_combo);
        wifi = icon(R.id.wifi_signal, WIFI);
        wireless.addView(wifi, dp(14), dp(14));
        wireless.addView(icon(R.id.wifi_standard, GENERATION), dp(6), dp(9));
        tray.addView(wireless);
        tray.addView(icon(R.id.battery, Color.GRAY), dp(20), dp(14));
        tracker.reporter = value -> observed = value;
        context.setContentView(screen);
        bar.post(() -> {
            register(bar);
            run();
        });
    }

    private void register(View v) {
        tracker.attach(v);
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i = 0; i < group.getChildCount(); i++) register(group.getChildAt(i));
        }
    }

    private LinearLayout row(int id) {
        LinearLayout row = new LinearLayout(context);
        row.setId(id);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private ImageView icon(int id, int color) {
        ImageView icon = new ImageView(context);
        if (id != 0) icon.setId(id);
        icon.setScaleType(ImageView.ScaleType.FIT_XY);
        icon.setImageDrawable(new ColorDrawable(color));
        return icon;
    }

    private TextView text(int id, String value, int color) {
        TextView text = new TextView(context);
        text.setId(id);
        text.setTextColor(color);
        text.setText(value);
        text.setSingleLine(true);
        text.setTextSize(11);
        text.setGravity(Gravity.CENTER);
        return text;
    }

    private void run() {
        int route = 0;
        switch (step) {
            case 1:
                options = options.toggle(INVERT_SIM, true).toggle(DOWN_FIRST, true);
                break;
            case 2:
                options = options.pin("wifi", LEFT).pin("notifications", RIGHT).clock("HH:mm:ss");
                break;
            case 3:
                route = Rules.VPN;
                break;
            case 4:
                route = Rules.WIFI;
                break;
            case 5:
                second.setVisibility(View.GONE);
                options = options.pin("clock", RIGHT);
                break;
            case 6:
                second.setVisibility(View.VISIBLE);
                extra = icon(R.id.bluetooth, Color.YELLOW);
                tray.addView(extra, dp(110), dp(16));
                options = DEFAULT.pin("bluetooth", RIGHT).pin("battery", RIGHT)
                        .pin("vpn", RIGHT).pin("mobile", RIGHT).pin("wifi", RIGHT)
                        .pin("clock", RIGHT).pin("network_speed", RIGHT).pin("notifications", RIGHT);
                break;
            case 7:
                tray.removeView(extra);
                options = SAFE;
                break;
        }
        tracker.update(colors, route, options);
        tracker.tick("↑ 1", "↓ 888 K/s");
        bar.postDelayed(() -> {
            View decor = context.getWindow().getDecorView();
            Bitmap screen = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
            PixelCopy.request(context.getWindow(), screen, result -> {
                require(result == PixelCopy.SUCCESS, "readback");
                verify(screen);
                screen.recycle();
            }, bar.getHandler());
        }, 275);
    }

    private void require(boolean condition, String msg) {
        if (!condition) throw new AssertionError("frame " + step + " " + msg);
    }

    private Rect bounds(Bitmap b, int color) {
        Rect r = new Rect();
        for (int y = 0; y < bar.getHeight(); y++) {
            for (int x = 0; x < bar.getWidth(); x++) {
                if (b.getPixel(x + posX, y + posY) == color) r.union(x, y, x + 1, y + 1);
            }
        }
        return r;
    }

    private int ink(Bitmap b, boolean upper) {
        int count = 0;
        int mid = bar.getHeight()/2;
        for (int y = upper ? mid - dp(10) : mid; y < (upper ? mid : mid + dp(10)); y++)
            for (int x = dp(52); x < dp(96); x++)
                if (Color.green(b.getPixel(posX+x, posY+y)) > 140) count++;
        return count;
    }

    private void verify(Bitmap bitmap) {
        int[] pos = new int[2];
        bar.getLocationInWindow(pos);
        posX = pos[0]; posY = pos[1];
        Rect a = bounds(bitmap, SIM_A), b = bounds(bitmap, SIM_B), w = bounds(bitmap, WIFI);
        Rect key = bounds(bitmap, KEY), n = bounds(bitmap, NOTICE), mark = bounds(bitmap, EXTRA);
        Rect tag = bounds(bitmap, BADGE), gen = bounds(bitmap, GENERATION);
        int center = bar.getWidth() / 2;
        require(observed.contains("notification_1") && observed.contains("mobile"), "discovery " + observed);
        require(!key.isEmpty() && key.width() <= dp(14), "duplicate or missing VPN key");
        require(!n.isEmpty() && n.width() <= dp(14), "notification");
        if (step <= 2 || step == 4) {
            require(!a.isEmpty() && !b.isEmpty() && Math.abs(a.left - b.left) < 3, "stack " + a + " " + b);
            require((a.top < b.top) == (step == 0), "swap");
            require(!mark.isEmpty() && !tag.isEmpty() && mark.right <= a.left, "5G-A after swap " + tag + " " + mark);
        }
        if (step == 0) {
            uploadTop = ink(bitmap, true); uploadBottom = ink(bitmap, false);
            require(uploadTop > 0 && uploadBottom > uploadTop, "speed initial " + uploadTop + " " + uploadBottom);
        } else if (step == 1) {
            require(ink(bitmap, true) > ink(bitmap, false), "speed direction");
        } else if (step == 2) {
            require(w.right < center && !w.isEmpty() && n.left > center && !gen.isEmpty(), "move slots");
        } else if (step == 3) {
            require(a.isEmpty() && b.isEmpty() && w.isEmpty() && tag.isEmpty()
                    && gen.isEmpty() && mark.isEmpty() && bounds(bitmap, VPN).width() > center / 2, "VPN all");
        } else if (step == 4) {
            require(gen.isEmpty() && w.isEmpty() && bounds(bitmap, VPN).right < center, "Wi-Fi only");
        } else if (step == 5) {
            require(!a.isEmpty() && b.isEmpty() && a.height() >= dp(12), "single SIM");
            require(bounds(bitmap, Color.WHITE).right > center, "clock right");
        } else if (step == 6) {
            require(extra.getClipBounds() == null && notice.getClipBounds() == null &&
                    !bounds(bitmap, Color.YELLOW).isEmpty(), "safe fallback for crowded status bar");
            require(observed.contains("mobile_special_5g") && observed.contains("wifi_standard"), "signal diagnostic");
        } else {
            require(a.right <= b.left && !a.isEmpty() && !b.isEmpty(), "stock signal");
            require(first.getClipBounds() == null && second.getClipBounds() == null
                    && notice.getClipBounds() == null && wireless.getClipBounds() == null, "restore");
            tracker.update(colors, Rules.VPN, DEFAULT);
            bar.postDelayed(() -> {
                ((ViewGroup)bar.getParent()).removeView(bar);
                require(first.getClipBounds() == null && tracker.size() == 0, "detach");
                Log.i("VpnIconGreenTest", "PASS 8 status bar frames, crowded layout, swap, split 5G-A, Wi-Fi digit, VPN, slots, clock, speed, single SIM, restore");
                context.finish();
            }, 150);
            return;
        }
        step++;
        run();
    }
}
