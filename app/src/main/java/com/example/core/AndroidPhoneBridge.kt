package com.example.core

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val BRIDGE_TAG = "AndroidPhoneBridge"

data class PhonePermissionSnapshot(
    val accessibilityEnabled: Boolean,
    val notificationListenerEnabled: Boolean,
    val notificationsAllowed: Boolean,
    val overlayAllowed: Boolean
)

data class CapturedPhoneNotification(
    val appName: String,
    val title: String,
    val text: String,
    val timestampMs: Long
)

data class BridgeExecutionResult(
    val succeeded: Boolean,
    val usedNativeBridge: Boolean,
    val message: String
)

/**
 * Runtime Phone OS Bridge (Android equivalent of `useAndroidBridge` / `window.AndroidBridge`).
 * - Executes real safe Android Intents (open installed apps, settings, alarm, dialer, share).
 * - Checks genuine Android OS permission states without mocking grants.
 * - Exposes clear // TODO: hooks for optional AccessibilityService & NotificationListenerService.
 */
object AndroidPhoneBridge {

    // Populated by an optional NotificationListenerService when enabled by the user.
    private val _recentNotifications = MutableStateFlow<List<CapturedPhoneNotification>>(emptyList())
    val recentNotifications: StateFlow<List<CapturedPhoneNotification>> = _recentNotifications.asStateFlow()

    // TODO: Bind your custom AccessibilityService subclass instance here inside onServiceConnected().
    // Example: AndroidPhoneBridge.attachAccessibilityController(this)
    @Volatile
    private var accessibilityController: AccessibilityActionHandler? = null

    interface AccessibilityActionHandler {
        fun tapElementByText(targetText: String): Boolean
        fun typeIntoFocusedField(text: String): Boolean
    }

    fun attachAccessibilityController(handler: AccessibilityActionHandler?) {
        accessibilityController = handler
    }

    fun recordIncomingNotification(notification: CapturedPhoneNotification) {
        val current = _recentNotifications.value.toMutableList()
        current.add(0, notification)
        _recentNotifications.value = current.take(25)
    }

    fun isNativeAccessibilityReady(): Boolean = accessibilityController != null

