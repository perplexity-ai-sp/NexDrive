# Telegram TDLib Native Setup Guide

NexDrive compiles and runs cleanly out of the box using `:telegram:tdlib`'s safe runtime boundary (`DefaultTdLibClientBoundary`). To enable **live Telegram login, uploads, and downloads**, package the official TDLib Android JNI native binaries (`libtdjni.so`) and Java bindings (`org.drinkless.tdlib`).

## 1. Automated Setup Script
Run the helper script from the repository root (requires Android NDK, CMake, OpenSSL/zlib cross-compile toolchain, and `git`):
```bash
bash scripts/setup_tdlib_android.sh
```

## 2. Manual Layout Verification
Place compiled shared libraries in:
```text
app/src/main/jniLibs/
├── arm64-v8a/libtdjni.so
├── armeabi-v7a/libtdjni.so
└── x86_64/libtdjni.so
```
Place generated `org/drinkless/tdlib/Client.java` and `org/drinkless/tdlib/TdApi.java` under:
```text
telegram/tdlib/src/main/java/org/drinkless/tdlib/
```

## 3. Obtain Telegram API Credentials
1. Visit [https://my.telegram.org](https://my.telegram.org) and open **API development tools**.
2. Copy your numeric `api_id` and 32-character `api_hash`.
3. Either enter them in **NexDrive → Cloud → API Credentials** (stored in Android Keystore AES-256-GCM) or place them in a local `.env` file (`TELEGRAM_API_ID=...`, `TELEGRAM_API_HASH=...`).

## 4. Storage Model Transparency
Telegram stores messages rather than a POSIX filesystem. NexDrive maps your Telegram **Saved Messages** or a **Private Cloud Channel** into structured `CloudFolderEntity` + `CloudFileEntity` records inside Room, embedding a lightweight JSON metadata header inside file captions.
