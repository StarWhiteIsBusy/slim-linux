# 拾卷 Linux 桌面版（Shijuan Linux）

纯原生、无广告的开源小说与漫画阅读器 **Linux 桌面端**（Compose Multiplatform Desktop），由原 Android 版仓库 [stormsnow2233/slim](https://github.com/stormsnow2233/slim) 独立拆分维护。

---

## 一键下载与安装 / 卸载

### 1. 下载安装程序（`curl -fsSL`）

安装程序默认打开 **GTK3 图形进度条界面**；若在无图形界面的终端环境或附加 `--cli` 参数运行，则自动切换为 **终端进度条模式（TUI/CLI）**：

```bash
curl -fsSL -o shijuan-linux-installer.run \
  https://github.com/StarWhiteIsBusy/slim-linux/releases/download/desktop-linux/shijuan-linux-installer.run
chmod +x shijuan-linux-installer.run
```

### 2. 安装指令

默认安装目录为 **`~/slim-shijuan/`**，并自动配置 `~/.local/bin/shijuan` 启动脚本（内置 Fcitx5 / IBus 中文输入法环境变量适配）、应用图标与桌面快捷方式：

```bash
# 图形界面安装（默认，带实时进度条）
./shijuan-linux-installer.run

# 终端进度条静默安装（无图形环境推荐）
./shijuan-linux-installer.run --cli --yes
```

### 3. 卸载指令

安装完成后，**再次打开同一个 `shijuan-linux-installer.run`** 会自动检测到 `~/slim-shijuan/` 并切换为 **卸载界面**（带进度条，默认保留 `~/.config/shijuan` 中的个人书架与阅读设置）：

```bash
# 再次运行同一程序即进入图形卸载模式
./shijuan-linux-installer.run

# 命令行卸载（保留 ~/.config/shijuan 用户书架与配置）
./shijuan-linux-installer.run --uninstall --cli --yes

# 命令行彻底卸载（同时清空 ~/.config/shijuan 用户数据）
./shijuan-linux-installer.run --uninstall --purge --cli --yes
```

---

## 桌面端主要特性

- **自适应多端布局**：随窗口宽度实时切换宽屏双栏、平板与紧凑手机比例布局（支持 `niri` 等平铺窗口管理器），布局切换带平滑过渡动画。
- **独立缩放与主题**：支持界面缩放与字体缩放独立调节，支持自定义调色盘及「跟随系统 M3」开关。
- **多书源搜索与漫画阅读**：内置书旗小说（自动解码章节）、笔趣阁、番茄小说及阅读 3.0 CSS 规则转换，支持漫画防盗链与 JM 本地解码阅读。
- **输入法完整适配**：启动脚本与桌面端入口自动补齐 `XMODIFIERS`（Fcitx5 / IBus），支持在搜索框内直接输入中文。

---

## 自己动手编译

需要 **JDK 21**（打包单文件安装器还需 `tar`、`zstd`、`python3`，运行图形安装界面需 PyGObject GTK3）：

```bash
# 仅构建 Linux 桌面端运行目录
./gradlew :desktop:createDistributable

# 编译并生成带进度条的自解压安装/卸载程序
./scripts/build-linux-installer.sh --build
```

- 免安装运行路径：`desktop/build/compose/binaries/main/app/shijuan/bin/shijuan`
- 安装程序产物：`output/shijuan-linux-installer.run`

---

## 仓库目录结构

```text
├── desktop/
│   └── src/
│       ├── main/kotlin/
│       │   ├── android/           # 桌面端轻量 Android API 兼容层
│       │   └── com/storm/shijuan/ # 桌面端入口、界面/字体缩放、自适应布局与设置页
│       ├── shared/kotlin/         # 从 Android 端抽离并独立维护的共享书源/数据/UI 逻辑
│       └── shared/resources/      # 内置索引等静态资源
├── scripts/                       # Linux 自解压安装/卸载程序构建脚本与 GTK3/CLI 模板
└── .github/workflows/             # GitHub Actions 自动构建与发布工作流
```
