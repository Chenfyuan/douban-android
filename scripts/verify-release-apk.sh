#!/usr/bin/env bash
# 校验 Release APK：apksigner 验签（可选）+ dexdump 检查 R8 之后关键构造函数仍在。
# 用法：scripts/verify-release-apk.sh <apk> [--require-signed]
set -euo pipefail

APK="${1:?用法: $0 <apk> [--require-signed]}"
REQUIRE_SIGNED="${2:-}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] || [ ! -d "$SDK/build-tools" ]; then
  echo "::error::找不到 Android SDK build-tools（ANDROID_HOME 未设置）"; exit 1
fi
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
echo "使用 build-tools: $BT"
echo "APK: $APK ($(stat -c %s "$APK") 字节)"

if "$BT/apksigner" verify --verbose "$APK" > /tmp/apksigner.out 2>&1; then
  grep -E '^Verified|^Verified using|^Verifies' /tmp/apksigner.out || true
  "$BT/apksigner" verify --print-certs "$APK" | grep -E 'certificate DN|certificate SHA-256' || true
  echo "apksigner：签名有效"
else
  cat /tmp/apksigner.out
  if [ "$REQUIRE_SIGNED" = "--require-signed" ]; then
    echo "::error::Release APK 未签名或签名无效"; exit 1
  fi
  echo "apksigner：APK 未签名（CI 无签名密钥时属正常），继续检查 R8 产物"
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
unzip -q -o "$APK" 'classes*.dex' -d "$WORK"

check_ctor() {
  local cls="$1" sig="$2" found=0
  for dex in "$WORK"/classes*.dex; do
    if "$BT/dexdump" "$dex" | awk -v cls="L${cls};" -v sig="$sig" '
      /^  Class descriptor/ { in_cls = (index($0, "'"'"'" cls "'"'"'") > 0); in_methods = 0 }
      in_cls && /^  Direct methods/ { in_methods = 1 }
      in_cls && /^  (Virtual methods|Static fields|Instance fields|source_file_idx)/ { in_methods = 0 }
      in_cls && in_methods && /name +: '"'"'<init>'"'"'/ { ctor = 1; next }
      ctor && /type +:/ { if (index($0, "'"'"'" sig "'"'"'")) hit = 1; ctor = 0 }
      END { exit hit ? 0 : 1 }
    '; then
      found=1; break
    fi
  done
  if [ "$found" = 1 ]; then
    echo "R8 检查通过：${cls}.<init>${sig}"
  else
    echo "::error::R8 检查失败：${cls}.<init>${sig} 不存在，Release 包可能启动即崩"
    return 1
  fi
}

check_ctor "androidx/work/impl/WorkDatabase_Impl" "()V"
check_ctor "com/tavi/douban/ReleaseCheckWorker" "(Landroid/content/Context;Landroidx/work/WorkerParameters;)V"
echo "Release APK 校验完成"
