package com.example.core

import android.content.Context
import android.util.Log
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema

private const val ROUTER_TAG = "WorkforceToolRouter"

enum class SpatialMode(val label: String, val sectionKey: String) {
    VOICE_LIVE("Voice Live", "dashboard"),
    APPS_HUB("Apps & Hub", "connected_apps"),
    AUTOMATION("Automation", "tasks"),
    PERMISSIONS("Permissions", "permissions")
}

data class ManagedAppCardState(
    val id: String,
    val name: String,
    val subtitle: String,
    val connected: Boolean,
    val scopes: List<String>,
    val connectorKeyword: String
)

data class PendingSafetyApproval(
    val id: String,
    val toolName: String,
    val title: String,
    val description: String,
    val impactLabel: String,
    val onApprove: () -> Unit,
    val onCancel: () -> Unit
)

/**
 * Mirror of `useConnectorHub` — exposes clean, zero-secret managed app cards.
 * TODO: Wire each card's one-tap OAuth consent action to your backend OAuth broker endpoint
 * so tokens never live inside the client UI.
 */
object ManagedConnectorCatalog {
    val defaultApps: List<ManagedAppCardState> = listOf(
        ManagedAppCardState(
            id = "mail",
            name = "Mail",
            subtitle = "Read, summarize & draft emails",
            connected = false,
            scopes = listOf("Read inbox summaries", "Draft replies", "Ask before sending"),
            connectorKeyword = "Gmail"
        ),
        ManagedAppCardState(
            id = "calendar",
            name = "Calendar",
            subtitle = "Schedules, events & reminders",
            connected = false,
            scopes = listOf("View upcoming events", "Draft new invites", "Check conflicts"),
            connectorKeyword = "Calendar"
        ),
        ManagedAppCardState(
            id = "calls",
            name = "Calls",
            subtitle = "Dialer intents & call briefings",
            connected = true,
            scopes = listOf("Open Dialer for review", "Voice briefing audio"),
            connectorKeyword = "Calls"
        ),
        ManagedAppCardState(
            id = "workspace",
            name = "Workspace",
            subtitle = "Docs, Drive, GitHub & files",
            connected = false,
            scopes = listOf("Browse project files", "Attach local documents", "Sync repos"),
            connectorKeyword = "Drive"
        ),
        ManagedAppCardState(
            id = "phone_os",
            name = "Phone OS",
            subtitle = "Apps, alarms, share & settings",
            connected = true,
            scopes = listOf("Launch installed apps", "System intents", "Optional accessibility"),
            connectorKeyword = "Phone"
        )
    )
}

/**
 * All 9 Gemini Function Calling declarations + central safety-gated router.
 * Mirrors `useToolRouter` cleanly in Kotlin.
 */
object WorkforceToolRouter {

