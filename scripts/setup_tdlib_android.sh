#!/usr/bin/env bash
set -euo pipefail

# Reproducible helper for building/installing official Telegram TDLib Android JNI
# binaries (libtdjni.so) and Java bindings (org.drinkless.tdlib) into NexDrive.
#
# Usage (Interactive / Local):
#   export ANDROID_NDK_HOME=$ANDROID_SDK_ROOT/ndk/27.0.12077973
#   AUTO_BUILD_TDLIB=1 bash scripts/setup_tdlib_android.sh
#
# Optional env vars:
#   AUTO_BUILD_TDLIB=1   Run OpenSSL + TDLib Android cross-compilation automatically
#   TDLIB_ABIS           Space-separated ABIs (default: "arm64-v8a armeabi-v7a x86_64")

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK_DIR="${ROOT_DIR}/.tdlib-build"
JNILIBS_DIR="${ROOT_DIR}/app/src/main/jniLibs"
JAVA_DEST_DIR="${ROOT_DIR}/telegram/tdlib/src/main/java"
AUTO_BUILD_TDLIB="${AUTO_BUILD_TDLIB:-0}"
TDLIB_ABIS="${TDLIB_ABIS:-arm64-v8a armeabi-v7a x86_64}"

echo "==> NexDrive TDLib Android Setup"
echo "    Workspace: ${ROOT_DIR}"

if ! command -v cmake >/dev/null 2>&1 || ! command -v git >/dev/null 2>&1; then
  echo "ERROR: 'git' and 'cmake' are required to build TDLib from source."
  exit 1
fi

export ANDROID_NDK_ROOT="${ANDROID_NDK_ROOT:-${ANDROID_NDK_HOME:-}}"
if [ -z "${ANDROID_NDK_ROOT}" ] && [ "${AUTO_BUILD_TDLIB}" != "1" ]; then
  echo "ERROR: ANDROID_NDK_HOME / ANDROID_NDK_ROOT is not set."
  echo "Set ANDROID_NDK_HOME (e.g., \$ANDROID_SDK_ROOT/ndk/27.0.12077973) and re-run."
  exit 1
fi

mkdir -p "${WORK_DIR}"
if [ ! -d "${WORK_DIR}/td" ]; then
  echo "==> Cloning official TDLib repository..."
  git clone --depth 1 https://github.com/tdlib/td.git "${WORK_DIR}/td"
fi

TD_ANDROID_BUILD="${WORK_DIR}/td/example/android"

if [ "${AUTO_BUILD_TDLIB}" = "1" ]; then
  echo "==> Building OpenSSL & TDLib for Android (this may take 20-40 minutes on a clean cache)..."
  pushd "${TD_ANDROID_BUILD}" >/dev/null
  if [ -x ./check-environment.sh ]; then
    ./check-environment.sh
  fi
  if [ -z "${ANDROID_NDK_ROOT}" ] && [ -x ./fetch-sdk.sh ]; then
    ./fetch-sdk.sh
  fi
  ./build-openssl.sh
  ./build-tdlib.sh
  popd >/dev/null
fi

COPIED_SO=0
for lib_dir_name in libs jniLibs; do
  if [ -d "${TD_ANDROID_BUILD}/tdlib/src/main/${lib_dir_name}" ]; then
    for abi in ${TDLIB_ABIS}; do
      SO_PATH="${TD_ANDROID_BUILD}/tdlib/src/main/${lib_dir_name}/${abi}/libtdjni.so"
      if [ -f "${SO_PATH}" ]; then
        mkdir -p "${JNILIBS_DIR}/${abi}"
        cp -v "${SO_PATH}" "${JNILIBS_DIR}/${abi}/libtdjni.so"
        COPIED_SO=$((COPIED_SO + 1))
      fi
    done
  fi
done

if [ -d "${TD_ANDROID_BUILD}/tdlib/src/main/java/org/drinkless/tdlib" ]; then
  mkdir -p "${JAVA_DEST_DIR}/org/drinkless/tdlib"
  cp -rv "${TD_ANDROID_BUILD}/tdlib/src/main/java/org/drinkless/tdlib/." "${JAVA_DEST_DIR}/org/drinkless/tdlib/"
  echo "==> Installed org.drinkless.tdlib Java bindings into :telegram:tdlib (copied ${COPIED_SO} .so binaries)"
else
  echo "==> Pre-built TDLib artifacts not found yet at ${TD_ANDROID_BUILD}/tdlib."
  echo "    Run with AUTO_BUILD_TDLIB=1 or execute TDLib's build scripts inside ${TD_ANDROID_BUILD}, then re-run this script."
  if [ "${AUTO_BUILD_TDLIB}" = "1" ]; then
    exit 1
  fi
fi