    fun inspectPermissions(context: Context): PhonePermissionSnapshot {
        val accessibility = isAccessibilityServiceEnabled(context)
        val notifListener = NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
        val notifAllowed = WorkforceNotifier.hasPermission(context)
        val overlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
        return PhonePermissionSnapshot(
            accessibilityEnabled = accessibility,
            notificationListenerEnabled = notifListener,
            notificationsAllowed = notifAllowed,
            overlayAllowed = overlay
        )
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        return try {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabled)
            while (splitter.hasNext()) {
                val component = splitter.next()
                if (component.startsWith("${context.packageName}/", ignoreCase = true)) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    fun openAccessibilitySettings(context: Context): Boolean = launchSettingsIntent(
        context,
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    )

    fun openNotificationListenerSettings(context: Context): Boolean = launchSettingsIntent(
        context,
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    )

    fun openOverlaySettings(context: Context): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        launchSettingsIntent(
            context,
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
        )
    } else {
        true
    }

    private fun launchSettingsIntent(context: Context, intent: Intent): Boolean = try {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        Log.w(BRIDGE_TAG, "Unable to open settings intent: ${e.message}")
        false
    }

    fun openAppByPackage(context: Context, packageName: String): BridgeExecutionResult {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isBlank()) {
            return BridgeExecutionResult(false, true, "No package name provided.")
        }
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(cleanPkg)
                ?: return BridgeExecutionResult(
                    succeeded = false,
                    usedNativeBridge = true,
                    message = "App '$cleanPkg' is not installed on this device."
                )
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            BridgeExecutionResult(true, true, "Launched $cleanPkg.")
        } catch (e: Exception) {
            BridgeExecutionResult(false, true, "Unable to launch $cleanPkg: ${e.localizedMessage}")
        }
    }

    fun tapScreenElement(targetText: String): BridgeExecutionResult {
        val controller = accessibilityController
            ?: // TODO: Register a real AccessibilityService in AndroidManifest.xml and attach it
            // via AndroidPhoneBridge.attachAccessibilityController(...) for live UI element tapping.
            return BridgeExecutionResult(
                succeeded = false,
                usedNativeBridge = false,
                message = "Preview mode: enable Accessibility Control service to tap \"$targetText\" on other apps."
            )
        val ok = controller.tapElementByText(targetText)
        return BridgeExecutionResult(
            succeeded = ok,
            usedNativeBridge = true,
            message = if (ok) "Tapped \"$targetText\" via Accessibility Service." else "Element \"$targetText\" not found on screen."
        )
    }

    fun typeIntoFocusedField(text: String): BridgeExecutionResult {
        val controller = accessibilityController
            ?: // TODO: Implement ACTION_SET_TEXT inside your AccessibilityService to type into active fields.
            return BridgeExecutionResult(
                succeeded = false,
                usedNativeBridge = false,
                message = "Preview mode: enable Accessibility Control service to type text into another app."
            )
        val ok = controller.typeIntoFocusedField(text)
        return BridgeExecutionResult(
            succeeded = ok,
            usedNativeBridge = true,
            message = if (ok) "Typed text into focused field." else "No editable field currently focused."
        )
    }

    fun executeSystemIntent(
        context: Context,
        actionType: String,
        params: Map<String, String>
    ): BridgeExecutionResult {
        return try {
            when (actionType.lowercase()) {
                "open_settings" -> {
                    val intent = Intent(Settings.ACTION_SETTINGS)
                    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    BridgeExecutionResult(true, true, "Opened Android Settings.")
                }
                "set_alarm" -> {
                    val hour = params["hour"]?.toIntOrNull()?.coerceIn(0, 23) ?: 7
                    val minute = params["minute"]?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                    val label = params["label"] ?: "AI Workforce Alarm"
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, minute)
                        putExtra(AlarmClock.EXTRA_MESSAGE, label)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    }
                    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    BridgeExecutionResult(true, true, "Opened Alarm setup for %02d:%02d.".format(hour, minute))
                }
                "dial_number" -> {
                    val num = params["number"].orEmpty().filter { it.isDigit() || it == '+' }
                    val ok = VoiceCallUpdateHelper.openDialerWithNumber(context, num)
                    BridgeExecutionResult(
                        ok,
                        true,
                        if (ok) "Opened Dialer for user confirmation." else "No dialer app found."
                    )
                }
                "share_text" -> {
                    val text = params["text"].orEmpty()
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    val chooser = Intent.createChooser(intent, "Share via AI Workforce")
                    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(chooser)
                    BridgeExecutionResult(true, true, "Opened Android share sheet.")
                }
                else -> BridgeExecutionResult(false, true, "Unsupported system intent: $actionType")
            }
        } catch (e: Exception) {
            BridgeExecutionResult(false, true, e.localizedMessage ?: "System intent failed.")
        }
    }

    fun readRecentNotifications(context: Context, limit: Int): BridgeExecutionResult {
        val perms = inspectPermissions(context)
        if (!perms.notificationListenerEnabled) {
            // TODO: Register a NotificationListenerService in AndroidManifest.xml that pushes
            // StatusBarNotification entries into AndroidPhoneBridge.recordIncomingNotification(...).
            return BridgeExecutionResult(
                succeeded = false,
                usedNativeBridge = false,
                message = "Notification Access is off. Open Permissions to enable reading notifications."
            )
        }
        val items = _recentNotifications.value.take(limit.coerceIn(1, 20))
        if (items.isEmpty()) {
            return BridgeExecutionResult(true, true, "No recent notifications captured yet.")
        }
        val summary = items.joinToString("\n") { "• ${it.appName}: ${it.title} — ${it.text.take(80)}" }
        return BridgeExecutionResult(true, true, summary)
    }
}
