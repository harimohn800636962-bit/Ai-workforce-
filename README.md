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
16. Settings (Google account info, sign out, CSV backup export, safeguards overview)

## Security Safeguards
- **Zero hardcoded API keys:** Built-in Gemini orchestration uses Firebase AI Logic + App Check. External providers (Sarvam AI, OpenAI, Anthropic, DeepSeek) require a user-hosted HTTPS proxy endpoint holding credentials server-side.
- **Per-user Firestore isolation:** All 13 collections are scoped under `/users/{userId}/...` with strict schema validation, size bounds, and immutable `createdAt`/`userId` enforcement (`firestore.rules`).
- **Terminal approval locking:** Approval records can only be created as `PENDING` and transition once to `APPROVED` or `REJECTED`.
- **SSRF protection:** External provider proxy testing enforces `https://` and blocks loopback/private/link-local addresses.
- **Safe file uploads:** Uses Android's zero-permission Storage Access Framework with MIME and size validation (5 MB max).

## Environment Notes & Limitations
- This workspace builds a **native Android Kotlin/Compose APK/AAB** (not Capacitor/Node.js/PostgreSQL).
- Release APK/AAB and ZIP source exports can be generated directly from AI Studio's export menu.
- Scheduled background workflow triggers, email delivery, calendar sync, and Sarvam AI/OpenAI/Anthropic/DeepSeek execution require deploying your own HTTPS backend proxy with provider API keys stored server-side.

## Testing Summary
- **Firestore Security Rules (`firestore.test.js`):** Passed 5/5 tests against the local Firestore emulator (unauthenticated denial, cross-user isolation, agent schema & ghost-field rejection, approval terminal-state locking, append-only messages/events).
