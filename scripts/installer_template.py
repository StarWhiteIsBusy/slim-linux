#!/usr/bin/env python3
"""
拾卷 (Shijuan) Linux 自解压安装 / 卸载程序
- 默认安装目录: $HOME/slim-shijuan/
- 首次打开（未安装）: 显示安装界面并带实时进度条安装
- 安装后再次打开（已检测到 $HOME/slim-shijuan/）: 自动切换为卸载界面并带实时进度条卸载
"""

import argparse
import base64
import json
import os
import shutil
import signal
import subprocess
import sys
import threading
import time
from pathlib import Path

def _parse_int(raw: str, default: int = 0) -> int:
    return int(raw) if raw.isdigit() else default


APP_NAME = "拾卷"
APP_EN_NAME = "Shijuan"
_RAW_VERSION = "__APP_VERSION__"
APP_VERSION = "4.18.0" if _RAW_VERSION.startswith("__") else _RAW_VERSION
PAYLOAD_BYTES = _parse_int("__PAYLOAD_BYTES__", 0)
PAYLOAD_FILES = _parse_int("__PAYLOAD_FILES__", 0)
_RAW_SVG_B64 = "__SHJ_SVG_B64__"
_FALLBACK_SVG = (
    b'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="256" height="256">'
    b'<rect x="0" y="0" width="108" height="108" rx="22" fill="#F2E4CF"/>'
    b'<path d="M30,26h30c5,0 9,4 9,9v47c0,-4 -4,-7 -9,-7h-30z" fill="#8C5A2B"/>'
    b'<path d="M78,26h-9c5,0 9,4 9,9v47c0,-4 -4,-7 -9,-7h9z" fill="#B9834A"/>'
    b'<path d="M78,26v56h-9v-56z" fill="#8C5A2B"/>'
    b'<path d="M36,36h18v3h-18zM36,45h18v3h-18zM36,54h14v3h-14z" fill="#FBF7F0"/>'
    b'</svg>'
)

HOME_DIR = Path.home()
INSTALL_DIR = HOME_DIR / "slim-shijuan"
MARKER_FILE = INSTALL_DIR / ".shijuan-installed"
BIN_LAUNCHER = HOME_DIR / ".local" / "bin" / "shijuan"
DESKTOP_FILE = HOME_DIR / ".local" / "share" / "applications" / "shijuan.desktop"
ICON_DIR = HOME_DIR / ".local" / "share" / "icons" / "hicolor" / "scalable" / "apps"
ICON_FILE = ICON_DIR / "shijuan.svg"
CONFIG_DIR = HOME_DIR / ".config" / "shijuan"
NIRI_DIR = Path(os.environ.get("XDG_CONFIG_HOME") or (HOME_DIR / ".config")) / "niri"
NIRI_CUSTOM_MAIN = NIRI_DIR / "__custom__.kdl"
NIRI_WIN_F_KDL = NIRI_DIR / "shijuan-win-f__custom__.kdl"
NIRI_WIN_F_BIN = INSTALL_DIR / "bin" / "shijuan-win-f"
NIRI_MARKER_START = "// >>> shijuan-win-f-start"
NIRI_MARKER_END = "// <<< shijuan-win-f-end"

SELF_PATH = Path(os.environ.get("SHIJUAN_INSTALLER_SELF", sys.argv[0])).resolve()
PAYLOAD_OFFSET = int(os.environ.get("SHIJUAN_PAYLOAD_OFFSET", "0"))


def get_svg_bytes() -> bytes:
    if _RAW_SVG_B64.startswith("__"):
        return _FALLBACK_SVG
    return base64.b64decode(_RAW_SVG_B64)


def detect_installed() -> dict | None:
    """检查 $HOME/slim-shijuan/ 是否已安装；返回清单信息或 None。"""
    if MARKER_FILE.is_file():
        try:
            data = json.loads(MARKER_FILE.read_text(encoding="utf-8"))
            if (INSTALL_DIR / "bin" / "shijuan").exists() or any(INSTALL_DIR.iterdir()):
                return data
        except Exception:
            pass
    if (INSTALL_DIR / "bin" / "shijuan").is_file():
        return {"version": APP_VERSION, "install_dir": str(INSTALL_DIR)}
    return None


