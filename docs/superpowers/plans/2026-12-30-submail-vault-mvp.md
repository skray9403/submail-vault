# SubMail Vault Implementation Plan

**Goal:** Build a standalone, zero-background-sync Android email client strictly for subsidiary Gmail accounts using an On-Demand StrongBox Vault and Warm Obsidian & Slate M3E UI.

**Architecture:** 100% Kotlin + Jetpack Compose app with `INTERNET` and `ACCESS_NETWORK_STATE` permissions only. OAuth 2.0 + PKCE (S256) runs through `androidx.browser` `AuthTabIntent` (ephemeral when supported) with no system Google Account or Play Services dependency. A pre-created StrongBox `AES-256-GCM` master key (with graceful TEE fallback) wraps Google Tink `StreamingAead` inside Jetpack DataStore to protect per-account tokens and the SQLCipher Room passphrase.

**Tech Stack:** Kotlin 2.1+, Jetpack Compose + Material 3 Expressive, `androidx.browser:browser:1.10.0`, Google Tink (`tink-android`), Jetpack DataStore, Room + `net.zetetic:sqlcipher-android`, Ktor Client (`okhttp`) + `kotlinx.serialization`, Jsoup, `androidx.webkit:webkit`, `androidx.biometric:biometric`.

**Spec:** Locked-in architecture & design decisions from 2026-12-29 / 2026-12-30.

**Global Constraints:**
- Zero Google Play Services, zero `AccountManager`, zero App Passwords, zero `WorkManager` / background services.
- `android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, `FLAG_SECURE` enabled.
- Strictly separated per-account inbox (no cross-account thread mixing).
- Full-width edge-to-edge connected bottom navigation bar (4 tabs: Inbox, Labels, Accounts, Vault) — never a floating pill dock.
- Distinct per-case spring motion specs respecting system animator scale.

**Review Focus:**
1. StrongBox key generation throwing `ProviderException` (not just `StrongBoxUnavailableException`) on OEM KeyMint 4.0 devices → covered by fallback in Task 1.
2. PKCE `state` mismatch or intercepted redirect URI → covered by `PkceAuthHelperTest` in Task 2.
3. Single-pass Jsoup HTML sanitization preventing re-parse injection (`GHSA-mqp8-wh9h-jmjc` class) and stripping `<script>`/`<iframe>`/remote images → covered by `EmailHtmlSanitizerTest` in Task 4.
4. Concurrent expired-token API calls triggering multiple refreshes → prevented by per-account `Mutex` in `GmailApiClient` (Task 3).
5. Cross-account leak when switching subsidiary accounts → prevented by `accountId`-keyed Room queries and atomic switcher state (Task 5).
