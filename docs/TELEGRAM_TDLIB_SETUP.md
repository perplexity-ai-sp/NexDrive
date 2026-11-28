# Telegram TDLib Native Setup Guide

NexDrive compiles and runs cleanly out of the box using `:telegram:tdlib`'s safe runtime boundary (`DefaultTdLibClientBoundary`). To enable **live Telegram login (Send code → OTP → 2FA), uploads, and downloads** in the APK:

## Option A: Automated GitHub Actions Build (Recommended)
1. Create your Telegram app at [https://my.telegram.org](https://my.telegram.org) (**API development tools**) to get `api_id` and `api_hash`.
2. In your GitHub repository go to **Settings → Secrets and variables → Actions** and add:
   - `TELEGRAM_API_ID`
   - `TELEGRAM_API_HASH`
3. Open **Actions → Android CI & Downloadable APK → Run workflow**, check **`build_tdlib` = `true`**, and run the workflow.
   - The first run compiles OpenSSL + official `libtdjni.so` + `org.drinkless.tdlib` (~25–40 minutes) and caches them under `tdlib-android-prebuilt-v1`.
   - Future runs automatically restore the cached TDLib binaries in seconds.
4. Download **`nexdrive-debug-apk`** from workflow **Artifacts**, unzip **`NexDrive-debug.apk`**, and install it. Users can then tap **Connect Telegram → Enter phone number → Send code** directly!

## Option B: Local Build Setup Script
Run the helper script from the repository root (requires Android NDK, CMake, `gperf`, `php-cli`, and `git`):
```bash
export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/27.0.12077973"
AUTO_BUILD_TDLIB=1 bash scripts/setup_tdlib_android.sh
```

## Layout Verification
Compiled shared libraries belong in:
```text
app/src/main/jniLibs/
├── arm64-v8a/libtdjni.so
├── armeabi-v7a/libtdjni.so
└── x86_64/libtdjni.so
```
Generated `org/drinkless/tdlib/Client.java` and `org/drinkless/tdlib/TdApi.java` belong under:
```text
telegram/tdlib/src/main/java/org/drinkless/tdlib/
```

## Storage Model Transparency
Telegram stores messages rather than a POSIX filesystem. NexDrive maps your Telegram **Saved Messages** or a **Private Cloud Channel** into structured `CloudFolderEntity` + `CloudFileEntity` records inside Room, embedding a lightweight JSON metadata header inside file captions.
