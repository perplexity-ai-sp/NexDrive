# NexDrive

**Your Files. Your Cloud. Your Control.**

NexDrive is an open-source, privacy-first native Android application built with **Kotlin**, **Jetpack Compose**, and **Material 3** that combines a scoped-storage local file manager with a Telegram TDLib-powered personal cloud drive.

> Supports **English** and **বাংলা (Bengali)** with live in-app switching, Light / Dark / System themes, and optional Material You dynamic colors.

---

## Download & Test the App on Android (GitHub)

You do **not** need Android Studio just to install and test NexDrive:

### Option 1: Download Pre-Built APK from GitHub Releases / Actions
1. **GitHub Actions (Every Commit or Manual Trigger):**
   - Push this project to your GitHub repository (using AI Studio's **Push to GitHub** or **Export ZIP**).
   - Open the **Actions** tab in your GitHub repository and select the latest green **Android CI & Downloadable APK** workflow run (you can also click **Run workflow** manually).
   - Scroll down to **Artifacts** and download **`nexdrive-debug-apk`**.
   - Unzip the downloaded archive to extract **`NexDrive-debug.apk`** and install it on any Android device (Android 7.0+ / recommended Android 8.0+).
2. **GitHub Releases (Tagged Versions):**
   - Push a version tag (e.g. `git tag v1.0.0 && git push origin v1.0.0`), then open the **Releases** page and download **`NexDrive-debug.apk`** directly to your phone.

> **বাংলা গাইড (GitHub Actions থেকে অ্যাপ ডাউনলোড ও টেস্ট):**
> প্রথমে AI Studio থেকে কোডটি আপনার GitHub রিপোজিটরিতে Push করুন। এরপর GitHub-এর **Actions** ট্যাবে গিয়ে **Android CI & Downloadable APK** ওয়ার্কফ্লো রানটি খুলুন, নিচে **Artifacts** সেকশন থেকে **`nexdrive-debug-apk`** ডাউনলোড ও Unzip করলে **`NexDrive-debug.apk`** পাবেন—এটি ফোনে ইনস্টল করে সরাসরি টেস্ট করতে পারবেন।

---

## Key Features

- **Home Dashboard:** Real device storage (`StatFs`), quick categories, recent files, favorites, and Telegram Cloud summary.
- **Scoped-Storage Local File Manager (`Files`):**
  - NexDrive Workspace + Android Storage Access Framework (`OpenDocumentTree`) for internal folders, SD cards, and USB OTG.
  - Zero-permission media import via Android Photo Picker (`PickVisualMedia`).
  - Create folders/files, Rename, Copy, Move (collision-safe), Delete (with **Local Recycle Bin** recovery), Multi-select bulk actions, ZIP compression, Upload to Cloud, `.nxenc` Encryption/Decryption, SHA-256 verification, Sorting, Grid/List toggle, and File Sharing via `FileProvider`.
- **Telegram Cloud Integration (`Cloud` & `:telegram:tdlib`):**
  - 1-click **"Connect Telegram"** onboarding flow leading to Phone → Code → 2FA authentication.
  - Android Keystore AES-256-GCM encrypted credential store for `api_id` and `api_hash` + `BuildConfig` fallback.
  - Logical Drive switching (`Saved Messages Index` & `Private Cloud Channel`), nested custom-colored/icon cloud folders, sync state monitoring, and transfer queue controls (Progress bar, Pause/Resume/Retry/Cancel).
  - **Honest Behavior:** Never fabricates Telegram sessions, chats, or cloud files when native `libtdjni.so` is not packaged.
- **Enhanced Search & In-App Preview (`Search`):** Scope, Category, Size, and Sort filters plus built-in Image Lightbox and 64 KB UTF-8 Text/Code Previewer.
- **Storage Tools, Automatic Backup & Security Vault (`Tools` & `Settings`):**
  - Large Files Finder, 2-pass SHA-256 Duplicate Finder, Empty Folders Scanner, ZIP Archive Manager, Smart Gallery, App Cache Cleaner, and Recycle Bin.
  - Opt-in Wi-Fi / Charging **Automatic Backup** using Android `JobScheduler`.
  - **NexDrive App Lock** (PBKDF2 PIN + native `BiometricPrompt`) and client-side **AES-256-GCM File Vault (`.nxenc`)**.

---

## Building Locally

### Prerequisites
- JDK 17+
- Android SDK (compileSdk 36)
- Gradle 9.3.1 (`gradle` CLI installed or via IDE)

### Build Debug APK
```bash
# Copy environment template (optional if entering Telegram credentials inside the app)
cp .env.example .env

# Generate a local debug keystore if one doesn't exist
keytool -genkeypair -v -keystore debug.keystore \
  -storepass android -alias androiddebugkey -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"

# Run unit tests
gradle :app:testDebugUnitTest --tests "com.example.NexDriveUnitTests" --tests "com.example.Phase2UnitTest" --tests "com.example.Phase3CloudUnitTest" --tests "com.example.Phase4To7UnitTest" :telegram:tdlib:testDebugUnitTest

# Build installable APK
gradle :app:assembleDebug
```
The output APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

---

## Optional: Enabling Live Telegram TDLib Sessions

Because TDLib is a native C++ library (`libtdjni.so`), NexDrive separates it cleanly inside `:telegram:tdlib`:
1. Obtain or build `libtdjni.so` and `org.drinkless.tdlib` Java bindings using [`scripts/setup_tdlib_android.sh`](scripts/setup_tdlib_android.sh) (see [docs/TELEGRAM_TDLIB_SETUP.md](docs/TELEGRAM_TDLIB_SETUP.md)).
2. Create an app at [my.telegram.org](https://my.telegram.org) to obtain your own `TELEGRAM_API_ID` and `TELEGRAM_API_HASH`.
3. Either enter them securely inside the **Cloud → API Credentials** screen or set them in `.env` (never commit `.env`).

---

## Documentation
- [Architecture Overview](docs/ARCHITECTURE.md)
- [Telegram TDLib Native Setup](docs/TELEGRAM_TDLIB_SETUP.md)
- [Privacy & Storage Transparency](docs/PRIVACY.md)
- [Security Policy](SECURITY.md)
- [Contributing Guidelines](CONTRIBUTING.md)

## License
Licensed under the [Apache License 2.0](LICENSE).
