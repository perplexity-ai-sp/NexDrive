# Security Policy

## Reporting a Vulnerability
If you discover a security vulnerability in NexDrive (such as credential leakage, path traversal, or insecure storage), please **do not open a public GitHub issue**. Report it privately via GitHub Security Advisories or contact the maintainers directly with reproduction details.

## Security Guarantees in NexDrive
- **Keystore Encryption:** User-provided `api_id` and `api_hash` are encrypted at rest using Android Keystore **AES-256-GCM** (`SecureCredentialStore`).
- **Diagnostic Redaction:** `DiagnosticLogger` automatically redacts phone numbers, verification codes, `api_hash`, and session tokens.
- **Collision-Safe File Operations:** Local copy/move operations never silently overwrite existing files.
- **Telegram Cloud Transparency:** Standard Telegram cloud messages (including Saved Messages and private channels) are encrypted in transit and on Telegram servers, **not** end-to-end encrypted by default. Sensitive documents should be encrypted client-side before upload.
