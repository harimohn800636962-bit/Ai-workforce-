# AI Workforce

**One Intelligence. Unlimited Possibilities.**

AI Workforce is a native **Android (Kotlin + Jetpack Compose)** AI Agent Operating System backed by **Cloud Firestore**, **Google Sign-In (Credential Manager)**, and **Firebase AI Logic (Gemini)**.

## Architecture & Modules
All 16 operating system consoles are implemented under `com.example.ui`:
1. Dashboard (`img_hero_nexus` command banner, live backend metrics, pending approval alerts)
2. AI Manager (objective decomposition, live streaming output, dependency & assumption tracking)
3. Agent Library & Agent Factory (search/filter, AI-generated definitions, independent live testing, cloning)
4. Agent Registry (dynamic CRUD for the 10 default specialized agents + custom agents, JSON export)
5. Agent Teams (6 default squads + custom team builder)
6. Task Manager (priorities, dependencies, run/retry/cancel/delete, manual task creation)
7. Communication Centre (structured append-only inter-agent message log)
8. Shared Memory (verified facts vs unverified assumptions separation, human verification toggle, export)
9. Workflow Automation (visual pipeline builder, manual run, pause/resume, mandatory approval steps)
10. Execution Monitor (live telemetry, agent latency/error counts, event timeline)
11. Approval Centre (immutable human approval/rejection gate — agents cannot self-approve)
12. Tools & Connectors (honest connection states; built-in zero-permission Android Document Picker)
13. Projects & Files (workspace organization + safe TXT/MD/CSV/JSON extraction via Android SAF)
14. Reports (compiled executive snapshots with Markdown & CSV export)
15. AI Providers (Firebase AI Logic live + configurable HTTPS proxy adapters for Sarvam AI, OpenAI, Anthropic, DeepSeek)
16. Settings (Google account info, sign out, App Check & SHA-1/SHA-256 diagnostics, debug-only phone token copy, CSV export)
17. **Universal App Connect Hub** (searchable catalog for Gmail, Google Drive, Google Calendar, GitHub, Slack, Notion, Custom MCP with official OAuth/API docs, live GitHub/HTTPS verification, discovered tool specs, native Email/Calendar draft intents)
18. **Token Manager** (Android Keystore AES-256-GCM local encrypted vault for proxy/connector/backend tokens without rebuilding the APK, masked display, confirmation before overwrite, 1-tap rollback backup)

## Security Safeguards
- **Zero hardcoded API keys:** Built-in Gemini orchestration uses Firebase AI Logic + App Check. External providers require user-supplied HTTPS proxy endpoints holding vendor master secrets server-side.
- **Per-user Firestore isolation:** All 13 collections are scoped under `/users/{userId}/...` with strict schema validation, size bounds, and immutable `createdAt`/`userId` enforcement (`firestore.rules`).
- **Terminal approval locking:** Approval records can only be created as `PENDING` and transition once to `APPROVED` or `REJECTED`.
- **Android Keystore Token Vault:** Local credentials in `SecureTokenVault` are AES-256-GCM encrypted, masked in UI, never written to Firestore or logs, and excluded from cloud backup (`backup_rules.xml` & `data_extraction_rules.xml`).
- **HTTPS-only networking & SSRF protection:** Enforced by `network_security_config.xml` and host checks blocking loopback/private/link-local addresses.
- **Variant-isolated App Check:** `firebase-appcheck-debug` uses `debugImplementation` (excluded from release APKs); release supports Play Integrity (`play_integrity`) and reCAPTCHA Enterprise (`recaptcha`).
- **Voice permissions:** Uses runtime `RECORD_AUDIO` permission with graceful denial handling and requires confirmation before external actions.

## Firebase, Token Manager & Build Guides
- **Firebase App Check (Debug on phone without PC):** Install the debug APK → **Settings → Copy Device Debug Token (No PC)** → Firebase Console (`gen-lang-client-0159801317`) → **App Check → Apps → `com.aistudio.aiworkforce.kqxrmv` → Manage debug tokens → Paste → Save** → tap **Force Refresh** in Settings.
- **Firebase App Check (Production / Play Integrity):** Enable Play Integrity API in Google Cloud Console, add your release keystore **SHA-256** in Firebase Console, and set `app_check_release_provider` to `play_integrity` in `app/src/main/res/values/strings.xml`.
- **Release APK via GitHub Actions:** Set repository variable `ENABLE_RELEASE_APK=true` and add secrets `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, and `RELEASE_KEY_PASSWORD` in GitHub Repo Settings. Never commit passwords or keystores.

## Environment Notes & Limitations
- This workspace builds a **native Android Kotlin/Compose APK/AAB**.
- Live server-side Gmail/Drive/Calendar/Slack/Notion actions require OAuth credentials on a user-hosted HTTPS backend proxy; zero-token Email Draft, Calendar Draft, and Document Picker actions work natively on Android.
- **GitHub REST API** verifies live (`GET https://api.github.com/user`) once a fine-grained PAT is saved in Token Manager.
- Pre-upgrade source backup was saved locally to `.backup/pre_upgrade_backup.tar.gz` (gitignored).

## Testing Summary
- **Firestore Security Rules (`firestore.test.js`):** Passed 5/5 tests against the local Firestore emulator.
- **Build Verification:** Verified via Gradle (`:app:assembleDebug` and `:app:compileReleaseKotlin`).
- **Device Testing:** Not executed in this container (no physical Android device or emulator/ADB available).

