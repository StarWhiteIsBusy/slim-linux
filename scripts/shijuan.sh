#!/usr/bin/env bash
set -euo pipefail

INSTALL_DIR="$HOME/slim-shijuan"
RELEASE_URL="https://github.com/StarWhiteIsBusy/slim-linux/releases/download/desktop-linux/shijuan-linux-installer.run"
RAW_PY_URL="https://raw.githubusercontent.com/StarWhiteIsBusy/slim-linux/main/scripts/installer_template.py"

DOWNLOAD_CANDIDATES=(
  "https://gh-proxy.org/${RELEASE_URL}"
  "https://gh-proxy.com/${RELEASE_URL}"
  "${RELEASE_URL}"
)

RAW_CANDIDATES=(
  "https://gh-proxy.org/${RAW_PY_URL}"
  "https://gh-proxy.com/${RAW_PY_URL}"
  "${RAW_PY_URL}"
)

FORCE_MODE=""
FORCE_CLI=0
AUTO_FLAG="--auto"
YES_FLAG=""
PURGE_FLAG=""

for arg in "$@"; do
  case "$arg" in
    --install) FORCE_MODE="install" ;;
    --uninstall) FORCE_MODE="uninstall" ;;
    --cli) FORCE_CLI=1 ;;
    --yes|-y) YES_FLAG="--yes" ;;
    --purge) PURGE_FLAG="--purge" ;;
    --no-auto) AUTO_FLAG="" ;;
  esac
done

HAS_GUI=0
if [[ "$FORCE_CLI" -eq 0 ]] && [[ -n "${WAYLAND_DISPLAY:-}${DISPLAY:-}" ]]; then
  if python3 -c "import gi; gi.require_version('Gtk','3.0'); gi.require_version('Gdk','3.0'); from gi.repository import Gtk" >/dev/null 2>&1; then
    HAS_GUI=1
  fi
fi

IS_INSTALLED=0
if [[ -f "$INSTALL_DIR/.shijuan-installed" ]] || [[ -x "$INSTALL_DIR/bin/shijuan" ]]; then
  IS_INSTALLED=1
fi

MODE="${FORCE_MODE}"
if [[ -z "$MODE" ]]; then
  if [[ "$IS_INSTALLED" -eq 1 ]]; then
    MODE="uninstall"
  else
    MODE="install"
  fi
fi

build_exec_args() {
  local args=("--${MODE}")
  if [[ "$HAS_GUI" -eq 1 ]]; then
    [[ -n "$AUTO_FLAG" ]] && args+=("$AUTO_FLAG")
  else
    args+=("--cli" "--yes")
  fi
  [[ -n "$PURGE_FLAG" ]] && args+=("$PURGE_FLAG")
  printf '%s\n' "${args[@]}"
}

mapfile -t EXEC_ARGS < <(build_exec_args)

if [[ "$MODE" == "uninstall" ]]; then
  echo "=== 拾卷 (Shijuan) Linux 一键卸载 ==="
  if [[ -x "$INSTALL_DIR/uninstall" ]]; then
    exec "$INSTALL_DIR/uninstall" "${EXEC_ARGS[@]}"
  fi
  TMP_PY="$(mktemp --suffix=.py)"
  trap 'rm -f "$TMP_PY"' EXIT
  echo "正在获取轻量卸载模块..."
  ok=0
  for url in "${RAW_CANDIDATES[@]}"; do
    if curl -fL --progress-bar --connect-timeout 6 --max-time 20 -o "$TMP_PY" "$url"; then
      ok=1
      break
    fi
    rm -f "$TMP_PY"
  done
  if [[ "$ok" -eq 1 ]]; then
    exec python3 "$TMP_PY" "${EXEC_ARGS[@]}"
  fi
  echo "网络获取失败，改用本地清理流程..."
  rm -rf "$INSTALL_DIR" "$HOME/.local/bin/shijuan" "$HOME/.local/share/applications/shijuan.desktop" "$HOME/.local/share/icons/hicolor/scalable/apps/shijuan.svg" "$HOME/.config/niri/shijuan-win-f__custom__.kdl"
  if [[ -f "$HOME/.config/niri/__custom__.kdl" ]]; then
    python3 - <<'PY'
from pathlib import Path
p = Path.home() / ".config" / "niri" / "__custom__.kdl"
lines = p.read_text(encoding="utf-8").splitlines(keepends=True)
out, skip = [], False
for line in lines:
    s = line.strip()
    if s == "// >>> shijuan-win-f-start":
        skip = True
        continue
    if skip:
        if s == "// <<< shijuan-win-f-end":
            skip = False
        continue
    out.append(line)
p.write_text("".join(out).rstrip() + ("\n" if out else ""), encoding="utf-8")
PY
    command -v niri >/dev/null 2>&1 && niri msg action load-config-file >/dev/null 2>&1 || true
  fi
  rm -f "${XDG_RUNTIME_DIR:-/tmp}/shijuan-niri-modes.json" "/tmp/shijuan-niri-modes-$(id -u).json"
  [[ -n "$PURGE_FLAG" ]] && rm -rf "$HOME/.config/shijuan"
  echo "卸载完成。"
  exit 0
fi

echo "=== 拾卷 (Shijuan) Linux 一键安装 ==="
TMP_RUN="$(mktemp --suffix=.run)"
trap 'rm -f "$TMP_RUN"' EXIT

downloaded=0
for url in "${DOWNLOAD_CANDIDATES[@]}"; do
  echo "正在下载安装包：$url"
  if curl -fL --progress-bar --connect-timeout 8 --speed-limit 20480 --speed-time 12 -o "$TMP_RUN" "$url"; then
    # 校验确实是可执行安装脚本而非代理错误 HTML 页
    if head -n 1 "$TMP_RUN" | grep -q '^#!/usr/bin/env bash'; then
      downloaded=1
      break
    fi
    echo "警告：镜像返回内容异常，尝试下一个源..."
  else
    echo "当前源连接较慢或不可用，自动切换下一源..."
  fi
  rm -f "$TMP_RUN"
done

if [[ "$downloaded" -ne 1 ]]; then
  echo "错误：所有下载源均失败，请检查网络连接或代理设置后重试。" >&2
  exit 1
fi

chmod +x "$TMP_RUN"
echo "下载完成，正在启动安装程序（目标目录：$INSTALL_DIR/）..."
"$TMP_RUN" "${EXEC_ARGS[@]}"
