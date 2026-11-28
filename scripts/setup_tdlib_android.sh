#!/usr/bin/env bash
set -euo pipefail

# Reproducible helper for building/installing official Telegram TDLib Android JNI
# binaries (libtdjni.so) and Java bindings (org.drinkless.tdlib) into NexDrive.
#
# Usage:
#   export ANDROID_NDK_HOME=/path/to/android-ndk
#   bash scripts/setup_tdlib_android.sh

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK_DIR="${ROOT_DIR}/.tdlib-build"
JNILIBS_DIR="${ROOT_DIR}/app/src/main/jniLibs"
JAVA_DEST_DIR="${ROOT_DIR}/telegram/tdlib/src/main/java"

echo "==> NexDrive TDLib Android Setup"
echo "    Workspace: ${ROOT_DIR}"

if ! command -v cmake >/dev/null 2>&1 || ! command -v git >/dev/null 2>&1; then
  echo "ERROR: 'git' and 'cmake' are required to build TDLib from source."
  exit 1
fi

if [ -z "${ANDROID_NDK_HOME:-}" ]; then
  echo "ERROR: ANDROID_NDK_HOME is not set."
  echo "Set ANDROID_NDK_HOME (e.g., \$ANDROID_SDK_ROOT/ndk/27.0.12077973) and re-run."
  exit 1
fi

mkdir -p "${WORK_DIR}"
if [ ! -d "${WORK_DIR}/td" ]; then
  echo "==> Cloning official TDLib repository..."
  git clone --depth 1 https://github.com/tdlib/td.git "${WORK_DIR}/td"
fi

echo "==> Follow TDLib official Android example build steps inside:"
echo "    ${WORK_DIR}/td/example/android"
echo ""
echo "Once TDLib's build-all.sh completes, this script expects:"
echo "  1) libtdjni.so for arm64-v8a, armeabi-v7a, x86_64"
echo "  2) org/drinkless/tdlib/*.java bindings"
echo ""

TD_ANDROID_BUILD="${WORK_DIR}/td/example/android"
if [ -d "${TD_ANDROID_BUILD}/tdlib/src/main/libs" ]; then
  for abi in arm64-v8a armeabi-v7a x86_64; do
    if [ -f "${TD_ANDROID_BUILD}/tdlib/src/main/libs/${abi}/libtdjni.so" ]; then
      mkdir -p "${JNILIBS_DIR}/${abi}"
      cp -v "${TD_ANDROID_BUILD}/tdlib/src/main/libs/${abi}/libtdjni.so" "${JNILIBS_DIR}/${abi}/libtdjni.so"
    fi
  done
fi

if [ -d "${TD_ANDROID_BUILD}/tdlib/src/main/java/org/drinkless/tdlib" ]; then
  mkdir -p "${JAVA_DEST_DIR}/org/drinkless/tdlib"
  cp -rv "${TD_ANDROID_BUILD}/tdlib/src/main/java/org/drinkless/tdlib/." "${JAVA_DEST_DIR}/org/drinkless/tdlib/"
  echo "==> Installed org.drinkless.tdlib Java bindings into :telegram:tdlib"
else
  echo "==> Pre-built TDLib artifacts not found yet at ${TD_ANDROID_BUILD}/tdlib."
  echo "    Run TDLib's Android build script inside ${TD_ANDROID_BUILD}, then re-run this script."
fi
