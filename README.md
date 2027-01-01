# 状态栏助手 · VpnIconGreen 2.1-os4.5

为 Redmi K90 Pro Max 和 HyperOS 4 准备的公开预发布版。版本码 205，沿用项目原签名，可覆盖 2.0、2.1-os4.2、2.1-os4.3 和 2.1-os4.4。界面固定为简体中文。请先停用 SimStack 和其他模块中修改同一位置的功能，打开应用，再到 LSPosed 中仅勾选系统界面并重启。

[下载 2.1-os4.5](https://github.com/Yuan98724/VpnIconGreen/releases/tag/v2.1-os4.5) · [LSPosed 模块页](https://modules.lsposed.org/module/io.github.yuan98724.vpnicongreen/) · [安装、日志反馈和真机测试](docs/OS4.md) · [构建与复测](docs/BUILD.md) · [旧版 2.0](https://github.com/Yuan98724/VpnIconGreen/releases/tag/v2.0)

<p>
  <img src="docs/light.png" width="31%" alt="双排信号、双排网速和时间设置">
  <img src="docs/dark.png" width="31%" alt="VPN 颜色设置">
  <img src="docs/icons.png" width="31%" alt="图标左右位置">
</p>

预览来自 Android 15 模拟器，实际状态栏读取系统提供的信号级别和标识。双卡上下排、可互换的收发速率、独立主题颜色、时间格式和左右移动共享一套布局逻辑。系统已经隐藏的标识不会补画。过度拥挤时保留原位置，隐私指示点和系统触控区域维持原状。

## 双卡信号

上排四根圆角柱，下排四个对齐的方点。两行亮格数分别跟随两张卡，换序时只交换数据来源。图形比例参考 [米客加粗上排](https://github.com/MonwF/customiuizer/blob/421c16a0a6f2df759fb8078cfcb1dee456cbbe46/app/src/main/res/drawable/statusbar_signal_1_5_thick.xml) 和 [下排](https://github.com/MonwF/customiuizer/blob/421c16a0a6f2df759fb8078cfcb1dee456cbbe46/app/src/main/res/drawable/statusbar_signal_2_5_thick.xml)（MonwF/customiuizer，GPL-3.0），通过 Canvas 绘制，未打包该项目的资源。识别不到信号级别、无服务或有特殊标识时保留原图。独立且能识别的 Wi-Fi 图标使用圆弧，复合图标由系统绘制。

## 205 更新

![模拟 VPN 下的双排网速、移动制式、Wi-Fi 代际和圆环电池](docs/status.png)

点击预览栏切换 Wi-Fi 与热点示例。右侧热点默认排在网速左边，再往右是信号和电池。手动顺序和位置设置优先。预览不改变真实热点、VPN 或移动数据状态。

- 对下拉时回到矩形电池和并排信号的情况，调整容器识别、交叠图标组取值和拥挤回退。根据锁屏或控制中心自身的时间、日期或运营商文字取前景色。没有可读参照时采用亮色。保留厂商动画和系统决定的图标可见性。
- 选色盘支持色相、饱和度、亮度、18 种预设色和十六进制输入。支持分别设置 VPN、上传、下载、圆环与数字颜色。
- 圆环线宽可从 0.80 到 3.50 dp 连续微调，每步 0.05 dp。数字支持系统、紧凑、衬线和等宽四种字体。升级会保留旧版环宽和网速样式。充电与低电量的提示色优先于自选环色。

- 双卡制式放在信号左上方，独立的 Wi-Fi 代际标识靠近图标左下方。沿用系统实际提供的标识，VPN 接通时跟随配色。
- 普通状态栏、锁屏和控制中心可识别的顶部图标区共用同一套配置，保留系统自身的显示条件。厂商复合图标优先保留原图。
- 圆环内绘制电量，电量较低时环为红色，充电时为绿色。数据来源为系统电池广播。无有效读数时保留原图。预览中的 83 是示例。
- 双排网速默认 7.5 dp。可调字号、字重、行距、方向符号与收发颜色。跟随系统颜色时可自动适应前景。
- 在「图标位置」点名称，拖动滑杆调整顺序、横纵偏移、图标大小和文字大小。图形可独立选择样式，纯图形没有文字，字号和字重只会应用到能分离的文本。系统隐私点和特殊区域不参与。系统触摸区域保持不变。

<p>
  <img src="docs/battery.png" width="32%" alt="圆环线宽和数字字体设置">
  <img src="docs/picker.png" width="32%" alt="选色盘、亮度与十六进制颜色">
</p>

## 日志

在布局页底部点“导出日志”，选择最近 10 分钟、最近 1 小时或全部保留记录。Android 10 及以上写入系统 Download 目录，旧版 Android 使用系统保存文件窗口。文件可能包含 VPN 开关时间。没有联网、读取全部日志或全盘存储权限。导出到本地后由用户自行决定是否分享。

## 测试状态

已通过 336 项规则检查和 Android 15 模拟器上的测试窗口检查，包含两个主题的渲染、换位、标签着色、日志和覆盖安装。尚未连接加载 LSPosed 的 K90 Pro Max 验证。1.0 和 2.0 仍可从历史版本下载。

## 致谢 / Credits

感谢米客和西米露的作者与贡献者！

- 双卡信号采用上排圆角柱、下排方点的设计。这一设计和双排网速的排版借鉴了[米客（Pengeek）](https://github.com/MonwF/customiuizer)。
- 双排网速的布局选项、电池位置调整和控制中心下拉时的状态栏适配参考了[西米露（HyperCeiler）](https://github.com/ReChronoRain/HyperCeiler)。

[Pengeek](https://github.com/MonwF/customiuizer) inspired the stacked dual-SIM icon and two-line network speed display. We also drew on [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler) for network speed settings, battery positioning and status bar behavior when opening Control Center.

## English

An OS4 pre-release for testing. Disable conflicting tweaks and enable only System UI in LSPosed. A real LSPosed device is still needed to confirm vendor behavior. The editor uses sample icons. Diagnostic reports include device and OS metadata, settings, icon resource names and module events such as VPN transitions. Export is local and manual. See [build instructions](docs/BUILD.md).

[GPL-3.0](LICENSE) · QQ 交流群 1061703784 · QQ 758757830
