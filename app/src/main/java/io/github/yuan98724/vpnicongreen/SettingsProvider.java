package io.github.yuan98724.vpnicongreen;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/** A read-only snapshot for SystemUI. No VPN state or user identifiers cross processes. */
public final class SettingsProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://io.github.yuan98724.vpnicongreen.settings/colors");
    private static final String[] COLUMNS = {"light", "dark", "enabled"};

    private static SharedPreferences prefs(Context context) {
        return context.createDeviceProtectedStorageContext().getSharedPreferences("appearance", Context.MODE_PRIVATE);
    }

    static Rules local(Context c) {
        SharedPreferences p = prefs(c);
        return new Rules(p.getInt("light", Rules.GREEN), p.getInt("dark", Rules.GREEN),
                p.getInt("enabled", Rules.ALL));
    }

    static void save(Context c, Rules rules) {
        prefs(c).edit().putInt("light", rules.light).putInt("dark", rules.dark)
                .putInt("enabled", rules.enabled).apply();
        c.getContentResolver().notifyChange(URI, null, 0);
    }

    static Rules read(Context c) {
        try (Cursor cursor = c.getContentResolver().query(URI, null, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) throw new IllegalStateException("No preferences");
            return new Rules(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2));
        }
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        if (android.os.Binder.getCallingUid() != android.os.Process.myUid()
                && !"com.android.systemui".equals(getCallingPackage())) {
            throw new SecurityException("SystemUI only");
        }
        if (!URI.equals(uri)) throw new IllegalArgumentException();
        Rules rules = local(getContext());
        MatrixCursor result = new MatrixCursor(COLUMNS, 1);
        result.addRow(new Object[]{rules.light, rules.dark, rules.enabled});
        return result;
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
}
