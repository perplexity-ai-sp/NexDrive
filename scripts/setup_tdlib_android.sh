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
TDLIB_ABIS="${TDLIB_ABIS:-arm64-v8a armeabi-v7a x86 x86_64}"

run_with_yes() {
  (
    set +o pipefail
    yes 2>/dev/null | "$@"
  )
}

copy_file_safe() {
  local src="$1"
  local dest="$2"
  local src_real dest_real
  src_real="$(realpath "$src")"
  if [ -e "$dest" ]; then
    dest_real="$(realpath "$dest")"
  else
    dest_real=""
  fi
  if [ "$src_real" != "$dest_real" ]; then
    mkdir -p "$(dirname "$dest")"
    cp -vf "$src" "$dest"
  fi
}

echo "==> NexDrive TDLib Android Setup"
echo "    Workspace: ${ROOT_DIR}"

mkdir -p "${WORK_DIR}"
if [ ! -d "${WORK_DIR}/td" ]; then
  if ! command -v git >/dev/null 2>&1; then
    echo "ERROR: 'git' is required to clone TDLib."
    exit 1
  fi
  echo "==> Cloning official TDLib repository..."
  git clone --depth 1 https://github.com/tdlib/td.git "${WORK_DIR}/td"
fi

TD_ANDROID_BUILD="${WORK_DIR}/td/example/android"

if [ "${AUTO_BUILD_TDLIB}" = "1" ]; then
  if ! command -v cmake >/dev/null 2>&1; then
    echo "ERROR: 'cmake' is required when AUTO_BUILD_TDLIB=1."
    exit 1
  fi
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

echo "==> Installing compiled libtdjni.so binaries..."
mkdir -p "${JNILIBS_DIR}"

for abi in ${TDLIB_ABIS}; do
  dest_so="${JNILIBS_DIR}/${abi}/libtdjni.so"
  copied=0

  # Prefer TDLib's stripped official Android output paths first
  for candidate in \
    "${TD_ANDROID_BUILD}/tdlib/libs/${abi}/libtdjni.so" \
    "${TD_ANDROID_BUILD}/tdlib/src/main/libs/${abi}/libtdjni.so"; do
    if [ -f "$candidate" ]; then
      copy_file_safe "$candidate" "$dest_so"
      copied=1
      break
    fi
  done

  # Fallback search inside WORK_DIR if not found in standard output path
  if [ "$copied" = "0" ]; then
    fallback_so="$(find "${WORK_DIR}" -type f -name "libtdjni.so" \( -path "*/${abi}/*" -o -path "*-${abi}-*" \) | head -n 1 || true)"
    if [ -n "$fallback_so" ] && [ -f "$fallback_so" ]; then
      copy_file_safe "$fallback_so" "$dest_so"
      copied=1
    fi
  fi

  if [ "$copied" = "0" ]; then
    echo "WARNING: libtdjni.so not found for ABI ${abi}"
  fi
done

echo "==> Installing org.drinkless.tdlib Java bindings..."
JAVA_PKG_DEST="${JAVA_DEST_DIR}/org/drinkless/tdlib"
mkdir -p "${JAVA_PKG_DEST}"

# Copy .java files from all TDLib Java output/template directories so both Client.java and TdApi.java are captured
java_dirs_checked=0
for java_dir in \
  "${WORK_DIR}/td/example/java/org/drinkless/tdlib" \
  "${TD_ANDROID_BUILD}/org/drinkless/tdlib" \
  "${TD_ANDROID_BUILD}/tdlib/src/main/java/org/drinkless/tdlib"; do
  if [ -d "$java_dir" ]; then
    for java_file in "$java_dir"/*.java; do
      if [ -f "$java_file" ]; then
        copy_file_safe "$java_file" "${JAVA_PKG_DEST}/$(basename "$java_file")"
        java_dirs_checked=1
      fi
    done
  fi
done

# Fallback search across WORK_DIR for any generated org/drinkless/tdlib/*.java
while IFS= read -r java_file; do
  if [ -f "$java_file" ]; then
    copy_file_safe "$java_file" "${JAVA_PKG_DEST}/$(basename "$java_file")"
    java_dirs_checked=1
  fi
done < <(find "${WORK_DIR}" -type f -path "*/org/drinkless/tdlib/*.java" 2>/dev/null || true)

if [ ! -f "${JNILIBS_DIR}/arm64-v8a/libtdjni.so" ]; then
  echo "ERROR: Missing arm64-v8a libtdjni.so after setup."
  find "${WORK_DIR}" -name "libtdjni.so" -type f || true
  exit 1
fi

if [ ! -f "${JAVA_PKG_DEST}/Client.java" ] || [ ! -f "${JAVA_PKG_DEST}/TdApi.java" ]; then
  echo "ERROR: Missing org.drinkless.tdlib Client.java or TdApi.java in ${JAVA_PKG_DEST}."
  find "${WORK_DIR}" -name "*.java" -path "*tdlib*" || true
  exit 1
fi

echo "==> Installed TDLib JNI binaries and org.drinkless.tdlib Java bindings successfully."

if [ "${CLEAN_TDLIB_WORKDIR}" = "1" ] && [ -d "${WORK_DIR}" ]; then
  rm -rf "${WORK_DIR}"
fi
