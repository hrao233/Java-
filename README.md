# 本地文件管理器

本地文件管理器是一款 Windows 桌面应用，支持多标签和双栏浏览，可在同一个窗口中查找、预览和整理文件。用系统剪贴板或拖放可与 Windows 资源管理器双向复制文件。

![本地文件管理器 1.0.0 传统布局](docs/images/traditional.png)

## 浏览与操作

- **传统布局**保留熟悉的目录列表和详细信息视图，支持排序、筛选和图标视图。
- **米勒列式**将目录层级并排显示，便于在不同分支之间切换。**混合布局**将层级导航置于上方，下方保留完整文件列表。
- **双栏**可为左右栏独立选择布局和目录。工具栏作用于当前活跃栏。窄窗口中的部分命令可在「···」中找到。
- 支持目录搜索、快速访问、收藏、文本和图片预览，以及浅色、深色和跟随系统主题。
- 工具栏和空白右键菜单均可新建文件夹或文本文档。「Windows 菜单」打开系统原生菜单，可使用 Windows 提供的系统模板和适用的上下文命令。

[用户使用手册](docs/用户使用手册.md) · [开发与设计文档](docs/README.md) · [更新记录](CHANGELOG.md)

## 下载与运行

1. 在 1.0.0 发行页下载 Windows x64 安装 EXE 或便携 ZIP，并用同页的 `SHA256SUMS.txt` 核对下载文件。PowerShell 的 `Get-FileHash -Algorithm SHA256` 可计算校验值。 [下载 1.0.0](https://github.com/hrao233/JavaFX-FileManager/releases/tag/v1.0.0)
2. **安装版**为当前用户安装。从开始菜单启动，也可用 Windows「已安装的应用」或安装目录里的 `Uninstall.exe` 卸载。
3. **便携版**解压整个 ZIP 后运行 `JavaFXFileManager.exe`。移动程序时请移动整个解压目录。安装版和便携版均使用当前 Windows 用户的设置。

安装程序和应用启动器未经数字签名。Windows 可能显示未知发布者或 SmartScreen 提示，请从上述项目发行页下载并核对 SHA-256，按设备安全策略处理。

安装或解压到可写的 ASCII 路径，完整程序目录最多 180 个字符，允许空格。默认路径含中文等非 ASCII 字符时，可选择可写目录，例如 `D:\Apps\JavaFXFileManager`。日常浏览和复制支持 Unicode 文件名。

## 系统要求与已知限制

- 推荐 **Windows 11 x64** 和本地 NTFS。独立验收使用 Windows 11 x64 Build 26300。Windows 10、ARM64、32 位 Windows、网络共享和其他文件系统超出本次验证范围。
- 需要微软 **Visual C++ v14 Redistributable (x64) 14.44.35208.0 或更新版本**及 Windows 系统 UCRT。安装版会拦截缺失或过旧的运行库，便携版请先安装运行库再启动。两个发行包均自带 Java 和 JavaFX。 [微软官方运行库下载](https://aka.ms/vc14/vc_redist.x64.exe)
- 建议使用 **1920×1080 或更高的物理分辨率、100%–150% 缩放**。真实 Windows 在 1920×1080、200% 下也已验证主要布局与操作。在约 **512×384 逻辑像素**的环境中，双栏叠加搜索与列式浏览可能裁掉底部状态栏及「完整状态」入口。可放大可用桌面、降低缩放或切回单栏。

## 文件安全与撤消

- 移动仅适用于可核验的同一 NTFS 卷。跨卷或跨应用传输请使用复制。遇到同名冲突可跳过、保留两份或取消剩余操作。同名覆盖和目录合并超出当前范围。
- 撤消适用于符合核验条件的移动和重命名。复制和新建暂不提供自动撤消，以保护副本和后续修改。回收限可核验的本地固定 NTFS 项目，完整路径上限为 259 个 UTF-16 单元，恢复请使用 Windows 回收站。
- Windows 原生菜单可能调用系统或第三方扩展，其操作超出应用撤消范围。任务报告标记结果未知时，应核对源和目标再重试。操作期间请避免并发替换同一文件或为其增删硬链接。

[详细安全边界](docs/文件安全设计.md) · [1.0.0 发行说明](https://github.com/hrao233/JavaFX-FileManager/releases/tag/v1.0.0)

## 从源码构建

在 Windows 上安装 JDK 21 和 Maven，在仓库根目录运行以下命令。

```powershell
mvn clean package
mvn javafx:run
```

Windows 独立打包所需的 JDK、Maven、WiX 版本和脚本参数见构建指南。 [构建与发行指南](docs/构建与发行指南.md) · [开发者快速入门](docs/开发者快速入门.md)

## 许可证

项目采用 MIT 许可证。OpenJDK、OpenJFX、JNA、ICU4J 和 WiX 各有随包许可声明。发行附件提供与随包组件对应的 OpenJDK、OpenJFX 和 WiX 源码。 [MIT 许可证](LICENSE) · [第三方声明](packaging/THIRD-PARTY-NOTICES.txt)

欢迎通过 Issues 报告问题，或按[贡献指南](CONTRIBUTING.md)提交改进。本项目使用过 AI 工具辅助开发；所有贡献都需接受源码审查、许可核查和适当验证。