    fun functionDeclarations(): List<FunctionDeclaration> = listOf(
        FunctionDeclaration(
            name = "navigateScreen",
            description = "Switch the active AI Workforce OS workspace view.",
            parameters = mapOf(
                "section" to Schema.enumeration(
                    listOf("dashboard", "connected_apps", "tasks", "permissions", "logs"),
                    description = "Target OS section"
                )
            )
        ),
        FunctionDeclaration(
            name = "triggerBackgroundTask",
            description = "Queue an async workforce or phone automation background job.",
            parameters = mapOf(
                "taskName" to Schema.string(description = "Concise job name"),
                "params" to Schema.string(description = "Goal or task parameters")
            )
        ),
        FunctionDeclaration(
            name = "toggleAppConnection",
            description = "Request one-tap connect, manage, or disconnect for a managed app connector.",
            parameters = mapOf(
                "appId" to Schema.enumeration(
                    listOf("mail", "calendar", "calls", "workspace", "phone_os"),
                    description = "Connector ID"
                ),
                "action" to Schema.enumeration(
                    listOf("connect", "manage", "disconnect"),
                    description = "Requested connection action"
                )
            )
        ),
        FunctionDeclaration(
            name = "runAppAction",
            description = "Run an action through a connected app's managed backend layer.",
            parameters = mapOf(
                "appId" to Schema.enumeration(listOf("mail", "calendar", "calls", "workspace", "phone_os")),
                "actionName" to Schema.string(description = "Action verb such as draft_email or create_event"),
                "payload" to Schema.string(description = "Structured details for the action"),
                "requiresConfirmation" to Schema.boolean(description = "True for sending, deleting, calling, or external changes")
            )
        ),
        FunctionDeclaration(
            name = "openApp",
            description = "Launch an installed Android app via package name.",
            parameters = mapOf(
                "packageName" to Schema.string(description = "Android package name, e.g. com.android.settings")
            )
        ),
        FunctionDeclaration(
            name = "tapScreenElement",
            description = "Tap a visible screen element via Android AccessibilityService.",
            parameters = mapOf(
                "targetText" to Schema.string(description = "Visible label text to tap")
            )
        ),
        FunctionDeclaration(
            name = "typeText",
            description = "Type text into the currently focused field on the phone.",
            parameters = mapOf(
                "text" to Schema.string(description = "Text to input")
            )
        ),
        FunctionDeclaration(
            name = "systemIntent",
            description = "Execute a safe Android system intent.",
            parameters = mapOf(
                "actionType" to Schema.enumeration(listOf("open_settings", "set_alarm", "dial_number", "share_text")),
                "params" to Schema.string(description = "Value such as phone number, HH:MM alarm time, or text to share")
            )
        ),
        FunctionDeclaration(
            name = "readNotifications",
            description = "Read recent phone notifications via the Notification Listener bridge.",
            parameters = mapOf(
                "limit" to Schema.integer(description = "Maximum number of notifications to return (1-20)")
            )
        )
    )

    interface ToolCallbacks {
        fun onNavigate(mode: SpatialMode)
        fun onOpenLogs()
        fun onTriggerBackgroundTask(taskName: String, params: String)
        fun onToggleConnector(appId: String, action: String)
        fun onRequestApproval(approval: PendingSafetyApproval)
        fun onOpenEmailDraft(body: String)
        fun onOpenCalendarDraft(title: String)
        fun onLog(message: String)
    }

