# NexDrive Architecture

NexDrive follows **Clean Architecture + MVVM** split across two Gradle modules:

## Modules
- `:app` — Jetpack Compose UI, ViewModels, Domain interfaces/models, Room database, DataStore preferences, Keystore security, and SAF storage engine.
- `:telegram:tdlib` — Isolated integration boundary (`TdLibClientBoundary`, `TdLibNativeLoader`, `TdLibJniDispatcher`) communicating via reflection with official `org.drinkless.tdlib` & `libtdjni.so` when packaged.

## Package Structure (`:app`)
- `core/database`: 12 Room entities (`LocalFileEntity`, `CloudFileEntity`, `CloudFolderEntity`, `FavoriteEntity`, `RecentFileEntity`, `TransferTaskEntity`, `BackupConfigurationEntity`, `BackupHistoryEntity`, `SearchHistoryEntity`, `FileMetadataEntity`, `TrashItemEntity`, `SyncStateEntity`) & DAOs.
- `core/storage`: `DeviceStorageInspector` (`StatFs`) and `SafStorageScanner` (`DocumentFile` + workspace filesystem + trash recovery).
- `core/security`: `SecureCredentialStore` (Android Keystore AES-256-GCM + `BuildConfig` fallback).
- `core/designsystem`: Reusable Material 3 cards, headers, empty/error states, floating navigation shell.
- `domain`: Repository contracts & immutable UI/domain models.
- `data`: `StorageRepositoryImpl`, `CloudRepositoryImpl`, `PreferencesRepositoryImpl`, `SearchRepositoryImpl`.
- `feature/*`: `home`, `files`, `cloud`, `search`, `tools`, `settings`, `navigation`.
