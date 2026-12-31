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

    Monitor(Context context, IconTracker icons) {
        this.context = context;
        this.icons = icons;
    }

    void start() {
        HandlerThread thread = new HandlerThread("VpnIconGreen", android.os.Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(this::init);
    }

    private void init() {
        try {
            connectivity = context.getSystemService(ConnectivityManager.class);
            interactive = context.getSystemService(PowerManager.class).isInteractive();
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_UNLOCKED);
            filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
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
            rules = SettingsProvider.read(context);
            loaded = true;
        } catch (RuntimeException e) {
            // Keep last known preferences during direct boot or an app upgrade.
            warn(e);
        }
        publish();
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
                worker.removeCallbacks(scan);
            } else if (Intent.ACTION_CONFIGURATION_CHANGED.equals(action)) {
                publish();
            } else {
                if (Intent.ACTION_SCREEN_ON.equals(action)) interactive = true;
                if (!loaded || !observing || Intent.ACTION_USER_UNLOCKED.equals(action)) reload();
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
                warn(e);
            }
            int next = Rules.route(networks);
            if (next != route) {
                route = next;
                publish();
            }
            if (vpn || !listening) worker.postDelayed(this, listening ? 90000 : 30000);
        }
    };

    private void publish() {
        Rules snapshot = rules;
        int via = route;
        main.post(() -> {
            try { icons.update(snapshot, via); }
            catch (RuntimeException ignored) { /* Keep host UI alive. */ }
        });
    }

    private void warn(RuntimeException error) {
        if (!warned) Log.w("VpnIconGreen", "Limited integration: " + error.getClass().getSimpleName());
        warned = true;
    }
}