def safe_stop_running_app() -> None:
    """仅停止正在运行中的 $HOME/slim-shijuan/ 进程，避免占用文件锁或误杀安装壳进程。"""
    target_bin = str(INSTALL_DIR / "bin" / "shijuan")
    install_prefix = str(INSTALL_DIR) + "/"
    skip_pids = {os.getpid(), os.getppid()}
    stopped = False
    try:
        for entry in Path("/proc").iterdir():
            if not entry.name.isdigit():
                continue
            pid = int(entry.name)
            if pid in skip_pids:
                continue
            try:
                cmdline = (entry / "cmdline").read_bytes().split(b"\0")
                argv = [arg.decode("utf-8", errors="ignore") for arg in cmdline if arg]
                exe_target = ""
                try:
                    exe_target = os.readlink(entry / "exe")
                except OSError:
                    pass
                is_shijuan_proc = (
                    (argv and argv[0] == target_bin)
                    or exe_target.startswith(install_prefix)
                    or any(a.startswith(install_prefix + "lib/") for a in argv)
                )
                if is_shijuan_proc:
                    os.kill(pid, signal.SIGTERM)
                    stopped = True
            except (OSError, ProcessLookupError, PermissionError):
                continue
        if stopped:
            time.sleep(0.5)
    except Exception:
        pass


def _strip_niri_marker_block(text: str) -> str:
    lines = text.splitlines(keepends=True)
    out: list[str] = []
    skipping = False
    for line in lines:
        stripped = line.strip()
        if stripped == NIRI_MARKER_START:
            skipping = True
            continue
        if skipping:
            if stripped == NIRI_MARKER_END:
                skipping = False
            continue
        out.append(line)
    return "".join(out).rstrip() + ("\n" if out else "")


def configure_niri_integration() -> None:
    """若当前环境使用 Niri，则为拾卷写入独立的 Win+F 三档切换规则并热重载。"""
    if not NIRI_DIR.is_dir() or not NIRI_WIN_F_BIN.is_file():
        return
    try:
        os.chmod(NIRI_WIN_F_BIN, 0o755)
        kdl_content = (
            "// 拾卷 (Shijuan) Win+F 三档窗口切换（半屏 / 全屏 / 模拟手机或平板尺寸）\n"
            "// 仅对拾卷窗口生效，可在拾卷「设置 → 外观与主题」中随时开启或关闭。\n"
            "binds {\n"
            f'    Mod+F {{ spawn "{NIRI_WIN_F_BIN}"; }}\n'
            "}\n"
        )
        NIRI_WIN_F_KDL.write_text(kdl_content, encoding="utf-8")

        existing = NIRI_CUSTOM_MAIN.read_text(encoding="utf-8") if NIRI_CUSTOM_MAIN.is_file() else ""
        cleaned = _strip_niri_marker_block(existing)
        block = (
            f"{NIRI_MARKER_START}\n"
            'include optional=true "shijuan-win-f__custom__.kdl"\n'
            f"{NIRI_MARKER_END}\n"
        )
        new_text = (cleaned.rstrip() + "\n\n" + block) if cleaned.strip() else block
        NIRI_CUSTOM_MAIN.write_text(new_text, encoding="utf-8")

        if shutil.which("niri"):
            subprocess.run(
                ["niri", "msg", "action", "load-config-file"],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
                check=False,
            )
    except Exception:
        pass


def remove_niri_integration() -> None:
    """卸载时清理 Niri 中的拾卷 Win+F 集成配置、运行时状态文件并恢复默认行为。"""
    runtime_dir = os.environ.get("XDG_RUNTIME_DIR")
    mode_cache = (
        Path(runtime_dir) / "shijuan-niri-modes.json"
        if runtime_dir
        else Path(f"/tmp/shijuan-niri-modes-{os.getuid()}.json")
    )
    try:
        mode_cache.unlink(missing_ok=True)
    except OSError:
        pass

    if not NIRI_DIR.is_dir():
        return
    try:
        changed = False
        if NIRI_WIN_F_KDL.exists():
            NIRI_WIN_F_KDL.unlink(missing_ok=True)
            changed = True
        if NIRI_CUSTOM_MAIN.is_file():
            existing = NIRI_CUSTOM_MAIN.read_text(encoding="utf-8")
            if NIRI_MARKER_START in existing:
                cleaned = _strip_niri_marker_block(existing)
                NIRI_CUSTOM_MAIN.write_text(cleaned, encoding="utf-8")
                changed = True
        if changed and shutil.which("niri"):
            subprocess.run(
                ["niri", "msg", "action", "load-config-file"],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
                check=False,
            )
    except Exception:
        pass


