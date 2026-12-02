# 4.1.2 设计系统与基础组件

> 历史阶段记录：本文中的功能、截图、测试和待办对应文内基线，不代表正式 1.0.0 的全部现状或支持承诺。请结合[文档总索引](../../README.md)及正式使用说明阅读。

本阶段将经认可的 4.1.1 原型配色、密度和线性功能图标应用到现有 JavaFX 界面。主窗口的主题可以通过**查看 → 外观预览**切换，任务窗、冲突窗、对话框和弹层使用同一配色。独立组件展示入口位于本目录的采集工具中。

- [设计参考说明](reference/README.md) · [HTML 交互原型](reference/file-manager-ui-prototype.html)
- 原型效果图 [传统](reference/ui-classic.png) · [米勒列](reference/ui-columns.png) · [混合](reference/ui-hybrid.png) · [双栏](reference/ui-dual.png) · [深色](reference/ui-dark.png)
- [设计变量、组件和主题挂载](01_设计变量与组件.md)
- [22 张原始 JavaFX 截图及本地复验](02_视觉验证.md)
- [基线、完整测试结果和后续工作](03_回归与验收.md)

## 浅色主窗口

![浅色主窗口，JavaFX 100% 输出](screenshots/100/light-main.png)

## 深色双栏

![深色双栏，JavaFX 150% 输出](screenshots/150/dark-dual.png)

## 深色组件展示

![深色组件展示，JavaFX 150% 输出](screenshots/150/dark-components.png)

## 深色同名冲突窗

![深色同名冲突窗，JavaFX 150% 输出](screenshots/150/dark-file-conflict.png)
