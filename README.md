# 拾卷 Linux 桌面版（Shijuan Linux）

纯原生、无广告的开源小说与漫画阅读器 **Linux 桌面端**（Compose Multiplatform Desktop），由原 Android 版仓库 [stormsnow2233/slim](https://github.com/stormsnow2233/slim) 独立拆分维护。

---

## 一键安装与卸载（单条命令）

安装与卸载均已集成进同一条命令，下载与安装自动连贯完成（无需先手动下载再赋权运行），内置 **实时下载/安装进度条**，默认安装目录为 **`~/slim-shijuan/`**。

> 界面说明：在桌面环境（Wayland / X11）下默认打开 **GTK3 图形进度条界面**；若处于无桌面环境的纯终端或附加 `--cli` 参数，则自动切换为 **终端进度条模式（TUI/CLI）**。

### 一键安装

国内网络环境推荐（通过 `gh-proxy.org` 加速拉取引导脚本并自动择优下载安装包）：

```bash
curl -fsSL https://gh-proxy.org/https://raw.githubusercontent.com/StarWhiteIsBusy/slim-linux/main/scripts/shijuan.sh | bash
```

GitHub 官方直连地址：

```bash
curl -fsSL https://raw.githubusercontent.com/StarWhiteIsBusy/slim-linux/main/scripts/shijuan.sh | bash
```

- 安装完成后会自动写入：
  - 主程序目录：`~/slim-shijuan/`
  - 命令启动脚本：`~/.local/bin/shijuan`（内置 Fcitx5 / IBus 中文输入法环境变量适配）
  - 桌面快捷方式与图标：`~/.local/share/applications/shijuan.desktop`

### 一键卸载

**无需重新下载大包**，任选以下任意一种方式即可直接弹出带进度条的卸载流程（默认保留 `~/.config/shijuan` 中的个人书架与阅读设置）：

```bash
# 方式一：直接执行同一条一键命令（检测到已安装会立即切换为卸载）
curl -fsSL https://gh-proxy.org/https://raw.githubusercontent.com/StarWhiteIsBusy/slim-linux/main/scripts/shijuan.sh | bash -s -- --uninstall

# 方式二：直接运行本地内置卸载入口
~/slim-shijuan/uninstall

# 方式三：终端静默彻底卸载（同时清空 ~/.config/shijuan 用户书架与配置）
~/slim-shijuan/uninstall --cli --yes --purge
```

### 离线安装包（可选）

如果希望保存单文件离线安装包重复使用（首次打开为**安装**，安装后再次打开同一文件自动切换为**卸载**）：

```bash
curl -fL --progress-bar -o shijuan-linux-installer.run \
  https://gh-proxy.org/https://github.com/StarWhiteIsBusy/slim-linux/releases/download/desktop-linux/shijuan-linux-installer.run
chmod +x shijuan-linux-installer.run
./shijuan-linux-installer.run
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
├── scripts/
│   ├── shijuan.sh                 # 一键下载/安装/卸载引导脚本（自动择优测速与故障转移）
│   ├── installer_template.py      # GTK3 图形 & 终端双模式安装/卸载进度条程序
│   └── build-linux-installer.sh   # 单文件自解压安装包构建脚本
└── .github/workflows/             # GitHub Actions 自动构建与发布工作流
```
