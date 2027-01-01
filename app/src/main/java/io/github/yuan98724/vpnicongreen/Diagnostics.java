package io.github.yuan98724.vpnicongreen;

import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import java.util.ArrayDeque;

/**
 * SystemUI side only. Calls on the render path enqueue compact, structured facts.
 * No Logcat access, network names, text contents, subscription IDs or exception messages.
 */
final class Diagnostics {
    private static volatile Diagnostics instance;
    private final Handler worker;
    private final Context app;
    private final ArrayDeque<String> pending = new ArrayDeque<>();
    private long window;
    private int count;
    private boolean scheduled, warned;

    private Diagnostics(Context app, Handler worker) {
        this.app = app;
        this.worker = worker;
    }

    static void connect(Context app, Handler worker) {
        instance = new Diagnostics(app, worker);
        event("module=2.1-os4.2 process=SystemUI started");
    }

    static void event(String value) {
        Diagnostics d = instance;
        if (d != null) d.enqueue(value);
    }

    static void error(String stage, Throwable t) {
        if (instance == null) return;
        String where = "";
        for (StackTraceElement frame : t.getStackTrace()) {
            String name = frame.getClassName();
            if (name.startsWith("io.github.yuan98724.vpnicongreen.")) {
                where = " at=" + name.substring(name.lastIndexOf('.') + 1)
                        + "." + frame.getMethodName() + ":" + frame.getLineNumber();
                break;
            }
        }
        event("error=" + stage + " cause=" + t.getClass().getSimpleName() + where);
    }

    private synchronized void enqueue(String value) {
        long now = SystemClock.elapsedRealtime();
        if (now - window >= 60000) { window = now; count = 0; }
        if (++count > 100 || (count > 80 && !value.startsWith("error="))) return;
        if (pending.size() >= 60) pending.removeFirst();
        pending.addLast(System.currentTimeMillis() + "\t" + value);
        if (!scheduled) {
            scheduled = true;
            worker.postDelayed(this::flush, 200);
        }
    }

    private void flush() {
        String batch;
        synchronized (this) {
            batch = String.join("\n", pending);
            pending.clear();
            scheduled = false;
        }
        try {
            app.getContentResolver().call(SettingsProvider.URI, "trace", batch, null);
        } catch (RuntimeException e) {
            if (!warned) Log.w("VpnIconGreen", "Diagnostics unavailable: " + e.getClass().getSimpleName());
            warned = true;
        }
    }
}