def refresh_desktop_caches() -> None:
    for cmd in (
        ["update-desktop-database", str(DESKTOP_FILE.parent)],
        ["gtk-update-icon-cache", "-f", "-t", str(HOME_DIR / ".local" / "share" / "icons" / "hicolor")],
    ):
        try:
            subprocess.run(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=False)
        except Exception:
            pass


def write_launcher_and_desktop() -> None:
    BIN_LAUNCHER.parent.mkdir(parents=True, exist_ok=True)
    launcher_content = (
        "#!/usr/bin/env bash\n"
        "if [[ -z \"${XMODIFIERS:-}\" ]]; then\n"
        "  if pgrep -x fcitx5 >/dev/null 2>&1 || pgrep -x fcitx >/dev/null 2>&1; then\n"
        "    export XMODIFIERS=\"@im=fcitx\"\n"
        "  elif pgrep -x ibus-daemon >/dev/null 2>&1; then\n"
        "    export XMODIFIERS=\"@im=ibus\"\n"
        "  fi\n"
        "fi\n"
        f"exec \"{INSTALL_DIR / 'bin' / 'shijuan'}\" \"$@\"\n"
    )
    BIN_LAUNCHER.write_text(launcher_content, encoding="utf-8")
    os.chmod(BIN_LAUNCHER, 0o755)

    ICON_DIR.mkdir(parents=True, exist_ok=True)
    ICON_FILE.write_bytes(get_svg_bytes())
    os.chmod(ICON_FILE, 0o644)

    DESKTOP_FILE.parent.mkdir(parents=True, exist_ok=True)
    desktop_content = (
        "[Desktop Entry]\n"
        "Type=Application\n"
        f"Name={APP_NAME}\n"
        f"Name[en]={APP_EN_NAME}\n"
        "GenericName=Novel & Comic Reader\n"
        "GenericName[zh_CN]=小说漫画阅读器\n"
        "Comment=纯原生小说与漫画阅读器（Linux 版）\n"
        f"Exec={BIN_LAUNCHER}\n"
        "Icon=shijuan\n"
        "Terminal=false\n"
        "Categories=Office;Education;Utility;\n"
        "StartupWMClass=com-storm-shijuan-MainKt\n"
        "Keywords=novel;comic;reader;ebook;epub;shijuan;拾卷;小说;漫画;\n"
    )
    DESKTOP_FILE.write_text(desktop_content, encoding="utf-8")
    os.chmod(DESKTOP_FILE, 0o755)


def write_local_uninstaller() -> None:
    """在 $HOME/slim-shijuan/ 内写入轻量独立卸载脚本，卸载时无需重新下载大包。"""
    py_offset_str = os.environ.get("SHIJUAN_PY_OFFSET", "")
    py_size_str = os.environ.get("SHIJUAN_PY_SIZE", "")
    if py_offset_str.isdigit() and py_size_str.isdigit() and int(py_size_str) > 0:
        with open(SELF_PATH, "rb") as f:
            f.seek(int(py_offset_str))
            py_bytes = f.read(int(py_size_str))
    elif SELF_PATH.suffix == ".py" and SELF_PATH.is_file():
        py_bytes = SELF_PATH.read_bytes()
    else:
        return

    uninst_py = INSTALL_DIR / "uninstall.py"
    uninst_sh = INSTALL_DIR / "uninstall"
    uninst_py.write_bytes(py_bytes)
    os.chmod(uninst_py, 0o755)
    uninst_sh.write_text(
        "#!/usr/bin/env bash\n"
        f"exec python3 \"{uninst_py}\" --uninstall \"$@\"\n",
        encoding="utf-8",
    )
    os.chmod(uninst_sh, 0o755)