    fun dispatchToolCall(
        context: Context,
        toolName: String,
        args: Map<String, String>,
        callbacks: ToolCallbacks
    ): String {
        Log.d(ROUTER_TAG, "Dispatching tool=$toolName keys=${args.keys}")
        return when (toolName) {
            "navigateScreen" -> {
                when (args["section"]?.lowercase()) {
                    "connected_apps" -> callbacks.onNavigate(SpatialMode.APPS_HUB)
                    "tasks" -> callbacks.onNavigate(SpatialMode.AUTOMATION)
                    "permissions" -> callbacks.onNavigate(SpatialMode.PERMISSIONS)
                    "logs" -> callbacks.onOpenLogs()
                    else -> callbacks.onNavigate(SpatialMode.VOICE_LIVE)
                }
                "Navigated to ${args["section"] ?: "dashboard"}."
            }

            "triggerBackgroundTask" -> {
                val name = args["taskName"].orEmpty().ifBlank { "Background Automation" }
                val params = args["params"].orEmpty()
                callbacks.onTriggerBackgroundTask(name, params)
                "Queued background job: $name."
            }

            "toggleAppConnection" -> {
                val appId = args["appId"].orEmpty()
                val action = args["action"].orEmpty().ifBlank { "connect" }
                callbacks.onToggleConnector(appId, action)
                "Requested $action for $appId."
            }

            "runAppAction" -> {
                val appId = args["appId"].orEmpty()
                val actionName = args["actionName"].orEmpty()
                val payload = args["payload"].orEmpty()
                val needsConfirm = args["requiresConfirmation"]?.toBooleanStrictOrNull() ?: true
                val execute = {
                    when (appId) {
                        "mail" -> callbacks.onOpenEmailDraft(payload)
                        "calendar" -> callbacks.onOpenCalendarDraft(payload)
                        "calls" -> AndroidPhoneBridge.executeSystemIntent(context, "dial_number", mapOf("number" to payload))
                        else -> callbacks.onLog("Executed managed action '$actionName' on $appId.")
                    }
                    Unit
                }
                if (needsConfirm) {
                    callbacks.onRequestApproval(
                        PendingSafetyApproval(
                            id = "${toolName}_${System.currentTimeMillis()}",
                            toolName = toolName,
                            title = "Approve $appId Action",
                            description = "$actionName: ${payload.take(140).ifBlank { "External action" }}",
                            impactLabel = "High-impact action requires your confirmation",
                            onApprove = execute,
                            onCancel = { callbacks.onLog("Cancelled $actionName on $appId.") }
                        )
                    )
                    "Awaiting user approval for $actionName on $appId."
                } else {
                    execute()
                    "Executed $actionName on $appId."
                }
            }

            "openApp" -> {
                val res = AndroidPhoneBridge.openAppByPackage(context, args["packageName"].orEmpty())
                callbacks.onLog(res.message)
                res.message
            }

            "tapScreenElement" -> {
                val target = args["targetText"].orEmpty()
                callbacks.onRequestApproval(
                    PendingSafetyApproval(
                        id = "tap_${System.currentTimeMillis()}",
                        toolName = toolName,
                        title = "Tap Screen Element",
                        description = "Allow Accessibility Control to tap \"$target\"?",
                        impactLabel = "Phone UI automation",
                        onApprove = {
                            val res = AndroidPhoneBridge.tapScreenElement(target)
                            callbacks.onLog(res.message)
                        },
                        onCancel = { callbacks.onLog("Cancelled tap on \"$target\".") }
                    )
                )
                "Confirmation requested to tap \"$target\"."
            }

            "typeText" -> {
                val text = args["text"].orEmpty()
                val res = AndroidPhoneBridge.typeIntoFocusedField(text)
                callbacks.onLog(res.message)
                res.message
            }

            "systemIntent" -> {
                val type = args["actionType"].orEmpty()
                val raw = args["params"].orEmpty()
                val parsed = when (type.lowercase()) {
                    "dial_number" -> mapOf("number" to raw)
                    "share_text" -> mapOf("text" to raw)
                    "set_alarm" -> {
                        val parts = raw.split(":")
                        mapOf(
                            "hour" to (parts.getOrNull(0)?.filter(Char::isDigit) ?: "7"),
                            "minute" to (parts.getOrNull(1)?.filter(Char::isDigit) ?: "0")
                        )
                    }
                    else -> emptyMap()
                }
                if (type.equals("dial_number", true)) {
                    callbacks.onRequestApproval(
                        PendingSafetyApproval(
                            id = "dial_${System.currentTimeMillis()}",
                            toolName = toolName,
                            title = "Open Phone Dialer",
                            description = "Prepare dialer with number: ${raw.ifBlank { "(empty)" }}",
                            impactLabel = "Call intent (never auto-dials)",
                            onApprove = {
                                val res = AndroidPhoneBridge.executeSystemIntent(context, type, parsed)
                                callbacks.onLog(res.message)
                            },
                            onCancel = { callbacks.onLog("Cancelled dialer request.") }
                        )
                    )
                    "Awaiting confirmation to open dialer."
                } else {
                    val res = AndroidPhoneBridge.executeSystemIntent(context, type, parsed)
                    callbacks.onLog(res.message)
                    res.message
                }
            }

            "readNotifications" -> {
                val limit = args["limit"]?.toIntOrNull() ?: 5
                val res = AndroidPhoneBridge.readRecentNotifications(context, limit)
                callbacks.onLog(res.message)
                res.message
            }

            else -> "Unknown tool: $toolName"
        }
    }
}
