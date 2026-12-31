# VPN 信号着色 · VpnIconGreen

VPN 连接时，状态栏里正在使用的 Wi-Fi 或移动信号会变成选定的颜色。断开时恢复系统样式，原来的 VPN 钥匙图标始终保留。

[下载 2.0 预发布版](https://github.com/Yuan98724/VpnIconGreen/releases/tag/v2.0) · [1.0 旧版](https://github.com/Yuan98724/VpnIconGreen/releases/tag/v1.0) · [反馈兼容性](https://github.com/Yuan98724/VpnIconGreen/issues) · [English](#english)

<p>
  <img src="docs/light.png" width="32%" alt="浅色主题的绿色信号预览">
  <img src="docs/dark.png" width="32%" alt="深色主题的蓝色信号预览，网络制式保留原色">
</p>

截图来自 Android 15 模拟器的设置页。顶部开关模拟连接状态，方便选色，不会开启或关闭 VPN。

## 安装与迁移

需要 Android 8.0 或更高版本，以及能在系统界面加载传统 Xposed 模块的 LSPosed 环境。普通手机可以查看设置和预览。

1. 已使用 1.0 的用户先在 LSPosed 停用旧模块。2.0 使用新签名和包名 `io.github.yuan98724.vpnicongreen`，可以与旧版并存，请避免同时启用。
2. 安装 [VpnIconGreen-2.0.apk](https://github.com/Yuan98724/VpnIconGreen/releases/download/v2.0/VpnIconGreen-2.0.apk)，打开「VPN 信号着色」。
3. 在 LSPosed 启用新模块，作用域只选 **系统界面**（`com.android.systemui`），重启手机。
4. 连接 VPN，切换 Wi-Fi 和移动数据，断开后检查颜色是否恢复。要回退时停用 2.0，重新启用 1.0 并重启。

## 颜色和范围

| 状态 | 着色对象 |
| --- | --- |
| VPN 已断开 | 全部恢复系统样式 |
| VPN 通过 Wi-Fi 连接 | Wi-Fi 信号 |
| VPN 通过移动数据连接 | 可见的移动信号及独立的 4G / 5G 标识，两张 SIM 卡同步着色 |
| 没有识别到 Wi-Fi 或移动数据 | 保留系统样式 |

浅色和深色分别支持六种预设颜色。点色值可以输入 `#RRGGBB`，选择后自动保存。默认均为 `#4CAF50`。三类图标各有开关。主题依据系统深浅模式，双卡着色不区分默认数据卡。

## 预发布验证范围

2.0 已通过 184 项规则检查和 Android 15 模拟器测试。测试窗口使用实际 Android 控件检查双卡、4G/5G 文字、独立绘制控件、系统刷新和移除后的像素颜色。还没有在加载 LSPosed 的真机上验证。HyperOS、ColorOS、原生 Android 等系统的实际资源 ID 和布局可能不同。合并绘制的文字和信号无法保证分开着色。1.0 的机型记录仅适用于旧版。

模块根据 SystemUI 可见的 VPN 网络判断连接。分应用 VPN、工作资料、常驻 VPN 服务和多条网络并存时，颜色无法证明某个应用流量经过 VPN。请以系统和 VPN 应用的连接信息为准。

遇到问题可提交 [Issue](https://github.com/Yuan98724/VpnIconGreen/issues)。请注明手机型号、ROM、Android 和 LSPosed 版本、单卡或双卡、三类控件中哪些表现异常。截图请先遮挡通知和个人信息。

## 实现与构建

- 只在 SystemUI 主进程运行。网络变化合并后在工作线程查询。亮屏且 VPN 存在时每 90 秒复核，回调注册失败时亮屏每 30 秒复核，熄屏时暂停。
- 用弱引用跟踪匹配到的独立控件，分离时移除临时图层并清理记录。保留系统原始图像与文字颜色，跳过已有自定义图层。
- 设置仅在本地保存。只读配置提供器提供两个颜色值和开关位，要求系统状态栏权限并检查调用方。安装包不请求联网权限，无分析服务。
- [构建与复测说明](docs/BUILD.md) 介绍签名、测试和手动验证。源代码基于 GPL-3.0，见 [LICENSE](LICENSE)。

## English

VpnIconGreen is a System UI module that tints Wi-Fi or cellular signal icons while a VPN network is present. It preserves the VPN key and restores the system appearance on disconnect. The app supports separate light and dark colors, custom hex input and independent switches for Wi-Fi, mobile signal and network type labels. Both SIM indicators change together on cellular.

**Migration** — Disable v1 first. Install the [2.0 preview APK](https://github.com/Yuan98724/VpnIconGreen/releases/download/v2.0/VpnIconGreen-2.0.apk), open VPN Signal Tint and enable it only for System UI (`com.android.systemui`) in LSPosed. Reboot. Android 8+ and legacy Xposed module support are required. Version 2 uses a separate package and release key.

The screenshots show a simulation. Tests cover Android 15 emulator settings and actual rendered views in a test window. Live LSPosed integration and vendor ROMs remain unverified. Combined icons may prevent independent label tinting. This visual cue cannot verify per-app VPN routing. [Build and test](docs/BUILD.md) · [Report a problem](https://github.com/Yuan98724/VpnIconGreen/issues).

## 联系方式 / Contact

QQ 交流群 1061703784 · QQ 758757830
