# SubMail Vault (Android Scaffold)

Standalone Jetpack Compose Gmail client strictly for **subsidiary Gmail accounts**—zero Android system Google Account (`AccountManager`/Play Services), zero App Passwords, and zero background sync.

## Setup
1. In **Google Cloud Console**, create an **Android OAuth 2.0 Client ID** matching:
   - Package name: `com.submail.vault`
   - Your signing certificate SHA-1
2. Set the OAuth consent screen publishing status to **In Production** (unverified, up to 100 users) so refresh tokens do not expire every 7 days.
3. Add your client ID to `local.properties`:
   ```properties
   oauth.client.id=YOUR_CLIENT_ID.apps.googleusercontent.com
   ```
4. Open this folder in Android Studio and run `./gradlew assembleDebug` / `./gradlew testDebugUnitTest`.

See `docs/superpowers/plans/2026-12-30-submail-vault-mvp.md` for the full architecture and review checklist.
