# VPN 信号着色 · VpnIconGreen 2.1-os4.2

为 Redmi K90 Pro Max 和 HyperOS 4 准备的本地实测版。接续 2.0，版本码 202。沿用原签名的发布包可以覆盖 2.0。请先停用 SimStack 和其他模块中修改同一位置的功能，打开应用，再到 LSPosed 中仅勾选系统界面并重启。

[安装、日志反馈和真机测试](docs/OS4.md) · [构建与复测](docs/BUILD.md) · [旧版 2.0](https://github.com/Yuan98724/VpnIconGreen/releases/tag/v2.0)

<p>
  <img src="docs/light.png" width="31%" alt="双排信号、双排网速和时间设置">
  <img src="docs/dark.png" width="31%" alt="VPN 颜色设置">
  <img src="docs/icons.png" width="31%" alt="图标左右位置">
</p>

预览来自 Android 15 模拟器，实际状态栏由系统提供图形和标识。双卡上下排、可互换的收发速率、独立主题颜色、时间格式和左右移动共享一套布局逻辑。系统已经隐藏的标识不会补画。过度拥挤时保留原位置，隐私指示点和系统触控区域维持原状。

## 日志

在布局页底部点“导出日志”，选择最近 10 分钟、最近 1 小时或全部保留记录。Android 10 及以上写入系统 Download 目录，旧版 Android 使用系统保存文件窗口。文件可能包含 VPN 开关时间。没有联网、读取全部日志或全盘存储权限。导出到本地后由用户自行决定是否分享。

## 测试状态

已通过 288 项规则检查和 Android 15 模拟器上的测试窗口检查，包含两个主题的渲染、换位、标签着色、日志和覆盖安装。尚未连接加载 LSPosed 的 K90 Pro Max 验证。原 2.0 预发布版的公开仓库不受本地分支影响。

## English

A local OS4 test build. Disable conflicting tweaks and enable only System UI in LSPosed. A real LSPosed device is still needed to confirm vendor behavior. The editor uses sample icons. Diagnostic reports include device and OS metadata, settings, icon resource names and module events such as VPN transitions. Export is local and manual. See [build instructions](docs/BUILD.md).

[GPL-3.0](LICENSE) · QQ 交流群 1061703784 · QQ 758757830
