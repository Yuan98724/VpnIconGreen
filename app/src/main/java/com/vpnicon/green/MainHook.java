package com.vpnicon.green;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;

import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "VpnIconGreen";
    private static final int VPN_GREEN = Color.parseColor("#4CAF50");

    private static final Set<ImageView> sWifiIcons = new HashSet<>();
    private static final Set<ImageView> sMobileIcons = new HashSet<>();
    private static final Set<View> sSeenViews = new HashSet<>();
    private static Context sContext;
    private static ConnectivityManager sCm;
    private static WifiManager sWifiManager;
    private static Handler sHandler;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName)) return;
        if (sHandler == null) sHandler = new Handler(Looper.getMainLooper());

        log("=== 模块加载 v17 ===");

        try {
            XposedHelpers.findAndHookMethod("android.app.Application", lpparam.classLoader,
                "onCreate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Context ctx = (Context) param.thisObject;
                        if (ctx.getPackageName().equals("com.android.systemui") && sContext == null) {
                            sContext = ctx;
                            sCm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
                            sWifiManager = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
                            log("获取Context cm=" + (sCm != null) + " wm=" + (sWifiManager != null));
                            startPeriodicCheck();
                        }
                    }
                });
        } catch (Throwable e) {
            log("Hook Application失败: " + e.getMessage());
        }

        try {
            XposedHelpers.findAndHookMethod("android.view.View", lpparam.classLoader,
                "onAttachedToWindow", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        View v = (View) param.thisObject;
                        if (v instanceof ImageView) {
                            checkAndCollect((ImageView) v);
                        }
                    }
                });
        } catch (Throwable e) {
            log("Hook onAttachedToWindow失败: " + e.getMessage());
        }

        try {
            XposedHelpers.findAndHookMethod("android.widget.ImageView", lpparam.classLoader,
                "setImageDrawable", android.graphics.drawable.Drawable.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        ImageView iv = (ImageView) param.thisObject;
                        if (sWifiIcons.contains(iv) || sMobileIcons.contains(iv)) {
                            refreshAllColors();
                        }
                    }
                });
        } catch (Throwable e) {}

        log("=== 初始化完成 ===");
    }

    private void startPeriodicCheck() {
        final Runnable check = new Runnable() {
            @Override
            public void run() {
                refreshAllColors();
                sHandler.postDelayed(this, 3000);
            }
        };
        sHandler.postDelayed(check, 2000);
    }

    private void checkAndCollect(ImageView iv) {
        if (iv == null || sSeenViews.contains(iv)) return;
        sSeenViews.add(iv);

        String parentIds = getParentIdNames(iv);
        if (parentIds == null || parentIds.isEmpty()) return;

        String lower = parentIds.toLowerCase();

        boolean inSystemIconArea = lower.contains("system_icon_area") || lower.contains("system_icons");
        boolean inNotificationArea = lower.contains("status_icons_container")
            || lower.contains("notification_icon_area");
        boolean isVpn = lower.contains("vpn");

        if (!inSystemIconArea || inNotificationArea || isVpn) return;

        if (lower.contains("wifi") || lower.contains("wlan")) {
            if (!sWifiIcons.contains(iv)) {
                sWifiIcons.add(iv);
                log("收集WiFi: " + parentIds);
            }
        } else if (lower.contains("mobile") || lower.contains("signal_cluster")
            || lower.contains("signal_icon") || lower.contains("cellular")) {
            if (!sMobileIcons.contains(iv)) {
                sMobileIcons.add(iv);
                log("收集移动: " + parentIds);
            }
        }
    }

    private static void refreshAllColors() {
        boolean vpnActive = isVpnActive();
        boolean wifiConnected = isWifiConnected();
        boolean mobileGreen = vpnActive && !wifiConnected;

        log("状态: VPN=" + (vpnActive ? "开" : "关")
            + " WiFi=" + (wifiConnected ? "连" : "断")
            + " WiFi图=" + sWifiIcons.size()
            + " 移动图=" + sMobileIcons.size()
            + " 移动应绿=" + mobileGreen);

        for (ImageView iv : sWifiIcons) {
            if (vpnActive) iv.setColorFilter(VPN_GREEN, PorterDuff.Mode.SRC_IN);
            else iv.clearColorFilter();
        }

        for (ImageView iv : sMobileIcons) {
            if (mobileGreen) iv.setColorFilter(VPN_GREEN, PorterDuff.Mode.SRC_IN);
            else iv.clearColorFilter();
        }
    }

    private static boolean isVpnActive() {
        try {
            if (sCm == null) return false;
            Network[] nets = sCm.getAllNetworks();
            for (Network n : nets) {
                NetworkCapabilities c = sCm.getNetworkCapabilities(n);
                if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    return true;
                }
            }
        } catch (Throwable e) {}
        return false;
    }

    private static boolean isWifiConnected() {
        try {
            // 方式1：WifiManager 检测（最可靠）
            if (sWifiManager != null && sWifiManager.isWifiEnabled()) {
                WifiInfo info = sWifiManager.getConnectionInfo();
                if (info != null && info.getNetworkId() != -1) {
                    return true;
                }
            }
            // 方式2：ConnectivityManager 检测（需有INTERNET能力，排除已断开但残留的WiFi网络）
            if (sCm != null) {
                Network[] nets = sCm.getAllNetworks();
                for (Network n : nets) {
                    NetworkCapabilities c = sCm.getNetworkCapabilities(n);
                    if (c != null
                        && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        return true;
                    }
                }
            }
        } catch (Throwable e) {
            log("isWifiConnected异常: " + e.getMessage());
        }
        return false;
    }

    private String getParentIdNames(View v) {
        try {
            StringBuilder sb = new StringBuilder();
            View parent = v;
            for (int i = 0; i < 8 && parent != null; i++) {
                int id = parent.getId();
                if (id != View.NO_ID) {
                    try {
                        String name = parent.getResources().getResourceEntryName(id);
                        sb.append(name).append(" ");
                    } catch (Throwable ignored) {}
                }
                if (parent.getParent() instanceof View) {
                    parent = (View) parent.getParent();
                } else break;
            }
            return sb.toString();
        } catch (Throwable e) {
            return "";
        }
    }

    private static void log(String msg) {
        XposedBridge.log("[" + TAG + "] " + msg);
    }
}
