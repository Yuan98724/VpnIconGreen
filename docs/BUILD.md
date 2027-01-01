# Build and verify VpnIconGreen

Use JDK 17, Bash, curl, zip, shasum and the Android SDK. Set `JAVA_HOME` and `ANDROID_HOME`. The tested SDK has `platforms/android-37.0/android.jar` and Build Tools 36.0.0. Set `ANDROID_PLATFORM` or `BUILD_TOOLS` for equivalent local paths. Android 8.0 (API 26) is the minimum.

The Gradle wrapper runs the original style of command-line build with aapt2, javac, d8, zipalign and apksigner. The first Android build downloads Xposed API 82 from api.xposed.info and checks its SHA-256. It is used only as a compile-time dependency.

```sh
./gradlew testDebugUnitTest assembleDebug
# Alternatively, bash tools/build.sh test and bash tools/build.sh debug
```

Install only `build/debug/VpnIconGreen-2.1-os4-debug.apk` for debugging. Debug keys stay in the local .gradle directory. To sign a release, set the following variables to point at your own keystore and password file. Use a single-line file outside the source tree and the same password for the key and keystore.

```sh
export VPNICON_KEYSTORE=/private/path/release.p12
export VPNICON_PASSWORD_FILE=/private/path/release.pass
export VPNICON_ALIAS=vpnicon
./gradlew assembleRelease
```

The signed output is `build/release/VpnIconGreen-2.1-os4-release.apk`. The published OS4 test APK is named `VpnIconGreen-2.1-os4.5.apk`. A locally signed build cannot update a package signed with a different key.

## Emulator tests

Use an isolated emulator without the release build installed. The device test temporarily writes appearance settings and restores them on success. It has the same application ID as the module and uses the local debug key.

```sh
./gradlew assembleDeviceTest
adb install -r build/device/VpnIconGreen-2.1-os4-device.apk
adb shell cmd uimode night no
adb shell am start -S -W -n io.github.yuan98724.vpnicongreen/.DeviceTestActivity
# Wait for the final PASS (30 status bar frames), then repeat with night yes.
adb logcat -s VpnIconGreenTest:I AndroidRuntime:E
```

The fixture uses PixelCopy on a real window, checks the rendered image and text colors after signal updates, tests a separate custom-drawn label, reattaches views, verifies that the notification area and VPN key are untouched, and checks provider notifications. It also checks thirty frames of the status bar renderer, including four rising bars and aligned dots, row inversion, a live signal drop, no-service fallback, the extra 5G-A mark, a Wi-Fi generation digit, traffic line order, slot movement, keyguard and control-center test hosts, ring digits, charge state, two independent traffic colors, x/y offsets, icon order, a crowded layout, hotspot placement, header zoom and translation, overlapping trays, battery typography and restoring the native view. It checks Chinese labels under en-US, including vendor-specific and unknown slot names. The device test classes are excluded from the release build.

## On-device checklist

- Disable the v1 module. Disable competing status bar tweaks, install the OS4 test build, open settings, select only System UI in LSPosed, reboot and check for the SystemUI ready message.
- Connect a VPN over Wi-Fi, switch to cellular and disconnect. Confirm the VPN key stays visible when provided by Android and that colors revert after disconnect.
- Check both SIM slots, independent network type toggling, a custom color, app restarts, theme changes and screen off/on.
- Record the device, ROM and affected controls when reporting an issue. Redact personal data.
