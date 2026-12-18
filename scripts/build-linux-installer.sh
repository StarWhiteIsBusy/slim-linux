#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DIST_DIR="$ROOT_DIR/desktop/build/compose/binaries/main/app/shijuan"
OUT_DIR="$ROOT_DIR/output"
OUT_FILE="$OUT_DIR/shijuan-linux-installer.run"
TEMPLATE="$ROOT_DIR/scripts/installer_template.py"
SVG_ICON="$ROOT_DIR/desktop/src/main/resources/drawable/shijuan.svg"

if [[ "${1:-}" == "--build" ]] || [[ ! -x "$DIST_DIR/bin/shijuan" ]]; then
  echo "[1/4] 构建 Linux 桌面端发布包 (:desktop:createDistributable)..."
  (cd "$ROOT_DIR" && ./gradlew :desktop:createDistributable)
else
  echo "[1/4] 复用已构建的桌面端发布包：$DIST_DIR"
fi

if [[ ! -x "$DIST_DIR/bin/shijuan" ]]; then
  echo "错误：未找到 $DIST_DIR/bin/shijuan" >&2
  exit 1
fi

if [[ -f "$ROOT_DIR/scripts/shijuan-win-f" ]]; then
  cp "$ROOT_DIR/scripts/shijuan-win-f" "$DIST_DIR/bin/shijuan-win-f"
  chmod 0755 "$DIST_DIR/bin/shijuan-win-f"
fi

APP_VERSION="$(sed -n 's/^[[:space:]]*packageVersion[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' "$ROOT_DIR/desktop/build.gradle.kts" | head -n 1)"
APP_VERSION="${APP_VERSION:-4.18.0}"

mkdir -p "$OUT_DIR"
WORK_TMP="$(mktemp -d)"
trap 'rm -rf "$WORK_TMP"' EXIT

PAYLOAD_TAR="$WORK_TMP/payload.tar.zst"
echo "[2/4] 正在压缩应用载荷 (tar + zstd)..."
tar -C "$DIST_DIR" -cf - . | zstd -T0 -9 -q -o "$PAYLOAD_TAR"

PAYLOAD_BYTES="$(wc -c < "$PAYLOAD_TAR" | tr -d ' ')"
PAYLOAD_FILES="$(find "$DIST_DIR" | wc -l | tr -d ' ')"
SVG_B64="$(base64 -w 0 "$SVG_ICON")"

echo "[3/4] 正在生成自解压安装程序 ($OUT_FILE)..."
python3 - <<PY "$TEMPLATE" "$WORK_TMP/rendered.py" "$APP_VERSION" "$PAYLOAD_BYTES" "$PAYLOAD_FILES" "$SVG_B64"
import sys
tpl_path, out_path, ver, pbytes, pfiles, svg_b64 = sys.argv[1:7]
with open(tpl_path, "r", encoding="utf-8") as f:
    src = f.read()
src = (
    src.replace("__APP_VERSION__", ver)
    .replace("__PAYLOAD_BYTES__", pbytes)
    .replace("__PAYLOAD_FILES__", pfiles)
    .replace("__SHJ_SVG_B64__", svg_b64)
)
with open(out_path, "w", encoding="utf-8", newline="\n") as f:
    f.write(src)
PY

HEADER_FILE="$WORK_TMP/header.sh"
cat > "$HEADER_FILE" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
SELF="$(readlink -f "$0")"
export SHIJUAN_INSTALLER_SELF="$SELF"
export SHIJUAN_PAYLOAD_OFFSET="000000000000"
export SHIJUAN_PY_OFFSET="000000000000"
export SHIJUAN_PY_SIZE="000000000000"
exec python3 -c '
import os
with open(os.environ["SHIJUAN_INSTALLER_SELF"], "rb") as f:
    f.seek(int(os.environ["SHIJUAN_PY_OFFSET"]))
    code = f.read(int(os.environ["SHIJUAN_PY_SIZE"])).decode("utf-8")
exec(compile(code, os.environ["SHIJUAN_INSTALLER_SELF"], "exec"), {"__name__": "__main__"})
' "$@"
#__PY_START__
EOF

python3 - <<PY "$HEADER_FILE" "$WORK_TMP/rendered.py" "$PAYLOAD_TAR" "$OUT_FILE"
import sys
header_p, py_p, tar_p, out_p = sys.argv[1:5]
header = open(header_p, "rb").read()
py_bytes = open(py_p, "rb").read()
sep = b"\n#__ARCHIVE_BELOW__\n"

py_offset = len(header)
py_size = len(py_bytes)
payload_offset = py_offset + py_size + len(sep)

header = (
    header
    .replace(b'SHIJUAN_PAYLOAD_OFFSET="000000000000"', f'SHIJUAN_PAYLOAD_OFFSET="{payload_offset:012d}"'.encode("ascii"))
    .replace(b'SHIJUAN_PY_OFFSET="000000000000"', f'SHIJUAN_PY_OFFSET="{py_offset:012d}"'.encode("ascii"))
    .replace(b'SHIJUAN_PY_SIZE="000000000000"', f'SHIJUAN_PY_SIZE="{py_size:012d}"'.encode("ascii"))
)
assert len(header) == py_offset, "header length changed after offset substitution"

with open(out_p, "wb") as out:
    out.write(header)
    out.write(py_bytes)
    out.write(sep)
    with open(tar_p, "rb") as tf:
        while True:
            buf = tf.read(1024 * 1024)
            if not buf:
                break
            out.write(buf)
PY

chmod 0755 "$OUT_FILE"
SIZE_MB="$(du -h "$OUT_FILE" | awk '{print $1}')"
echo "[4/4] 生成完成：$OUT_FILE ($SIZE_MB, 载荷文件数: $PAYLOAD_FILES)"
