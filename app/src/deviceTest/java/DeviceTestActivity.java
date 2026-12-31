package io.github.yuan98724.vpnicongreen;

import android.app.Activity;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Debug-only fixture. Renders real view layers, no LSPosed or system privileges required. */
public final class DeviceTestActivity extends Activity {
    private static final int WHITE = Color.WHITE, RED = Color.RED, BLUE = 0xff1234fe;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final IconTracker tracker = new IconTracker();
    private LinearLayout area;
    private final ImageView[] icons = new ImageView[7];
    private TextView label;
    private View custom;
    private boolean changed;
    private Rules original;
    private final Rules test = new Rules(BLUE, 0xff10cdef, Rules.ALL);
    private int tint;
    private final ContentObserver observer = new ContentObserver(handler) {
        @Override public void onChange(boolean self) { changed = true; }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        original = SettingsProvider.local(this);
        getContentResolver().registerContentObserver(SettingsProvider.URI, false, observer);
        SettingsProvider.save(this, test);
        Rules read = SettingsProvider.read(this);
        check(read.dark == test.dark && read.light == test.light && read.enabled == test.enabled, "settings");
        tint = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES ? test.dark : test.light;
        area = new LinearLayout(this);
        area.setId(R.id.system_icons);
        area.setOrientation(LinearLayout.VERTICAL);
        area.setGravity(Gravity.CENTER);
        area.setBackgroundColor(Color.BLACK);
        setContentView(area);
        int[] ids = {R.id.wifi_signal, R.id.mobile_signal, R.id.mobile_signal_2, R.id.mobile_in,
                R.id.vpn, R.id.wifi_icon, R.id.mobile_signal};
        LinearLayout notifications = new LinearLayout(this);
        notifications.setId(R.id.notification_icon_area);
        for (int i = 0; i < ids.length; i++) {
            ImageView v = new ImageView(this);
            icons[i] = v;
            v.setImageDrawable(new ColorDrawable(WHITE));
            v.setScaleType(ImageView.ScaleType.FIT_XY);
            v.setId(ids[i]);
            if (i == 5) {
                area.addView(notifications, 100, 60);
                notifications.addView(v, 100, 60);
            } else {
                area.addView(v, 100, 60);
            }
        }
        icons[6].setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        label = new TextView(this);
        label.setText("5G");
        label.setTextSize(19);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(WHITE);
        label.setId(R.id.mobile_type);
        area.addView(label, 100, 64);
        custom = new View(this) {
            final Paint paint = new Paint();
            @Override protected void onDraw(Canvas canvas) {
                paint.setColor(WHITE);
                canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
            }
        };
        custom.setId(R.id.network_type);
        area.addView(custom, 100, 60);
        area.post(() -> {
            for (ImageView v : icons) tracker.attach(v);
            tracker.attach(label);
            tracker.attach(custom);
            tracker.attach(icons[0]);
            check(tracker.size() == 6, "selection");
            tracker.update(read, Rules.MOBILE);
            capture(0);
        });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private void capture(int step) {
        handler.postDelayed(() -> {
            View decor = getWindow().getDecorView();
            Bitmap bmp = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
            PixelCopy.request(getWindow(), bmp, status -> {
                check(status == PixelCopy.SUCCESS, "PixelCopy " + status);
                verify(bmp, step);
                bmp.recycle();
            }, handler);
        }, 275);
    }

    private void color(Bitmap bmp, View view, int expected) {
        int[] pos = new int[2];
        view.getLocationInWindow(pos);
        int actual = bmp.getPixel(pos[0] + view.getWidth() / 2, pos[1] + view.getHeight() / 2);
        if (view == label) {
            for (int y = pos[1]; y < pos[1] + view.getHeight(); y++)
                for (int x = pos[0]; x < pos[0] + view.getWidth(); x++)
                    if (bmp.getPixel(x, y) == expected) return;
        }
        check(actual == expected, "id=" + getResources().getResourceEntryName(view.getId())
                + " expected " + Rules.hex(expected) + " was " + Rules.hex(actual));
    }

    private void verify(Bitmap image, int step) {
        check(changed, "missing ContentObserver update");
        for (int i = 3; i <= 6; i++) color(image, icons[i], WHITE);
        check(icons[6].getLayerType() == View.LAYER_TYPE_SOFTWARE, "existing layer");
        color(image, icons[0], step == 2 ? tint : WHITE);
        color(image, icons[1], step < 2 ? tint : RED);
        color(image, icons[2], step < 2 ? tint : WHITE);
        color(image, custom, step == 0 ? tint : WHITE);
        color(image, label, step == 0 ? tint : RED);
        if (step == 0) {
            label.setTextColor(RED);
            label.setText("4G");
            icons[1].setImageDrawable(new ColorDrawable(RED));
            tracker.update(test.withFlag(Rules.TYPE, false), Rules.MOBILE);
        } else if (step == 1) {
            tracker.update(test, Rules.WIFI);
        } else if (step == 2) {
            area.removeView(icons[0]);
            check(icons[0].getLayerType() == View.LAYER_TYPE_NONE && tracker.size() == 5, "detach");
            area.addView(icons[0], 0, new LinearLayout.LayoutParams(100, 60));
            tracker.attach(icons[0]);
            tracker.update(test, 0);
        } else {
            area.removeAllViews();
            check(tracker.size() == 0, "clear");
            getContentResolver().unregisterContentObserver(observer);
            SettingsProvider.save(this, original);
            Log.i("VpnIconGreenTest", "PASS PixelCopy, redraw, dual SIM, 4G/5G, custom view, detach, preferences " + Rules.hex(tint));
            finish();
            return;
        }
        capture(step + 1);
    }
}
