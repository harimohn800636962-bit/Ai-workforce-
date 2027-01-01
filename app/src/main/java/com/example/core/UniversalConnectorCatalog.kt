package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

data class DiscoveredToolSpec(
    val id: String,
    val name: String,
    val description: String,
    val requiresApproval: Boolean = false
)

data class UniversalAppSpec(
    val id: String,
    val connectorId: String,
    val name: String,
    val category: String,
    val authMethod: String,
    val officialDocsUrl: String,
    val oauthPortalUrl: String,
    val defaultApiBaseUrl: String,
    val requiredScopes: List<String>,
    val tokenVaultSlotId: String?,
    val manualSteps: String,
    val supportsNativeDraftAction: String? = null, // "EMAIL_DRAFT", "CALENDAR_DRAFT", "LOCAL_FILE"
    val supportsDirectApiProbe: Boolean = false,
    val discoveredTools: List<DiscoveredToolSpec>
)

data class DiscoveryResult(
    val spec: UniversalAppSpec,
    val connected: Boolean,
    val statusLabel: String,
    val message: String,
    val manualStepRequired: String? = null
)

object UniversalConnectorCatalog {

    val apps: List<UniversalAppSpec> = listOf(
        UniversalAppSpec(
            id = "gmail",
            connectorId = "conn_email",
            name = "Gmail",
            category = "Email & Messaging",
            authMethod = "Google OAuth 2.0 (or Android Draft Intent)",
            officialDocsUrl = "https://developers.google.com/workspace/gmail/api/guides",
            oauthPortalUrl = "https://console.cloud.google.com/apis/library/gmail.googleapis.com",
            defaultApiBaseUrl = "https://gmail.googleapis.com/gmail/v1",
            requiredScopes = listOf("gmail.readonly", "gmail.compose", "gmail.send"),
            tokenVaultSlotId = "gmail_oauth_proxy_token",
            manualSteps = "1) Enable Gmail API in Google Cloud Console & configure OAuth consent screen.\n2) Connect via your OAuth HTTPS backend proxy and save the session token in Token Manager.\n3) Zero-token Email Drafts work immediately via Android Mail.",
            supportsNativeDraftAction = "EMAIL_DRAFT",
            discoveredTools = listOf(
                DiscoveredToolSpec("gmail_read", "Read Accessible Emails", "Fetch recent accessible messages via authorized Gmail proxy.", false),
                DiscoveredToolSpec("gmail_search", "Search Emails", "Query inbox threads by sender, subject, or keyword.", false),
                DiscoveredToolSpec("gmail_draft", "Draft Email", "Compose a draft email using Android Mail (works offline/zero-token) or Gmail API.", false),
                DiscoveredToolSpec("gmail_send", "Send Email", "Deliver outbound email only after explicit human confirmation.", true),
                DiscoveredToolSpec("gmail_organize", "Organize Inbox Labels", "Apply labels/archive supported inbox items with approval.", true)
            )
        ),
        UniversalAppSpec(
            id = "google_drive",
            connectorId = "conn_file_picker",
            name = "Google Drive",
            category = "Cloud Storage & Docs",
            authMethod = "Google OAuth 2.0 (or Android SAF Picker)",
            officialDocsUrl = "https://developers.google.com/workspace/drive/api/guides/about-sdk",
            oauthPortalUrl = "https://console.cloud.google.com/apis/library/drive.googleapis.com",
            defaultApiBaseUrl = "https://www.googleapis.com/drive/v3",
            requiredScopes = listOf("drive.file", "drive.readonly"),
            tokenVaultSlotId = "drive_oauth_proxy_token",
            manualSteps = "1) Local Drive/device files already work right now via the zero-permission Android Document Picker.\n2) For background cloud search/sync, enable Drive API in Cloud Console and store your OAuth proxy token in Token Manager.",
            supportsNativeDraftAction = "LOCAL_FILE",
            discoveredTools = listOf(
                DiscoveredToolSpec("drive_pick_local", "Open Document Picker", "Pick TXT, MD, CSV, or JSON from device or Drive safely.", false),
                DiscoveredToolSpec("drive_search", "Search Cloud Files", "Search files via authorized Drive OAuth proxy.", false),
                DiscoveredToolSpec("drive_export", "Read Document Text", "Extract text into project context & shared memory.", false)
            )
        ),
        UniversalAppSpec(
            id = "google_calendar",
            connectorId = "conn_calendar",
            name = "Google Calendar",
            category = "Scheduling",
            authMethod = "Google OAuth 2.0 (or Android Calendar Intent)",
            officialDocsUrl = "https://developers.google.com/workspace/calendar/api/guides/overview",
            oauthPortalUrl = "https://console.cloud.google.com/apis/library/calendar-json.googleapis.com",
            defaultApiBaseUrl = "https://www.googleapis.com/calendar/v3",
            requiredScopes = listOf("calendar.events"),
            tokenVaultSlotId = "calendar_oauth_proxy_token",
            manualSteps = "1) Zero-token Calendar Event Drafts open directly in your device's Calendar app.\n2) For automated event listing/sync, enable Calendar API and save your OAuth proxy token in Token Manager.",
            supportsNativeDraftAction = "CALENDAR_DRAFT",
            discoveredTools = listOf(
                DiscoveredToolSpec("cal_draft", "Create Calendar Event Draft", "Open pre-filled event in Android Calendar app for confirmation.", false),
                DiscoveredToolSpec("cal_list", "List Upcoming Events", "Read schedule via authorized Calendar OAuth proxy.", false),
                DiscoveredToolSpec("cal_create", "Schedule Event via API", "Insert event remotely after human confirmation.", true)
            )
        ),
        UniversalAppSpec(
            id = "github",
            connectorId = "conn_github",
            name = "GitHub",
            category = "Developer & DevOps",
            authMethod = "Official GitHub REST API (Fine-Grained PAT / OAuth)",
            officialDocsUrl = "https://docs.github.com/en/rest",
            oauthPortalUrl = "https://github.com/settings/personal-access-tokens",
            defaultApiBaseUrl = "https://api.github.com",
            requiredScopes = listOf("repo (read/metadata)", "issues", "actions:read"),
            tokenVaultSlotId = "github_pat",
            manualSteps = "1) Tap 'Open Official Auth' to create a fine-grained GitHub token.\n2) Paste it into Token Manager -> GitHub Personal Access Token.\n3) Tap 'Verify Connection' — AI Workforce checks GET https://api.github.com/user live.",
            supportsDirectApiProbe = true,
            discoveredTools = listOf(
                DiscoveredToolSpec("gh_whoami", "Verify Account & Status", "Live GET /user check against official GitHub REST API.", false),
                DiscoveredToolSpec("gh_repos", "List Repositories", "Fetch accessible repository names & metadata.", false),
                DiscoveredToolSpec("gh_actions", "Check APK Build Status", "Inspect GitHub Actions workflow runs for builds.", false),
                DiscoveredToolSpec("gh_issue", "Draft / Create Issue", "Create repository issues after human confirmation.", true)
            )
        ),
        UniversalAppSpec(
            id = "slack",
            connectorId = "conn_web_search",
            name = "Slack",
            category = "Team Messaging",
            authMethod = "OAuth 2.0 Bot Token (Server-Side Proxy)",
            officialDocsUrl = "https://api.slack.com/docs",
            oauthPortalUrl = "https://api.slack.com/apps",
            defaultApiBaseUrl = "https://slack.com/api",
            requiredScopes = listOf("channels:read", "chat:write"),
            tokenVaultSlotId = "backend_auth_token",
            manualSteps = "Create a Slack app and route chat:write calls through your HTTPS backend proxy so bot tokens remain server-side.",
            discoveredTools = listOf(
                DiscoveredToolSpec("slack_list", "List Channels", "Discover approved workspace channels.", false),
                DiscoveredToolSpec("slack_post", "Post Message", "Send team update only after human confirmation.", true)
            )
        ),
        UniversalAppSpec(
            id = "notion",
            connectorId = "conn_mcp",
            name = "Notion",
            category = "Knowledge & Docs",
            authMethod = "OAuth 2.0 / Integration Proxy",
            officialDocsUrl = "https://developers.notion.com/docs/getting-started",
            oauthPortalUrl = "https://www.notion.so/profile/integrations",
            defaultApiBaseUrl = "https://api.notion.com/v1",
            requiredScopes = listOf("read_content", "update_content"),
            tokenVaultSlotId = "backend_auth_token",
            manualSteps = "Create an internal Notion integration and connect it via your HTTPS proxy endpoint.",
            discoveredTools = listOf(
                DiscoveredToolSpec("notion_search", "Search Pages", "Query authorized Notion workspace pages.", false),
                DiscoveredToolSpec("notion_append", "Append Notes", "Write drafted notes after human approval.", true)
            )
        ),
        UniversalAppSpec(
            id = "custom_mcp",
            connectorId = "conn_mcp",
            name = "Custom MCP Server",
            category = "Extensible Tools",
            authMethod = "HTTPS Bearer Auth (Model Context Protocol)",
            officialDocsUrl = "https://modelcontextprotocol.io/docs",
            oauthPortalUrl = "https://modelcontextprotocol.io/docs",
            defaultApiBaseUrl = "",
            requiredScopes = listOf("tools:list", "tools:call"),
            tokenVaultSlotId = "custom_mcp_token",
            manualSteps = "Enter your HTTPS MCP server URL in Tools & Connectors and save its bearer token in Token Manager.",
            discoveredTools = listOf(
                DiscoveredToolSpec("mcp_discover", "Discover Server Tools", "Validate HTTPS MCP gateway reachability.", false),
                DiscoveredToolSpec("mcp_invoke", "Invoke Approved Tool", "Run external tool actions with human approval.", true)
            )
        )
    )

