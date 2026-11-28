#!/usr/bin/env bash
set -euo pipefail

# Reproducible helper for building/installing official Telegram TDLib Android JNI
# binaries (libtdjni.so) and Java bindings (org.drinkless.tdlib) into NexDrive.
#
# Usage (Interactive / Local):
#   export ANDROID_SDK_ROOT=/path/to/android-sdk
#   AUTO_BUILD_TDLIB=1 bash scripts/setup_tdlib_android.sh
#
# Optional env vars:
#   AUTO_BUILD_TDLIB=1    Run OpenSSL + TDLib Android cross-compilation automatically
#   CLEAN_TDLIB_WORKDIR=1 Remove temporary .tdlib-build directory after copying artifacts
#   TDLIB_ABIS            Space-separated ABIs (default: "arm64-v8a armeabi-v7a x86_64")

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK_DIR="${ROOT_DIR}/.tdlib-build"
JNILIBS_DIR="${ROOT_DIR}/app/src/main/jniLibs"
JAVA_DEST_DIR="${ROOT_DIR}/telegram/tdlib/src/main/java"
AUTO_BUILD_TDLIB="${AUTO_BUILD_TDLIB:-0}"
CLEAN_TDLIB_WORKDIR="${CLEAN_TDLIB_WORKDIR:-0}"
TDLIB_ABIS="${TDLIB_ABIS:-arm64-v8a armeabi-v7a x86_64}"

run_with_yes() {
  # Avoid SIGPIPE (exit 141) from `yes` failing the whole command under `set -o pipefail`.
  (
    set +o pipefail
    yes 2>/dev/null | "$@"
  )
}

echo "==> NexDrive TDLib Android Setup"
echo "    Workspace: ${ROOT_DIR}"

if ! command -v cmake >/dev/null 2>&1 || ! command -v git >/dev/null 2>&1; then
  echo "ERROR: 'git' and 'cmake' are required to build TDLib from source."
  exit 1
fi

SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -z "${SDK_ROOT}" ] && [ "${AUTO_BUILD_TDLIB}" != "1" ]; then
  echo "ERROR: ANDROID_SDK_ROOT / ANDROID_HOME is not set."
  exit 1
fi

mkdir -p "${WORK_DIR}"
if [ ! -d "${WORK_DIR}/td" ]; then
  echo "==> Cloning official TDLib repository..."
  git clone --depth 1 https://github.com/tdlib/td.git "${WORK_DIR}/td"
fi

TD_ANDROID_BUILD="${WORK_DIR}/td/example/android"

if [ "${AUTO_BUILD_TDLIB}" = "1" ]; then
  echo "==> Preparing Android SDK/NDK & building OpenSSL + TDLib (20-40 min on clean cache)..."
  pushd "${TD_ANDROID_BUILD}" >/dev/null

  if [ -x ./check-environment.sh ]; then
    ./check-environment.sh
  fi

  SDK_MGR="${SDK_MGR:-}"
  if [ -z "${SDK_MGR}" ] && [ -n "${SDK_ROOT}" ] && [ -d "${SDK_ROOT}/cmdline-tools" ]; then
    SDK_MGR="$(find "${SDK_ROOT}/cmdline-tools" -name sdkmanager -type f | head -n 1 || true)"
  fi

  BUILT_WITH_SYSTEM_SDK=0
  if [ -n "${SDK_ROOT}" ] && [ -d "${SDK_ROOT}" ] && [ -n "${SDK_MGR}" ] && [ -f ./fetch-sdk.sh ]; then
    REQUIRED_PKGS="$(grep -oE '(ndk|cmake|platforms|build-tools);[A-Za-z0-9._-]+' ./fetch-sdk.sh | sort -u || true)"
    if [ -n "${REQUIRED_PKGS}" ]; then
      echo "==> Installing TDLib-required SDK packages into ${SDK_ROOT}:"
      echo "${REQUIRED_PKGS}"
      run_with_yes "${SDK_MGR}" --sdk_root="${SDK_ROOT}" --licenses >/dev/null || true
      # shellcheck disable=SC2086
      run_with_yes "${SDK_MGR}" --sdk_root="${SDK_ROOT}" ${REQUIRED_PKGS}
      ln -sfn "${SDK_ROOT}" SDK
      if ./build-openssl.sh "${SDK_ROOT}" && ./build-tdlib.sh "${SDK_ROOT}"; then
        BUILT_WITH_SYSTEM_SDK=1
      else
        echo "==> System SDK build did not complete; falling back to TDLib's ./fetch-sdk.sh..."
        rm -f SDK
      fi
    fi
  fi

  if [ "${BUILT_WITH_SYSTEM_SDK}" != "1" ]; then
    echo "==> Running TDLib ./fetch-sdk.sh..."
    run_with_yes ./fetch-sdk.sh
    ./build-openssl.sh
    ./build-tdlib.sh
  fi

  if [ -L SDK ]; then
    rm -f SDK
  fi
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

if [ "${CLEAN_TDLIB_WORKDIR}" = "1" ] && [ -d "${WORK_DIR}" ]; then
  rm -rf "${WORK_DIR}"
fi