def run_install(progress_cb) -> None:
    """执行安装流程，progress_cb(fraction: float, message: str)。"""
    if PAYLOAD_OFFSET <= 0 or PAYLOAD_BYTES <= 0:
        raise RuntimeError("安装包元数据损坏（找不到内置载荷偏移量）")

    progress_cb(0.02, "正在检查目标安装目录...")
    safe_stop_running_app()

    staging_dir = HOME_DIR / f".slim-shijuan-staging-{os.getpid()}"
    backup_dir = HOME_DIR / f".slim-shijuan-backup-{os.getpid()}"
    for path in (staging_dir, backup_dir):
        if path.exists():
            shutil.rmtree(path, ignore_errors=True)
    staging_dir.mkdir(parents=True, exist_ok=True)

    try:
        progress_cb(0.05, "正在解压应用运行时与依赖库...")
        cmd = ["tar", "--zstd", "-xf", "-", "-C", str(staging_dir)]
        proc = subprocess.Popen(
            cmd,
            stdin=subprocess.PIPE,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.PIPE,
        )
        assert proc.stdin is not None

        chunk_size = 64 * 1024
        bytes_sent = 0
        last_report = 0.0
        with open(SELF_PATH, "rb") as src:
            src.seek(PAYLOAD_OFFSET)
            remaining = PAYLOAD_BYTES
            while remaining > 0:
                to_read = min(chunk_size, remaining)
                chunk = src.read(to_read)
                if not chunk:
                    break
                try:
                    proc.stdin.write(chunk)
                except BrokenPipeError:
                    break
                bytes_sent += len(chunk)
                remaining -= len(chunk)
                now = time.monotonic()
                if now - last_report >= 0.025 or remaining == 0:
                    ratio = min(1.0, bytes_sent / max(1, PAYLOAD_BYTES))
                    pct = 0.05 + ratio * 0.77  # 5% -> 82%
                    mb_done = bytes_sent / (1024 * 1024)
                    mb_total = PAYLOAD_BYTES / (1024 * 1024)
                    progress_cb(pct, f"正在解压安装包 ({mb_done:.1f} / {mb_total:.1f} MB)...")
                    last_report = now

        proc.stdin.close()
        stderr_data = proc.stderr.read().decode("utf-8", errors="replace") if proc.stderr else ""
        ret = proc.wait()
        if ret != 0:
            raise RuntimeError(f"解压失败 (tar 退出码 {ret}): {stderr_data.strip()}")

        if not (staging_dir / "bin" / "shijuan").is_file():
            raise RuntimeError("解压结果缺少可执行文件 bin/shijuan")

        progress_cb(0.85, f"正在部署至 {INSTALL_DIR}/ ...")
        if INSTALL_DIR.exists():
            INSTALL_DIR.rename(backup_dir)
        staging_dir.rename(INSTALL_DIR)
        if backup_dir.exists():
            shutil.rmtree(backup_dir, ignore_errors=True)

        progress_cb(0.91, "正在写入安装清单标记...")
        manifest = {
            "app": APP_EN_NAME,
            "version": APP_VERSION,
            "install_dir": str(INSTALL_DIR),
            "launcher": str(BIN_LAUNCHER),
            "desktop_file": str(DESKTOP_FILE),
            "icon_file": str(ICON_FILE),
            "installed_at": time.strftime("%Y-%m-%d %H:%M:%S"),
        }
        MARKER_FILE.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")

        progress_cb(0.95, "正在创建命令入口、卸载脚本与窗口集成...")
        write_launcher_and_desktop()
        write_local_uninstaller()
        configure_niri_integration()

        progress_cb(0.98, "正在刷新桌面应用与图标缓存...")
        refresh_desktop_caches()

        progress_cb(1.0, f"安装完成！已安装到 {INSTALL_DIR}/")
    except Exception:
        if staging_dir.exists():
            shutil.rmtree(staging_dir, ignore_errors=True)
        if backup_dir.exists() and not INSTALL_DIR.exists():
            try:
                backup_dir.rename(INSTALL_DIR)
            except Exception:
                pass
        raise


