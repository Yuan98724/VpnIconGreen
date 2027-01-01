package io.github.yuan98724.vpnicongreen;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** App-private rotating event store. Explicit exports are the only shared copies. */
final class LogStore {
    static final long[] WINDOWS = {600000L, 3600000L, 0L};
    private static final long MAX_BYTES = 96 * 1024;

    private static File file(Context c, String name) {
        return new File(c.createDeviceProtectedStorageContext().getFilesDir(), "status-" + name + ".log");
    }

    static synchronized void append(Context c, String batch) {
        if (batch == null || batch.length() > 65536) return;
        try {
            File now = file(c, "current"), old = file(c, "previous");
            for (String row : batch.split("\n")) {
                int tab = row.indexOf('\t');
                if (tab != 13 || row.length() > 1024 || !row.substring(0, tab).matches("[0-9]{13}")) continue;
                String value = row.substring(tab + 1);
                if (!value.matches("[A-Za-z0-9_.,:= /$|+-]{1,960}")) continue;
                byte[] bytes = (row + "\n").getBytes(StandardCharsets.UTF_8);
                if (now.length() + bytes.length > MAX_BYTES) {
                    if (old.exists() && !old.delete()) return;
                    if (!now.renameTo(old)) return;
                }
                try (FileOutputStream out = new FileOutputStream(now, true)) {
                    out.write(bytes);
                }
            }
        } catch (IOException | RuntimeException unavailable) {
            android.util.Log.w("VpnIconGreen", "Cannot save module events");
        }
    }

    static synchronized boolean clear(Context c) {
        File a = file(c, "current"), b = file(c, "previous");
        return (!a.exists() || a.delete()) & (!b.exists() || b.delete());
    }

    private static synchronized int history(Context c, long since, StringBuilder text, SimpleDateFormat stamp)
            throws IOException {
        int count = 0;
        for (String name : new String[]{"previous", "current"}) {
            File source = file(c, name);
            if (!source.isFile()) continue;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    new FileInputStream(source), StandardCharsets.UTF_8))) {
                for (String row; (row = reader.readLine()) != null;) {
                    int tab = row.indexOf('\t');
                    if (tab < 1) continue;
                    long when;
                    try { when = Long.parseLong(row.substring(0, tab)); }
                    catch (NumberFormatException bad) { continue; }
                    if (when < since) continue;
                    text.append(stamp.format(new Date(when))).append("  ").append(row.substring(tab + 1)).append('\n');
                    count++;
                }
            }
        }
        return count;
    }

    static String compose(Context c, int period) throws IOException {
        long now = System.currentTimeMillis();
        long duration = WINDOWS[period];
        SimpleDateFormat stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.ROOT);
        BarOptions bar = SettingsProvider.options(c);
        Rules colors = SettingsProvider.local(c);
        StringBuilder text = new StringBuilder("VpnIconGreen · 模块诊断 / Module diagnostics\n");
        text.append("Version 2.1-os4.2 (202)\n")
                .append("Exported ").append(stamp.format(new Date(now))).append('\n')
                .append("Device ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" · Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                .append("Build ").append(Build.DISPLAY).append("\n\n")
                .append("当前设置 / Current settings\n")
                .append("stack=").append(bar.has(BarOptions.STACK)).append(" swapSIM=").append(bar.has(BarOptions.INVERT_SIM))
                .append(" speed=").append(bar.has(BarOptions.SPEED)).append(" downloadFirst=").append(bar.has(BarOptions.DOWN_FIRST))
                .append(" customClock=").append(bar.has(BarOptions.CLOCK)).append(" tickMs=").append(bar.cadence()).append('\n')
                .append("tintBoth=").append(bar.has(BarOptions.BOTH))
                .append(" wifi=").append((colors.enabled & Rules.WIFI) != 0)
                .append(" mobile=").append((colors.enabled & Rules.MOBILE) != 0)
                .append(" type=").append((colors.enabled & Rules.TYPE) != 0)
                .append(" light=").append(Rules.hex(colors.light)).append(" dark=").append(Rules.hex(colors.dark)).append('\n')
                .append("positions (1=left, 2=right) ").append(bar.encode()).append('\n')
                .append("Observed slots ").append(SettingsProvider.discovered(c)).append('\n')
                .append("Signal IDs ").append(SettingsProvider.details(c)).append("\n\n")
                .append("系统界面事件 / SystemUI events · ")
                .append(duration == 0 ? "retained" : (duration / 60000) + " min").append('\n');
        int count = history(c, duration == 0 ? 0 : now - duration, text, stamp);
        if (count == 0) text.append("此时段未收到模块事件。请确认作用域并重启，复现后再导出。\n")
                .append("No module events in the selected interval. Check scope, reboot and reproduce.\n");
        text.append("Events: ").append(count).append('\n');
        return text.toString();
    }

    static String filename() {
        return "VpnIconGreen-" + new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(new Date()) + ".txt";
    }

    static String export(Context c, int period, Uri chosen) throws IOException {
        byte[] bytes = compose(c, period).getBytes(StandardCharsets.UTF_8);
        ContentResolver resolver = c.getContentResolver();
        String name = filename();
        Uri uri = chosen;
        boolean managed = Build.VERSION.SDK_INT >= 29 && chosen == null;
        if (managed) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        }
        if (uri == null) throw new IOException("No output URI");
        boolean saved = false;
        try {
            try (OutputStream out = resolver.openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("Cannot open file");
                out.write(bytes);
            }
            if (managed) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                if (resolver.update(uri, values, null, null) != 1) throw new IOException("Cannot publish export");
            }
            saved = true;
            try (Cursor cursor = resolver.query(uri, new String[]{MediaStore.MediaColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
            } catch (RuntimeException ignored) { /* The export itself succeeded. */ }
            return managed ? Environment.DIRECTORY_DOWNLOADS + "/" + name : name;
        } finally {
            if (managed && !saved) {
                try { resolver.delete(uri, null, null); } catch (RuntimeException ignored) {}
            }
        }
    }
}
