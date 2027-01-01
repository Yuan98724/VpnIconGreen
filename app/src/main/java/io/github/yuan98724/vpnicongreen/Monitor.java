package io.github.yuan98724.vpnicongreen;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import java.util.ArrayList;

/** One instance for the lifetime of the primary SystemUI process. */
final class Monitor {
    private final Context context;
    private final IconTracker icons;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Handler worker;
    private ConnectivityManager connectivity;
    private Rules rules = Rules.DEFAULTS;
    private boolean observing, interactive, listening, warned, loaded;
    private int route;
    private boolean connected, scanned;
    private BarOptions options = BarOptions.SAFE;
    private final BarOptions.Rate rate = new BarOptions.Rate();
    private final Runnable tick = this::sample;

    private void sample() {
        worker.removeCallbacks(tick);
        long interval = options.cadence();
        if (!interactive || interval == 0) {
            rate.sample(-1, -1, 0);
            return;
        }
        if (options.has(BarOptions.SPEED)) {
            try {
                rate.sample(android.net.TrafficStats.getTotalTxBytes(), android.net.TrafficStats.getTotalRxBytes(),
                        android.os.SystemClock.elapsedRealtime());
            } catch (RuntimeException e) { rate.sample(-1, -1, 0); }
        } else rate.sample(-1, -1, 0);
        String up = rate.up, down = rate.down;
        main.post(() -> icons.tick(up, down));
        worker.postDelayed(tick, interval - Math.floorMod(System.currentTimeMillis(), interval));
    }

    Monitor(Context context, IconTracker icons) {
        this.context = context;
        this.icons = icons;
    }

    void start() {
        HandlerThread thread = new HandlerThread("VpnIconGreen", android.os.Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        worker = new Handler(thread.getLooper());
        Diagnostics.connect(context, worker);
        icons.reporter = slots -> worker.post(() -> {
            try {
                context.getContentResolver().call(SettingsProvider.URI, "slots", slots, null);
            } catch (RuntimeException e) { warn(e); }
        });
        worker.post(this::init);
    }

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            int level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1);
            int status = intent.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
            boolean present = intent.getBooleanExtra(android.os.BatteryManager.EXTRA_PRESENT, true);
            int percent = present && scale > 0 && level >= 0 && level <= scale ? Math.round(level * 100f / scale) : -1;
            main.post(() -> icons.battery(percent, status == android.os.BatteryManager.BATTERY_STATUS_CHARGING));
        }
    };

    private void init() {
        try {
            IntentFilter power = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            if (Build.VERSION.SDK_INT >= 33)
                context.registerReceiver(battery, power, null, worker, Context.RECEIVER_NOT_EXPORTED);
            else context.registerReceiver(battery, power, null, worker);
        } catch (RuntimeException ignored) { Diagnostics.event("battery=native"); }
        try {
            connectivity = context.getSystemService(ConnectivityManager.class);
            interactive = context.getSystemService(PowerManager.class).isInteractive();
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_UNLOCKED);
            filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
            filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            filter.addAction(Intent.ACTION_TIME_CHANGED);
            filter.addAction("android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED");
            if (Build.VERSION.SDK_INT >= 33)
                context.registerReceiver(receiver, filter, null, worker, Context.RECEIVER_NOT_EXPORTED);
            else context.registerReceiver(receiver, filter, null, worker);
        } catch (RuntimeException e) {
            interactive = true;
            warn(e);
        }
        try {
            // Android normally excludes VPNs from network requests.
            NetworkRequest request = new NetworkRequest.Builder().clearCapabilities().build();
            connectivity.registerNetworkCallback(request, callback, worker);
            listening = true;
            Diagnostics.event("callback=registered");
        } catch (RuntimeException e) {
            warn(e);
        }
        settings.run();
        scan.run();
    }

    private final Runnable settings = this::readSettings;

    private void readSettings() {
        try {
            if (!observing) {
                context.getContentResolver().registerContentObserver(SettingsProvider.URI, false,
                        new ContentObserver(worker) {
                            @Override public void onChange(boolean self) { reload(); }
                        });
                observing = true;
            }
        } catch (RuntimeException e) { warn(e); }
        try {
            SettingsProvider.Snapshot config = SettingsProvider.snapshot(context);
            rules = config.colors;
            options = config.options;
            loaded = true;
            Diagnostics.event("settings=loaded flags=" + options.flags + " tintMask=" + rules.enabled
                    + " pins=" + options.sides.size());
        } catch (RuntimeException e) {
            // Keep last known preferences during direct boot or an app upgrade.
            warn(e);
        }
        publish();
        sample();
    }

    private void reload() {
        worker.removeCallbacks(settings);
        worker.postDelayed(settings, 80);
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                interactive = false;
                Diagnostics.event("screen=off");
                worker.removeCallbacks(scan);
                sample();
            } else if (Intent.ACTION_CONFIGURATION_CHANGED.equals(action)) {
                publish();
            } else {
                if (Intent.ACTION_SCREEN_ON.equals(action)) {
                    interactive = true;
                    Diagnostics.event("screen=on");
                }
                if (!loaded || !observing || Intent.ACTION_USER_UNLOCKED.equals(action)) reload();
                sample();
                publish();
                changed();
            }
        }
    };

    private final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { changed(); }
        @Override public void onLost(Network n) { changed(); }
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { changed(); }
    };

    private void changed() {
        if (!interactive) return;
        worker.removeCallbacks(scan);
        worker.postDelayed(scan, 150);
    }

    private final Runnable scan = new Runnable() {
        @Override @SuppressWarnings("deprecation") public void run() {
            if (!interactive) return;
            // Reconcile once after a burst, outside the callbacks. Also covers missed
            // onLost events and ROMs which don't deliver an initial VPN callback.
            boolean vpn = false;
            ArrayList<Integer> networks = new ArrayList<>();
            try {
                for (Network n : connectivity.getAllNetworks()) {
                    NetworkCapabilities c = connectivity.getNetworkCapabilities(n);
                    if (c == null) continue;
                    int flags = 0;
                    if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        flags |= Rules.VPN;
                        vpn = true;
                    } else if (!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue;
                    if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) flags |= Rules.WIFI;
                    if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) flags |= Rules.MOBILE;
                    if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) flags |= Rules.WIRED;
                    networks.add(flags);
                }
            } catch (RuntimeException e) {
                networks.clear();
                vpn = false;
                warn(e);
            }
            int next = Rules.route(networks);
            if (!scanned || next != route || connected != vpn) {
                scanned = true;
                connected = vpn;
                Diagnostics.event("vpn=" + vpn + " transport=" +
                        (next == Rules.WIFI ? "wifi" : next == Rules.MOBILE ? "cellular" : "none"));
                route = next;
                publish();
            }
            if (vpn || !listening) worker.postDelayed(this, listening ? 90000 : 30000);
        }
    };

    private void publish() {
        Rules snapshot = rules;
        BarOptions current = options;
        int via = connected && current.has(BarOptions.BOTH) ? Rules.VPN : route;
        main.post(() -> {
            try { icons.update(snapshot, via, current); }
            catch (RuntimeException error) { Diagnostics.error("apply", error); }
        });
    }

    private void warn(RuntimeException error) {
        Diagnostics.error("monitor", error);
        if (!warned) Log.w("VpnIconGreen", "Limited integration: " + error.getClass().getSimpleName());
        warned = true;
    }
}