    fun search(query: String): List<UniversalAppSpec> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return apps
        return apps.filter {
            q in it.name.lowercase() ||
                q in it.category.lowercase() ||
                q in it.authMethod.lowercase() ||
                it.discoveredTools.any { t -> q in t.name.lowercase() }
        }
    }

    fun findById(id: String): UniversalAppSpec? =
        apps.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
}

/**
 * Real HTTPS verification engine for Universal App Connect Hub.
 * - Never fakes a connected status.
 * - Enforces HTTPS-only and blocks private/loopback/metadata hosts.
 */
object AutoApiDiscoveryEngine {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }

    private fun validateHttpsEndpoint(rawUrl: String) {
        val uri = URI(rawUrl.trim())
        require(uri.scheme.equals("https", ignoreCase = true)) { "Only HTTPS endpoints are permitted." }
        val host = uri.host ?: throw IllegalArgumentException("Invalid endpoint host.")
        val lower = host.lowercase()
        require(lower != "localhost" && lower != "127.0.0.1" && lower != "::1" && lower != "169.254.169.254") {
            "Private or loopback hosts are blocked for security."
        }
        try {
            val addr = InetAddress.getByName(host)
            require(!addr.isLoopbackAddress && !addr.isSiteLocalAddress && !addr.isLinkLocalAddress && !addr.isAnyLocalAddress) {
                "Private network addresses are blocked for security."
            }
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (_: Exception) {
            // Network error handled by OkHttp call
        }
    }

    suspend fun verifyConnection(
        spec: UniversalAppSpec,
        vault: SecureTokenVault,
        proxyEndpointUrl: String = ""
    ): DiscoveryResult {
        // 1. Native Android Document Picker is always available with zero OAuth
        if (spec.id == "google_drive" && proxyEndpointUrl.isBlank() && !vault.hasToken(spec.tokenVaultSlotId.orEmpty())) {
            return DiscoveryResult(
                spec = spec,
                connected = true,
                statusLabel = "LOCAL READY",
                message = "Android zero-permission document picker is active (pick from device or Drive app). Cloud Drive API search requires an OAuth proxy token.",
                manualStepRequired = spec.manualSteps
            )
        }

        // 2. Direct live check for GitHub official REST API when user provides a PAT in Token Manager
        if (spec.id == "github") {
            val token = vault.getToken("github_pat")
            if (token.isNullOrBlank()) {
                return DiscoveryResult(
                    spec = spec,
                    connected = false,
                    statusLabel = "TOKEN REQUIRED",
                    message = "No GitHub token saved in Token Manager yet.",
                    manualStepRequired = spec.manualSteps
                )
            }
            return withContext(Dispatchers.IO) {
                try {
                    val req = Request.Builder()
                        .url("https://api.github.com/user")
                        .header("Authorization", "Bearer $token")
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "AI-Workforce-Android")
                        .get()
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val login = try {
                                JSONObject(resp.body?.string().orEmpty()).optString("login", "GitHub User")
                            } catch (_: Exception) { "GitHub User" }
                            DiscoveryResult(
                                spec = spec,
                                connected = true,
                                statusLabel = "CONNECTED",
                                message = "Verified live with GitHub REST API as @$login. ${spec.discoveredTools.size} tools ready."
                            )
                        } else {
                            DiscoveryResult(
                                spec = spec,
                                connected = false,
                                statusLabel = "ERROR (HTTP ${resp.code})",
                                message = "GitHub rejected the request (HTTP ${resp.code}). Check token scopes or expiration in Token Manager.",
                                manualStepRequired = spec.manualSteps
                            )
                        }
                    }
                } catch (e: Exception) {
                    DiscoveryResult(
                        spec = spec,
                        connected = false,
                        statusLabel = "NETWORK ERROR",
                        message = "Unable to reach api.github.com: ${e.localizedMessage ?: "check internet"}."
                    )
                }
            }
        }

        // 3. Proxy-backed connectors (Gmail, Calendar, Slack, Notion, Custom MCP)
        val hasToken = spec.tokenVaultSlotId != null && vault.hasToken(spec.tokenVaultSlotId)
        val cleanProxy = proxyEndpointUrl.trim()
        if (cleanProxy.isNotBlank()) {
            return withContext(Dispatchers.IO) {
                try {
                    validateHttpsEndpoint(cleanProxy)
                    val reqBuilder = Request.Builder().url(cleanProxy).get()
                    spec.tokenVaultSlotId?.let { slot ->
                        vault.getToken(slot)?.let { tok -> reqBuilder.header("Authorization", "Bearer $tok") }
                    }
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        if (resp.isSuccessful) {
                            DiscoveryResult(
                                spec = spec,
                                connected = true,
                                statusLabel = "CONNECTED",
                                message = "HTTPS proxy verified (HTTP ${resp.code}). ${spec.discoveredTools.size} tools discovered."
                            )
                        } else {
                            DiscoveryResult(
                                spec = spec,
                                connected = false,
                                statusLabel = "ERROR (HTTP ${resp.code})",
                                message = "Proxy returned HTTP ${resp.code}. Verify server auth and token in Token Manager.",
                                manualStepRequired = spec.manualSteps
                            )
                        }
                    }
                } catch (e: Exception) {
                    DiscoveryResult(
                        spec = spec,
                        connected = false,
                        statusLabel = "CONFIG ERROR",
                        message = e.localizedMessage ?: "Invalid or unreachable HTTPS proxy URL.",
                        manualStepRequired = spec.manualSteps
                    )
                }
            }
        }

        // Honest fallback for zero-token native draft capabilities
        return if (spec.supportsNativeDraftAction != null) {
            DiscoveryResult(
                spec = spec,
                connected = false,
                statusLabel = "DRAFT MODE ONLY",
                message = "Native Android draft action is ready with zero tokens. Full API sync requires ${if (hasToken) "your HTTPS proxy URL" else "OAuth proxy token + HTTPS endpoint"}.",
                manualStepRequired = spec.manualSteps
            )
        } else {
            DiscoveryResult(
                spec = spec,
                connected = false,
                statusLabel = if (hasToken) "PROXY URL NEEDED" else "NOT CONFIGURED",
                message = "Save your HTTPS proxy endpoint in Tools & Connectors and token in Token Manager to enable live ${spec.name} calls.",
                manualStepRequired = spec.manualSteps
            )
        }
    }

    /** Opens an official https:// documentation or OAuth setup page safely in the system browser. */
    fun openOfficialUrl(context: Context, rawUrl: String): Boolean = try {
        val uri = Uri.parse(rawUrl)
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            false
        } else {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }
    } catch (_: Exception) {
        false
    }

    /** Opens the user's email app with a pre-filled draft (never sends silently). */
    fun openEmailDraft(context: Context, to: String, subject: String, body: String): Boolean = try {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            if (to.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(to.trim()))
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject.trim())
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    /** Opens the device Calendar app with a pre-filled event draft (zero permissions required). */
    fun openCalendarEventDraft(context: Context, title: String, description: String, location: String): Boolean = try {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.trim())
            if (description.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, description.trim())
            if (location.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, location.trim())
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}
