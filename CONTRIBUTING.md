# Contributing to NexDrive

Thank you for helping improve NexDrive!

## Code & Architecture Standards
1. **Clean Architecture + MVVM**: Keep UI composables stateless where possible, place business logic in `domain` / `data`, and expose `StateFlow` from `ViewModel`.
2. **Play-Compliant Storage**: Never request `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `READ_MEDIA_*`, or `MANAGE_EXTERNAL_STORAGE`. Use Android Storage Access Framework (`OpenDocumentTree`), `PickVisualMedia`, and `FileProvider`.
3. **Bilingual Parity (English + Bengali)**: Every user-facing string added to `app/src/main/res/values/strings.xml` MUST have a corresponding translation in `app/src/main/res/values-bn/strings.xml`.
4. **Honest Telegram Boundary**: Do not fabricate Telegram login states, fake cloud folders/files, or fake upload progress inside `:telegram:tdlib` or `:app`.
5. **No Hardcoded Secrets**: Never commit `.env`, `*.jks`, `*.keystore`, `api_id`, `api_hash`, or tokens.

## Submitting Changes
1. Fork the repository and create a feature branch (`git checkout -b feat/my-feature`).
2. Run local unit tests before opening a Pull Request:
   ```bash
   gradle :app:testDebugUnitTest --tests "com.example.NexDriveUnitTests" --tests "com.example.Phase2UnitTest" --tests "com.example.Phase3CloudUnitTest" :telegram:tdlib:testDebugUnitTest
   ```
3. Ensure `gradle :app:assembleDebug` succeeds cleanly.
4. Open a Pull Request describing your changes and testing steps.