def run_uninstall(progress_cb, remove_user_data: bool = False) -> None:
    """执行卸载流程，progress_cb(fraction: float, message: str)。"""
    # 安全校验，防止误删非预期目录
    assert INSTALL_DIR.name == "slim-shijuan" and INSTALL_DIR.parent == HOME_DIR

    progress_cb(0.05, "正在检查并停止运行中的拾卷进程...")
    safe_stop_running_app()

    if INSTALL_DIR.exists():
        all_files: list[tuple[Path, int]] = []
        all_dirs: list[Path] = []
        total_bytes = 0

        progress_cb(0.10, "正在统计已安装文件...")
        for root, dirs, files in os.walk(INSTALL_DIR, topdown=False, followlinks=False):
            root_path = Path(root)
            for name in files:
                fpath = root_path / name
                try:
                    size = 0 if fpath.is_symlink() else fpath.stat().st_size
                except OSError:
                    size = 0
                all_files.append((fpath, size))
                total_bytes += max(size, 4096)
            for name in dirs:
                all_dirs.append(root_path / name)

        deleted_bytes = 0
        last_report = 0.0
        total_files = max(1, len(all_files))
        for idx, (fpath, size) in enumerate(all_files, start=1):
            try:
                fpath.unlink(missing_ok=True)
            except IsADirectoryError:
                shutil.rmtree(fpath, ignore_errors=True)
            deleted_bytes += max(size, 4096)
            now = time.monotonic()
            if now - last_report >= 0.02 or idx == total_files:
                ratio = min(1.0, deleted_bytes / max(1, total_bytes))
                pct = 0.12 + ratio * 0.68  # 12% -> 80%
                progress_cb(pct, f"正在移除程序文件 ({idx}/{total_files})...")
                last_report = now

        progress_cb(0.83, "正在清理空目录...")
        for dpath in all_dirs:
            try:
                if dpath.is_symlink():
                    dpath.unlink(missing_ok=True)
                else:
                    dpath.rmdir()
            except OSError:
                shutil.rmtree(dpath, ignore_errors=True)
        if INSTALL_DIR.exists():
            shutil.rmtree(INSTALL_DIR, ignore_errors=True)
    else:
        progress_cb(0.83, "主程序目录已不存在，继续清理残留快捷方式...")

    progress_cb(0.88, "正在移除命令入口、桌面快捷方式与窗口集成...")
    remove_niri_integration()
    if BIN_LAUNCHER.is_file() or BIN_LAUNCHER.is_symlink():
        try:
            content = BIN_LAUNCHER.read_text(encoding="utf-8", errors="ignore")
            if "slim-shijuan" in content or "shijuan" in content:
                BIN_LAUNCHER.unlink(missing_ok=True)
        except OSError:
            BIN_LAUNCHER.unlink(missing_ok=True)

    for item in (DESKTOP_FILE, ICON_FILE):
        try:
            item.unlink(missing_ok=True)
        except OSError:
            pass

    if remove_user_data and CONFIG_DIR.exists():
        progress_cb(0.93, "正在清理用户书架与配置数据...")
        shutil.rmtree(CONFIG_DIR, ignore_errors=True)

    progress_cb(0.97, "正在刷新桌面应用缓存...")
    refresh_desktop_caches()

    progress_cb(1.0, "卸载完成！再次打开此程序可重新安装拾卷。")


def run_cli(mode_override: str | None, auto_yes: bool, purge_data: bool) -> int:
    installed_info = detect_installed()
    if mode_override == "install":
        is_uninstall = False
    elif mode_override == "uninstall":
        is_uninstall = True
    else:
        is_uninstall = installed_info is not None

    action_label = "卸载" if is_uninstall else "安装"
    print(f"=== {APP_NAME} ({APP_EN_NAME}) v{APP_VERSION} Linux 安装程序 ===")
    if is_uninstall:
        ver = (installed_info or {}).get("version", APP_VERSION)
        print(f"状态：检测到已安装版本 v{ver} ({INSTALL_DIR}/)")
        print(f"操作：将执行【卸载】，移除 {INSTALL_DIR}/ 及桌面入口。")
        if not purge_data:
            print(f"说明：个人书架与设置 ({CONFIG_DIR}) 将予以保留。")
    else:
        print("状态：当前未安装")
        print(f"操作：将执行【安装】至 {INSTALL_DIR}/")

    if not auto_yes:
        if not sys.stdin.isatty():
            print(f"当前为非交互终端，如需直接执行{action_label}请附加 --yes 参数。", file=sys.stderr)
            return 1
        try:
            ans = input(f"确认开始{action_label}？[Y/n]: ").strip().lower()
        except EOFError:
            ans = "n"
        if ans not in ("", "y", "yes"):
            print("已取消。")
            return 0

    def cli_progress(frac: float, msg: str) -> None:
        bar_len = 28
        filled = int(round(bar_len * max(0.0, min(1.0, frac))))
        bar = "█" * filled + "░" * (bar_len - filled)
        pct = int(round(frac * 100))
        sys.stdout.write(f"\r[{bar}] {pct:3d}%  {msg[:44]:<44}")
        sys.stdout.flush()

    try:
        if is_uninstall:
            run_uninstall(cli_progress, remove_user_data=purge_data)
        else:
            run_install(cli_progress)
        sys.stdout.write("\n")
        return 0
    except Exception as exc:
        sys.stdout.write("\n")
        print(f"错误：{exc}", file=sys.stderr)
        return 1


