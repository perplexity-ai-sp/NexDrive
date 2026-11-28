#!/usr/bin/env bash
set -euo pipefail

# Reproducible helper for building/installing official Telegram TDLib Android JNI
# binaries (libtdjni.so) and Java bindings (org.drinkless.tdlib) into NexDrive.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK_DIR="${ROOT_DIR}/.tdlib-build"
JNILIBS_DIR="${ROOT_DIR}/app/src/main/jniLibs"
JAVA_DEST_DIR="${ROOT_DIR}/telegram/tdlib/src/main/java"
AUTO_BUILD_TDLIB="${AUTO_BUILD_TDLIB:-0}"
CLEAN_TDLIB_WORKDIR="${CLEAN_TDLIB_WORKDIR:-0}"
TDLIB_ABIS="${TDLIB_ABIS:-arm64-v8a armeabi-v7a x86_64}"

run_with_yes() {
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

mkdir -p "${WORK_DIR}"
if [ ! -d "${WORK_DIR}/td" ]; then
  echo "==> Cloning official TDLib repository..."
  git clone --depth 1 https://github.com/tdlib/td.git "${WORK_DIR}/td"
fi

TD_ANDROID_BUILD="${WORK_DIR}/td/example/android"

if [ "${AUTO_BUILD_TDLIB}" = "1" ]; then
  echo "==> Preparing TDLib SDK/NDK & building OpenSSL + TDLib..."
  pushd "${TD_ANDROID_BUILD}" >/dev/null

  unset ANDROID_NDK_HOME ANDROID_NDK_ROOT ANDROID_NDK || true
  rm -rf third-party/openssl

  if [ -x ./check-environment.sh ]; then
    ./check-environment.sh
  fi

  if [ ! -d SDK ]; then
    echo "==> Running TDLib ./fetch-sdk.sh..."
    run_with_yes ./fetch-sdk.sh
  fi

  echo "==> Building OpenSSL for Android..."
  ./build-openssl.sh

  echo "==> Building TDLib & Java bindings for Android..."
  ./build-tdlib.sh

  popd >/dev/null
fi

echo "==> Copying compiled libtdjni.so and Java bindings..."
mkdir -p "${JNILIBS_DIR}"

# Copy from official tdlib/libs output directories if present
if [ -d "${TD_ANDROID_BUILD}/tdlib/libs" ]; then
  for abi in ${TDLIB_ABIS}; do
    if [ -f "${TD_ANDROID_BUILD}/tdlib/libs/${abi}/libtdjni.so" ]; then
      mkdir -p "${JNILIBS_DIR}/${abi}"
      cp -v "${TD_ANDROID_BUILD}/tdlib/libs/${abi}/libtdjni.so" "${JNILIBS_DIR}/${abi}/libtdjni.so"
    fi
  done
fi

if [ -d "${TD_ANDROID_BUILD}/tdlib/src/main/libs" ]; then
  for abi in ${TDLIB_ABIS}; do
    if [ -f "${TD_ANDROID_BUILD}/tdlib/src/main/libs/${abi}/libtdjni.so" ]; then
      mkdir -p "${JNILIBS_DIR}/${abi}"
      cp -v "${TD_ANDROID_BUILD}/tdlib/src/main/libs/${abi}/libtdjni.so" "${JNILIBS_DIR}/${abi}/libtdjni.so"
    fi
  done
fi

# Fallback: find libtdjni.so inside tdlib build directories (avoiding self-copy)
while IFS= read -r so_file; do
  if [ -f "$so_file" ] && [[ "$so_file" != *"/app/src/main/jniLibs/"* ]]; then
    for abi in ${TDLIB_ABIS}; do
      if [[ "$so_file" == *"/$abi/"* ]] || [[ "$so_file" == *"/$abi"* ]]; then
        mkdir -p "${JNILIBS_DIR}/${abi}"
        if [ "$so_file" != "${JNILIBS_DIR}/${abi}/libtdjni.so" ]; then
          cp -v "$so_file" "${JNILIBS_DIR}/${abi}/libtdjni.so"
        fi
        break
      fi
    done
  fi
done < <(find "${WORK_DIR}" -name "libtdjni.so" -type f)

JAVA_SRC_DIR=""
while IFS= read -r dir; do
  if [ -d "$dir/org/drinkless/tdlib" ]; then
    JAVA_SRC_DIR="$dir"
    break
  fi
done < <(find "${WORK_DIR}" -type d -name "org" | xargs -n1 dirname 2>/dev/null || true)

if [ -n "${JAVA_SRC_DIR}" ] && [ -d "${JAVA_SRC_DIR}/org/drinkless/tdlib" ]; then
  mkdir -p "${JAVA_DEST_DIR}/org/drinkless/tdlib"
  cp -rv "${JAVA_SRC_DIR}/org/drinkless/tdlib/." "${JAVA_DEST_DIR}/org/drinkless/tdlib/"
  echo "==> Installed org.drinkless.tdlib Java bindings into :telegram:tdlib"
else
  echo "WARNING: org.drinkless.tdlib Java bindings directory not found automatically."
fi

if [ "${CLEAN_TDLIB_WORKDIR}" = "1" ] && [ -d "${WORK_DIR}" ]; then
  rm -rf "${WORK_DIR}"
fi
