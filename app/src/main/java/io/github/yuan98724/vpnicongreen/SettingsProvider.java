package io.github.yuan98724.vpnicongreen;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/** Settings are read-only to SystemUI. The host reports resource names and bounded module diagnostics. */
public final class SettingsProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://io.github.yuan98724.vpnicongreen.settings/colors");
    private static final String[] COLUMNS = {"light", "dark", "enabled", "features", "clock", "sides", "styles"};

    private static SharedPreferences prefs(Context context) {
        return context.createDeviceProtectedStorageContext().getSharedPreferences("appearance", Context.MODE_PRIVATE);
    }

    static Rules local(Context c) {
        SharedPreferences p = prefs(c);
        return new Rules(p.getInt("light", Rules.GREEN), p.getInt("dark", Rules.GREEN),
                p.getInt("enabled", Rules.ALL));
    }

    static BarOptions options(Context c) {
        SharedPreferences p = prefs(c);
        return new BarOptions(p.getInt("features", BarOptions.DEFAULT.flags),
                p.getString("clock", "HH:mm"), p.getString("sides", ""), p.getString("styles", ""));
    }

    static void saveOptions(Context c, BarOptions options) {
        prefs(c).edit().putInt("features", options.flags).putString("clock", options.format)
                .putString("sides", options.encode()).putString("styles", options.serializeStyles()).apply();
        c.getContentResolver().notifyChange(URI, null, 0);
    }

    static final class Snapshot {
        final Rules colors;
        final BarOptions options;
        Snapshot(Cursor row) {
            colors = new Rules(row.getInt(0), row.getInt(1), row.getInt(2));
            options = row.getColumnCount() < 6 ? BarOptions.SAFE :
                    new BarOptions(row.getInt(3), row.getString(4), row.getString(5), row.getColumnCount() < 7 ? "" : row.getString(6));
        }
    }

    static void save(Context c, Rules rules) {
        prefs(c).edit().putInt("light", rules.light).putInt("dark", rules.dark)
                .putInt("enabled", rules.enabled).apply();
        c.getContentResolver().notifyChange(URI, null, 0);
    }

    static Snapshot snapshot(Context c) {
        try (Cursor cursor = c.getContentResolver().query(URI, null, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) throw new IllegalStateException("No preferences");
            return new Snapshot(cursor);
        }
    }

    static Rules read(Context c) { return snapshot(c).colors; }

    static String discovered(Context c) { return prefs(c).getString("slots", ""); }

    static String details(Context c) { return prefs(c).getString("parts", ""); }

    // Only stable SystemUI slot identifiers, never notification contents or app names.
    @Override public android.os.Bundle call(String method, String arg, android.os.Bundle extras) {
        requireSystemUI();
        if ("trace".equals(method)) {
            LogStore.append(getContext(), arg);
            return android.os.Bundle.EMPTY;
        }
        if (!"slots".equals(method) || arg == null || arg.length() > 8192) return null;
        java.util.TreeSet<String> ids = new java.util.TreeSet<>();
        for (String name : discovered(getContext()).split(",")) if (BarOptions.validSlot(name)) ids.add(name);
        int divider = arg.indexOf('|');
        String keys = divider < 0 ? arg : arg.substring(0, divider);
        java.util.TreeSet<String> parts = new java.util.TreeSet<>();
        if (divider >= 0) for (String part : arg.substring(divider + 1).split(","))
            if (BarOptions.validSlot(part) && parts.size() < 90) parts.add(part);
        for (String name : keys.split(",")) {
            if (ids.size() >= 128) break;
            if (BarOptions.validSlot(name)) ids.add(name);
        }
        SharedPreferences.Editor save = prefs(getContext()).edit().putString("slots", String.join(",", ids));
        if (!parts.isEmpty()) save.putString("parts", String.join(",", parts));
        save.apply();
        return android.os.Bundle.EMPTY;
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        requireSystemUI();
        if (!URI.equals(uri)) throw new IllegalArgumentException();
        Rules rules = local(getContext());
        BarOptions bar = options(getContext());
        MatrixCursor result = new MatrixCursor(COLUMNS, 1);
        result.addRow(new Object[]{rules.light, rules.dark, rules.enabled, bar.flags, bar.format, bar.encode(), bar.serializeStyles()});
        return result;
    }

    private void requireSystemUI() {
        if (android.os.Binder.getCallingUid() != android.os.Process.myUid()
                && !"com.android.systemui".equals(getCallingPackage())) {
            throw new SecurityException("SystemUI only");
        }
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
}
