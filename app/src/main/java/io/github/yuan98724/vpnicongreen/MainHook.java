package io.github.yuan98724.vpnicongreen;

import android.app.Application;
import android.app.Instrumentation;
import android.os.Looper;
import android.view.View;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class MainHook implements IXposedHookLoadPackage {
    private static final String SYSTEM_UI = "com.android.systemui";
    private final IconTracker icons = new IconTracker();
    private boolean started;

    private void boot(Application app) {
        if (started || !SYSTEM_UI.equals(app.getPackageName())) return;
        started = true;
        try {
            SignalGlyph.imageResource = image -> {
                try { return XposedHelpers.getIntField(image, "mResource"); }
                catch (Throwable unavailable) {
                    SignalGlyph.imageResource = null;
                    Diagnostics.event("imageResource=unsupported");
                    return 0;
                }
            };
            new Monitor(app, icons).start();
            XposedBridge.log("VpnIconGreen 2.1: SystemUI ready");
        } catch (Throwable failure) {
            XposedBridge.log("VpnIconGreen: startup failed " + failure.getClass().getSimpleName());
        }
    }

    private void observeShade(ClassLoader loader) {
        try {
            Class<?> callback = XposedHelpers.findClassIfExists(
                    "com.android.systemui.controlcenter.shade.ControlCenterHeaderExpandController$controlCenterCallback$1",
                    loader);
            if (callback == null) return;
            XposedHelpers.findAndHookMethod(callback,"onExpansionChanged",float.class,new XC_MethodHook() {
                private boolean seen;
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (Looper.myLooper() != Looper.getMainLooper()) return;
                    try {
                        if (!seen) { Diagnostics.event("shade=expansion"); seen = true; }
                        icons.expansion((Float)param.args[0]);
                    } catch (Throwable ignored) { Diagnostics.error("shade",ignored); }
                }
            });
        } catch (Throwable ignored) {
            // Optional vendor callback. Independent per-view tracking remains enabled.
        }
    }

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam pkg) {
        if (!SYSTEM_UI.equals(pkg.packageName) || !SYSTEM_UI.equals(pkg.processName)) return;
        observeShade(pkg.classLoader);
        try {
            XposedHelpers.findAndHookMethod(Instrumentation.class, "callApplicationOnCreate",
                    Application.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    boot((Application) param.args[0]);
                }
            });
            XposedHelpers.findAndHookMethod(View.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (Looper.myLooper() != Looper.getMainLooper()) return;
                    try {
                        View view = (View) param.thisObject;
                        if (!started && view.getContext().getApplicationContext() instanceof Application)
                            boot((Application) view.getContext().getApplicationContext());
                        icons.attach(view);
                    } catch (Throwable ignored) {
                        Diagnostics.error("view", ignored);
                        // Skip unfamiliar ROM views without affecting SystemUI.
                    }
                }
            });
        } catch (Throwable failure) {
            XposedBridge.log("VpnIconGreen: hooks unavailable " + failure.getClass().getSimpleName());
        }
    }
}
