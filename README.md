# VPN 时信号变绿 / VpnIconGreen

> LSPosed 模块：VPN 连接时状态栏 WiFi / 移动信号图标变绿，断开自动恢复。
>
> LSPosed module: Turn status bar WiFi / mobile signal icons green when VPN is connected, auto-restore when disconnected.

## [2.1 预发布版](https://github.com/Yuan98724/VpnIconGreen/releases/tag/v2.1-os4.5) 致谢 / Credits

感谢米客和西米露的作者与贡献者！

- 双卡信号采用上排圆角柱、下排方点的设计。这一设计和双排网速的排版借鉴了[米客（Pengeek）](https://github.com/MonwF/customiuizer)。
- 双排网速的布局选项、电池位置调整和控制中心下拉时的状态栏适配参考了[西米露（HyperCeiler）](https://github.com/ReChronoRain/HyperCeiler)。

[Pengeek](https://github.com/MonwF/customiuizer) inspired the stacked dual-SIM icon and two-line network speed display. We also drew on [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler) for network speed settings, battery positioning and status bar behavior when opening Control Center.

## 联系方式 / Contact

- **QQ 交流群**：1061703784
- **QQ**：758757830
- **QQ Group**: 1061703784
- **QQ**: 758757830

---

## 中文

### 功能

- **VPN 开 + WiFi 连着** → 仅 WiFi 图标变绿
- **VPN 开 + WiFi 没连** → 移动信号图标变绿
- **VPN 关** → 所有图标恢复原色
- 每 3 秒自动巡检，状态切换后最迟 3 秒生效
- 仅 Hook `com.android.systemui`，不影响其他应用
- 无后台服务，不耗电

### 行为对照

| 状态 | WiFi 图标 | 移动信号图标 |
|------|-----------|-------------|
| VPN开 + WiFi连 | 🟢 绿 | ⚪ 原色 |
| VPN开 + WiFi断 | — | 🟢 绿 |
| VPN关 | ⚪ 原色 | ⚪ 原色 |

### 环境要求

- Android 8.0+ (API 26+)
- 已 Root 并安装 LSPosed 框架（LSPosed / LSPosed_mod / LSPatch 等）
- 模块作用域：**SystemUI**（`com.android.systemui`）

### 安装方法

1. 从 [Releases](https://github.com/Yuan98724/VpnIconGreen/releases) 下载 APK
2. 安装到手机
3. 打开 LSPosed → 模块 → 启用 **VPN 时信号变绿**
4. 作用域勾选 **SystemUI**
5. 重启 SystemUI（或重启手机）
6. 连接 VPN，状态栏图标应变绿

### 原理

#### 图标识别

通过 Hook `View.onAttachedToWindow` 遍历状态栏 View 树，根据父容器资源 ID 识别图标：

- **WiFi 图标**：父链 ID 含 `wifi` / `wlan`
- **移动信号图标**：父链 ID 含 `mobile` / `signal` / `cellular`
- **区域限定**：仅处理 `system_icon_area` / `system_icons`（右侧系统图标区），排除左侧通知区和 VPN 图标本身

#### 状态检测

- **VPN 状态**：`ConnectivityManager.getAllNetworks()` 遍历，检查是否有 `TRANSPORT_VPN` 传输类型的网络
- **WiFi 状态**：双保险检测
  1. `WifiManager.isWifiEnabled()` + `getConnectionInfo().getNetworkId() != -1`
  2. `ConnectivityManager` 检查 `TRANSPORT_WIFI` + `NET_CAPABILITY_INTERNET`

#### 染色方式

- `ImageView.setColorFilter(#4CAF50, SRC_IN)` 对图标染色
- 每 3 秒定期巡检刷新颜色
- Hook `ImageView.setImageDrawable` 兜底，图标更新后立即重刷

#### 为什么不用 NetworkCallback？

VPN 网络的 `onLost` 回调在部分设备/ROM 上不可靠（尤其是 VPN 应用使用常驻 VpnService 时），因此采用实时查询 + 定期巡检的方式，确保状态准确。

### 编译

#### 依赖

- JDK 17
- Android SDK（build-tools 34.0.0、platform android-34）
- Xposed API JAR（仅作编译时 classpath，**不可**打进 DEX）

#### 编译步骤

```bash
# 1. 编译资源
aapt2 compile -o build/res.zip app/src/main/res/values/strings.xml

# 2. 链接资源+Manifest
aapt2 link -o build/apk/base.apk \
    -I $ANDROID_HOME/platforms/android-34/android.jar \
    --manifest app/src/main/AndroidManifest.xml \
    -A app/src/main/assets \
    --min-sdk-version 26 \
    build/res.zip

# 3. 编译 Java
javac -source 1.8 -target 1.8 \
    -classpath "$ANDROID_HOME/platforms/android-34/android.jar:xposed-api.jar" \
    -d build/classes \
    app/src/main/java/com/vpnicon/green/MainHook.java

# 4. 转 DEX
$ANDROID_HOME/build-tools/34.0.0/d8 \
    --lib $ANDROID_HOME/platforms/android-34/android.jar \
    --output build/dex --min-api 26 \
    build/classes/com/vpnicon/green/*.class

# 5. 合并DEX + 对齐 + 签名
cd build/dex && zip -u ../apk/base.apk classes.dex && cd ../..
$ANDROID_HOME/build-tools/34.0.0/zipalign -f 4 build/apk/base.apk build/apk/aligned.apk
$ANDROID_HOME/build-tools/34.0.0/apksigner sign \
    --ks your.keystore --ks-key-alias your-alias \
    --out VpnIconGreen.apk build/apk/aligned.apk
```

> **注意**：Xposed API JAR 仅作编译时 classpath，打进 DEX 会与 LSPosed 运行时类冲突，导致模块加载失败。

### 兼容性

- 已测试：HyperOS 4.0（Android 17）/ 红米 K90 Pro Max
- 其他 ROM 状态栏布局 ID 可能不同，见下方"适配其他 ROM"
- 5G/4G 文字标签暂不支持染色（HyperOS 中该文字为特殊绘制，非标准 TextView）

### 适配其他 ROM

如果在你的设备上图标不变绿，可能是状态栏布局 ID 不同。在 LSPosed 日志中查看 `收集WiFi` / `收集移动` 日志，确认实际父链 ID，然后修改 `MainHook.java` 中 `checkAndCollect()` 方法的匹配关键词。

### 已知限制

- 仅影响 SystemUI 状态栏图标（不影响 AOD / 锁屏自定义主题）
- 不支持 Magisk 模块方式（必须 LSPosed）
- 颜色固定为 Material Green 500（`#4CAF50`）

### 许可证

GPL-3.0

---

## English

### Features

- **VPN ON + WiFi connected** → Only WiFi icon turns green
- **VPN ON + WiFi disconnected** → Mobile signal icon turns green
- **VPN OFF** → All icons restore to original color
- Auto-check every 3 seconds, color updates within 3 seconds of state change
- Only hooks `com.android.systemui`, zero impact on other apps
- No background service, no battery drain

### Behavior Matrix

| State | WiFi Icon | Mobile Signal Icon |
|-------|-----------|-------------------|
| VPN ON + WiFi connected | 🟢 Green | ⚪ Original |
| VPN ON + WiFi disconnected | — | 🟢 Green |
| VPN OFF | ⚪ Original | ⚪ Original |

### Requirements

- Android 8.0+ (API 26+)
- Rooted device with LSPosed framework (LSPosed / LSPosed_mod / LSPatch etc.)
- Module scope: **SystemUI** (`com.android.systemui`)

### Installation

1. Download the APK from [Releases](https://github.com/Yuan98724/VpnIconGreen/releases)
2. Install the APK on your device
3. Open LSPosed → Modules → Enable **VpnIconGreen**
4. Set scope to **SystemUI** (`com.android.systemui`)
5. Restart SystemUI (or reboot your device)
6. Connect to VPN — status bar icons should turn green

### How It Works

#### Icon Detection

Hooks `View.onAttachedToWindow` to traverse the status bar view tree. Icons are identified by parent container resource IDs:

- **WiFi icon**: parent ID contains `wifi` / `wlan`
- **Mobile signal icon**: parent ID contains `mobile` / `signal` / `cellular`
- **Area restriction**: only processes `system_icon_area` / `system_icons` (right-side system icon area), excludes left notification area and the VPN icon itself

#### State Detection

- **VPN state**: `ConnectivityManager.getAllNetworks()` — checks for any network with `TRANSPORT_VPN` transport type
- **WiFi state**: dual-check for reliability
  1. `WifiManager.isWifiEnabled()` + `getConnectionInfo().getNetworkId() != -1`
  2. `ConnectivityManager` with `TRANSPORT_WIFI` + `NET_CAPABILITY_INTERNET`

#### Coloring

- `ImageView.setColorFilter(#4CAF50, SRC_IN)` to tint icons
- Periodic refresh every 3 seconds
- Hooks `ImageView.setImageDrawable` as fallback — immediately re-tints when icons update

#### Why Not NetworkCallback?

VPN network `onLost` callbacks are unreliable on some devices/ROMs (especially when VPN apps use persistent VpnService). Real-time polling + periodic check ensures accurate state detection.

### Build

#### Prerequisites

- JDK 17
- Android SDK (build-tools 34.0.0, platform android-34)
- Xposed API JAR (compile-time classpath only — **do NOT** bundle into DEX)

#### Build Steps

See the Chinese section above for the full command-line build process.

> **Important**: The Xposed API JAR is for compile-time classpath only. Bundling it into the DEX will cause class conflicts with LSPosed runtime and the module will fail to load.

### Compatibility

- Tested on HyperOS 4.0 (Android 17) / Redmi K90 Pro Max
- Other ROMs may have different status bar layout IDs — see "Porting" below
- 5G/4G text label tinting is not supported (HyperOS renders it via custom drawing, not standard TextView)

### Porting to Other ROMs

If icons don't turn green on your device, the status bar layout IDs may differ. Check LSPosed logs for `收集WiFi` / `收集移动` entries to see the actual parent ID chain, then adjust the matching keywords in `MainHook.java` → `checkAndCollect()`.

### Known Limitations

- Only SystemUI status bar icons are affected (not AOD / lock screen custom themes)
- Does not support Magisk module mode (LSPosed required)
- Color is fixed at Material Green 500 (`#4CAF50`)

### License

GPL-3.0
