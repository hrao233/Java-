# 标签栏与界面舒适度

基础字体调整为 14 逻辑像素，详细信息行高调整为默认 36、紧凑 30。工具栏、地址栏、侧栏和状态栏的尺寸及留白相应增加。标签栏根据已渲染的标题宽度调整新建按钮位置，并保留原生溢出菜单及少量必要余量。

Windows 11、Microsoft JDK 21.0.13 下编译并通过 4 项相关 JavaFX 测试，覆盖标签栏、表格列宽、主题与密度、双栏和专业布局。截图使用隔离夹具、真实 JavaFX 窗口，系统分辨率 2560×1600、缩放 150%。自动化操作覆盖标签溢出菜单，真实鼠标操作仍待人工体验。

[浅色详情](screenshots/light.png) · [深色详情](screenshots/dark.png) · [多标签](screenshots/tabs.png) · [标签溢出](screenshots/overflow.png) · [双栏](screenshots/dual.png)