def run_gui(mode_override: str | None, auto_start: bool, purge_data: bool) -> int:
    import gi

    gi.require_version("Gtk", "3.0")
    gi.require_version("Gdk", "3.0")
    from gi.repository import Gtk, Gdk, GdkPixbuf, GLib, Pango

    css = b"""
    window {
        background-color: #FAF6F0;
    }
    .header-title {
        font-size: 18px;
        font-weight: 700;
        color: #2B2118;
    }
    .header-sub {
        font-size: 12px;
        color: #705F4E;
    }
    .badge-install {
        background-color: #EFE2CF;
        color: #7D4E24;
        border-radius: 10px;
        padding: 3px 10px;
        font-size: 11px;
        font-weight: 600;
    }
    .badge-uninstall {
        background-color: #FCE6E4;
        color: #A8322D;
        border-radius: 10px;
        padding: 3px 10px;
        font-size: 11px;
        font-weight: 600;
    }
    .badge-done {
        background-color: #E2F2E6;
        color: #256B3B;
        border-radius: 10px;
        padding: 3px 10px;
        font-size: 11px;
        font-weight: 600;
    }
    .info-card {
        background-color: #FFFFFF;
        border: 1px solid #E8DEC8;
        border-radius: 12px;
        padding: 14px 16px;
    }
    .info-line {
        font-size: 12.5px;
        color: #46392D;
    }
    .status-text {
        font-size: 12.5px;
        color: #544537;
    }
    .pct-text {
        font-size: 12.5px;
        font-weight: 700;
        color: #7D4E24;
    }
    progressbar trough {
        min-height: 14px;
        border-radius: 7px;
        background-color: #EAE0D0;
    }
    progressbar progress {
        min-height: 14px;
        border-radius: 7px;
        background-color: #8C5A2B;
    }
    .uninstall-mode progressbar progress {
        background-color: #C44536;
    }
    .btn-primary {
        background-image: none;
        background-color: #8C5A2B;
        color: #FFFFFF;
        border: none;
        border-radius: 8px;
        padding: 8px 18px;
        font-weight: 600;
    }
    .btn-primary:hover {
        background-color: #774B22;
    }
    .btn-danger {
        background-image: none;
        background-color: #C44536;
        color: #FFFFFF;
        border: none;
        border-radius: 8px;
        padding: 8px 18px;
        font-weight: 600;
    }
    .btn-danger:hover {
        background-color: #A9382B;
    }
    .btn-secondary {
        background-image: none;
        background-color: #EFE7DA;
        color: #3D3126;
        border: 1px solid #DDD0BC;
        border-radius: 8px;
        padding: 8px 16px;
    }
    """
    provider = Gtk.CssProvider()
    provider.load_from_data(css)
    screen = Gdk.Screen.get_default()
    if screen is not None:
        Gtk.StyleContext.add_provider_for_screen(
            screen, provider, Gtk.STYLE_PROVIDER_PRIORITY_APPLICATION
        )

    class InstallerWindow(Gtk.Window):
        def __init__(self) -> None:
            installed_info = detect_installed()
            if mode_override == "install":
                self.is_uninstall = False
            elif mode_override == "uninstall":
                self.is_uninstall = True
            else:
                self.is_uninstall = installed_info is not None

            title = f"{APP_NAME} ({APP_EN_NAME}) - {'卸载程序' if self.is_uninstall else '安装程序'}"
            super().__init__(title=title)
            self.set_default_size(500, -1)
            self.set_resizable(False)
            self.set_position(Gtk.WindowPosition.CENTER)
            self.set_border_width(22)
            self.running = False
            self.finished_success = False

            if self.is_uninstall:
                self.get_style_context().add_class("uninstall-mode")

            try:
                loader = GdkPixbuf.PixbufLoader.new_with_type("svg")
                loader.set_size(54, 54)
                loader.write(get_svg_bytes())
                loader.close()
                pixbuf = loader.get_pixbuf()
                if pixbuf is not None:
                    self.set_icon(pixbuf)
            except Exception:
                pixbuf = None

            root = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=16)
            self.add(root)

            # Header
            header = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=14)
            root.pack_start(header, False, False, 0)

            if pixbuf is not None:
                header.pack_start(Gtk.Image.new_from_pixbuf(pixbuf), False, False, 0)

            title_box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=4)
            header.pack_start(title_box, True, True, 0)

            top_row = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=8)
            title_box.pack_start(top_row, False, False, 0)

            lbl_title = Gtk.Label(label=f"{APP_NAME} · {APP_EN_NAME}")
            lbl_title.get_style_context().add_class("header-title")
            lbl_title.set_halign(Gtk.Align.START)
            top_row.pack_start(lbl_title, False, False, 0)

            self.badge = Gtk.Label(
                label="已安装 · 卸载模式" if self.is_uninstall else "准备安装 · 安装模式"
            )
            self.badge.get_style_context().add_class(
                "badge-uninstall" if self.is_uninstall else "badge-install"
            )
            top_row.pack_start(self.badge, False, False, 0)

            ver = (installed_info or {}).get("version", APP_VERSION)
            sub_txt = (
                f"检测到已安装版本 v{ver}，点击「开始卸载」将移除程序文件"
                if self.is_uninstall
                else f"版本 v{APP_VERSION} · 原生小说与漫画阅读器 (Linux x64)"
            )
            self.lbl_sub = Gtk.Label(label=sub_txt)
            self.lbl_sub.get_style_context().add_class("header-sub")
            self.lbl_sub.set_halign(Gtk.Align.START)
            self.lbl_sub.set_line_wrap(True)
            title_box.pack_start(self.lbl_sub, False, False, 0)

            # Info Card
            card = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=7)
            card.get_style_context().add_class("info-card")
            root.pack_start(card, False, False, 0)

            info_lines = (
                [
                    f"安装路径：{INSTALL_DIR}/",
                    f"清理范围：主程序目录、{BIN_LAUNCHER}、桌面快捷方式与 Niri 窗口配置",
                    f"用户数据：默认保留书架与阅读设置 ({CONFIG_DIR})",
                ]
                if self.is_uninstall
                else [
                    f"安装目录：{INSTALL_DIR}/",
                    f"快捷入口：{BIN_LAUNCHER} 及桌面应用菜单项",
                    "中文输入：内置 Fcitx / IBus XIM 自动配置支持",
                    "窗口缩放：集成 Niri Win+F 三档切换（仅对拾卷生效）",
                ]
            )
            for line in info_lines:
                lbl = Gtk.Label(label=line)
                lbl.get_style_context().add_class("info-line")
                lbl.set_halign(Gtk.Align.START)
                lbl.set_selectable(True)
                card.pack_start(lbl, False, False, 0)

            self.chk_purge = None
            if self.is_uninstall:
                self.chk_purge = Gtk.CheckButton.new_with_label(
                    f"同时删除个人书架与阅读设置 ({CONFIG_DIR})"
                )
                self.chk_purge.set_active(purge_data)
                card.pack_start(self.chk_purge, False, False, 4)

            # Progress section
            prog_box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=6)
            root.pack_start(prog_box, False, False, 0)

            status_row = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=8)
            prog_box.pack_start(status_row, False, False, 0)

            self.lbl_status = Gtk.Label(
                label="等待确认卸载..." if self.is_uninstall else "准备就绪，点击「开始安装」..."
            )
            self.lbl_status.get_style_context().add_class("status-text")
            self.lbl_status.set_halign(Gtk.Align.START)
            self.lbl_status.set_ellipsize(Pango.EllipsizeMode.MIDDLE)
            status_row.pack_start(self.lbl_status, True, True, 0)

            self.lbl_pct = Gtk.Label(label="0%")
            self.lbl_pct.get_style_context().add_class("pct-text")
            status_row.pack_end(self.lbl_pct, False, False, 0)

            self.progress = Gtk.ProgressBar()
            self.progress.set_fraction(0.0)
            prog_box.pack_start(self.progress, False, False, 0)

            # Buttons
            btn_row = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=10)
            root.pack_start(btn_row, False, False, 0)

            self.btn_launch = Gtk.Button(label="启动拾卷")
            self.btn_launch.get_style_context().add_class("btn-secondary")
            self.btn_launch.set_no_show_all(True)
            self.btn_launch.connect("clicked", self.on_launch_clicked)
            btn_row.pack_start(self.btn_launch, False, False, 0)

            spacer = Gtk.Box()
            btn_row.pack_start(spacer, True, True, 0)

            self.btn_cancel = Gtk.Button(label="退出")
            self.btn_cancel.get_style_context().add_class("btn-secondary")
            self.btn_cancel.connect("clicked", lambda *_: self.close())
            btn_row.pack_start(self.btn_cancel, False, False, 0)

            self.btn_action = Gtk.Button(label="开始卸载" if self.is_uninstall else "开始安装")
            self.btn_action.get_style_context().add_class(
                "btn-danger" if self.is_uninstall else "btn-primary"
            )
            self.btn_action.connect("clicked", self.on_action_clicked)
            btn_row.pack_start(self.btn_action, False, False, 0)

            self.connect("delete-event", self.on_delete_event)
            self.show_all()

            if auto_start:
                GLib.idle_add(self.start_worker)

        def on_delete_event(self, *_args) -> bool:
            return self.running

        def on_launch_clicked(self, _btn) -> None:
            try:
                subprocess.Popen(
                    [str(BIN_LAUNCHER)],
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                    start_new_session=True,
                )
            except Exception as exc:
                self.lbl_status.set_text(f"启动失败：{exc}")
                return
            Gtk.main_quit()

        def on_action_clicked(self, _btn) -> None:
            if self.finished_success:
                Gtk.main_quit()
                return
            if not self.running:
                self.start_worker()

        def start_worker(self) -> bool:
            self.running = True
            self.btn_action.set_sensitive(False)
            self.btn_cancel.set_sensitive(False)
            if self.chk_purge is not None:
                self.chk_purge.set_sensitive(False)
            purge = bool(self.chk_purge.get_active()) if self.chk_purge is not None else False

            def on_progress(frac: float, msg: str) -> None:
                def _ui() -> bool:
                    clamped = max(0.0, min(1.0, frac))
                    self.progress.set_fraction(clamped)
                    self.lbl_pct.set_text(f"{int(round(clamped * 100))}%")
                    self.lbl_status.set_text(msg)
                    return False

                GLib.idle_add(_ui)

            def worker() -> None:
                err_msg = None
                try:
                    if self.is_uninstall:
                        run_uninstall(on_progress, remove_user_data=purge)
                    else:
                        run_install(on_progress)
                except Exception as exc:
                    err_msg = str(exc)

                def _done() -> bool:
                    self.running = False
                    self.btn_cancel.set_sensitive(True)
                    if err_msg:
                        self.lbl_status.set_text(f"操作失败：{err_msg}")
                        self.btn_action.set_sensitive(True)
                    else:
                        self.finished_success = True
                        self.progress.set_fraction(1.0)
                        self.lbl_pct.set_text("100%")
                        for cls in ("badge-install", "badge-uninstall"):
                            self.badge.get_style_context().remove_class(cls)
                        self.badge.get_style_context().add_class("badge-done")
                        if self.is_uninstall:
                            self.badge.set_text("卸载完成")
                            self.lbl_sub.set_text("已清理程序目录与快捷方式，再次打开本程序可重新安装")
                        else:
                            self.badge.set_text("安装完成")
                            self.lbl_sub.set_text("再次打开本安装程序即可进入卸载界面")
                            self.btn_launch.set_visible(True)
                        self.btn_cancel.set_visible(False)
                        self.btn_action.set_label("完成关闭")
                        self.btn_action.get_style_context().remove_class("btn-danger")
                        self.btn_action.get_style_context().add_class("btn-primary")
                        self.btn_action.set_sensitive(True)
                    return False

                GLib.idle_add(_done)

            threading.Thread(target=worker, daemon=True).start()
            return False

    win = InstallerWindow()
    win.connect("destroy", Gtk.main_quit)
    Gtk.main()
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(
        prog=SELF_PATH.name,
        description=f"{APP_NAME} ({APP_EN_NAME}) Linux 安装与卸载程序",
    )
    group = parser.add_mutually_exclusive_group()
    group.add_argument("--install", action="store_true", help="强制执行安装模式")
    group.add_argument("--uninstall", action="store_true", help="强制执行卸载模式")
    parser.add_argument("--cli", action="store_true", help="强制使用终端进度条模式")
    parser.add_argument("--yes", "-y", action="store_true", help="CLI 模式跳过确认提示")
    parser.add_argument("--auto", action="store_true", help="打开 GUI 后自动开始执行当前模式")
    parser.add_argument("--purge", action="store_true", help="卸载时同时清理 ~/.config/shijuan 用户数据")
    args = parser.parse_args()

    mode_override = "install" if args.install else ("uninstall" if args.uninstall else None)
    has_display = bool(os.environ.get("WAYLAND_DISPLAY") or os.environ.get("DISPLAY"))

    if not args.cli and has_display:
        try:
            return run_gui(mode_override, args.auto, args.purge)
        except Exception as exc:
            print(f"GUI 初始化失败，切换至终端模式：{exc}", file=sys.stderr)

    return run_cli(mode_override, args.yes, args.purge)


if __name__ == "__main__":
    raise SystemExit(main())
