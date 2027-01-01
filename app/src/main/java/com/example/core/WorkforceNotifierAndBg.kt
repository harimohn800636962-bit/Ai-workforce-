package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private const val BG_TAG = "WorkforceBackground"
const val WORKFORCE_CHANNEL_ID = "ai_workforce_updates"
const val ONE_TIME_SYNC_WORK_NAME = "ai_workforce_bg_sync_once"
const val PERIODIC_MONITOR_WORK_NAME = "ai_workforce_bg_monitor_periodic"

object WorkforceNotifier {
    private val notifId = AtomicInteger(1000)

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                WORKFORCE_CHANNEL_ID,
                "AI Workforce Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Progress updates for autonomous plans, agents, approvals, and background monitoring."
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postUpdate(context: Context, title: String, message: String): Boolean {
        ensureChannel(context)
        if (!hasPermission(context)) {
            Log.d(BG_TAG, "Notification skipped: POST_NOTIFICATIONS not granted.")
            return false
        }
        return try {
            val notification = NotificationCompat.Builder(context, WORKFORCE_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title.take(80))
                .setContentText(message.take(200))
                .setStyle(NotificationCompat.BigTextStyle().bigText(message.take(600)))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(notifId.incrementAndGet(), notification)
            true
        } catch (e: SecurityException) {
            Log.w(BG_TAG, "Notification blocked by security policy: ${e.message}")
            false
        }
    }
}

/**
 * Play-Policy compliant WorkManager worker that checks real pending tasks/approvals
 * and posts a proactive progress notification without faking work.
 */
class WorkforceBackgroundWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val label = inputData.getString("job_label") ?: "AI Workforce Background Check"
        return try {
            val user = Firebase.auth.currentUser
            if (user == null) {
                WorkforceNotifier.postUpdate(
                    applicationContext,
                    "AI Workforce Ready",
                    "Sign in with Google to sync tasks and run autonomous checks in the background."
                )
                return Result.success(workDataOf("summary" to "Signed out — skipped Firestore read."))
            }
            val dbId = applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val uid = user.uid

            val pendingTasks = db.collection("users").document(uid)
                .collection("tasks")
                .whereIn("status", listOf("QUEUED", "PENDING", "RUNNING"))
                .limit(25)
                .get()
                .await()
                .size()

            val pendingApprovals = db.collection("users").document(uid)
                .collection("approvals")
                .whereEqualTo("status", "PENDING")
                .limit(25)
                .get()
                .await()
                .size()

            val summary = "$pendingTasks active/queued task(s), $pendingApprovals approval(s) waiting for review."
            WorkforceNotifier.postUpdate(applicationContext, label, summary)
            Result.success(workDataOf("summary" to summary))
        } catch (e: Exception) {
            Log.w(BG_TAG, "Background worker encountered error: ${e.message}")
            WorkforceNotifier.postUpdate(
                applicationContext,
                "Background Check Deferred",
                e.localizedMessage ?: "Will retry when connectivity and Firebase auth are ready."
            )
            Result.retry()
        }
    }
}

object WorkforceBackgroundScheduler {
    fun runImmediateCheck(context: Context, label: String = "AI Workforce Background Check") {
        val req = OneTimeWorkRequestBuilder<WorkforceBackgroundWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf("job_label" to label))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONE_TIME_SYNC_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            req
        )
    }

    fun enablePeriodicMonitor(context: Context) {
        val req = PeriodicWorkRequestBuilder<WorkforceBackgroundWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf("job_label" to "AI Workforce Periodic Update"))
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_MONITOR_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            req
        )
    }

    fun cancelPeriodicMonitor(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_MONITOR_WORK_NAME)
    }

    suspend fun getWorkSummary(context: Context): String = withContext(Dispatchers.IO) {
        try {
            val wm = WorkManager.getInstance(context)
            val once = wm.getWorkInfosForUniqueWork(ONE_TIME_SYNC_WORK_NAME).get().firstOrNull()
            val periodic = wm.getWorkInfosForUniqueWork(PERIODIC_MONITOR_WORK_NAME).get().firstOrNull()
            val onceTxt = once?.let { "${it.state.name}${it.outputData.getString("summary")?.let { s -> " — $s" }.orEmpty()}" } ?: "Not run yet"
            val perTxt = periodic?.state?.name ?: "Off"
            "One-time: $onceTxt • Periodic (15m): $perTxt"
        } catch (e: Exception) {
            "Status unavailable: ${e.message}"
        }
    }
}

/**
 * Optional authorized voice-call briefing helper.
 * - Never auto-dials or places hidden calls.
 * - Option 1: Zero-permission Android Dialer (ACTION_DIAL) so the user reviews & taps Call.
 * - Option 2: HTTPS SSRF-guarded webhook (Twilio/SIP backend proxy) only after explicit confirmation.
 */
object VoiceCallUpdateHelper {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun openDialerWithNumber(context: Context, phoneNumber: String): Boolean = try {
        val cleaned = phoneNumber.filter { it.isDigit() || it == '+' }
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse(if (cleaned.isNotBlank()) "tel:$cleaned" else "tel:")
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    suspend fun triggerAuthorizedCallWebhook(
        webhookUrl: String,
        bearerToken: String,
        phoneNumber: String,
        briefingText: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanUrl = webhookUrl.trim()
            val uri = URI(cleanUrl)
            require(uri.scheme.equals("https", ignoreCase = true)) { "Voice-call webhook must use HTTPS." }
            val host = uri.host ?: throw IllegalArgumentException("Invalid webhook host.")
            val lower = host.lowercase()
            require(lower != "localhost" && lower != "127.0.0.1" && lower != "::1" && lower != "169.254.169.254") {
                "Private or loopback webhook hosts are blocked."
            }
            try {
                val addr = InetAddress.getByName(host)
                require(!addr.isLoopbackAddress && !addr.isSiteLocalAddress && !addr.isLinkLocalAddress && !addr.isAnyLocalAddress) {
                    "Private network webhook addresses are blocked."
                }
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (_: Exception) { }

            val body = JSONObject().apply {
                put("to", phoneNumber.trim())
                put("message", briefingText.take(600))
                put("source", "ai_workforce_authorized")
            }.toString().toRequestBody("application/json".toMediaType())

            val reqBuilder = Request.Builder().url(cleanUrl).post(body)
            if (bearerToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success("Call webhook accepted (HTTP ${resp.code}).")
                } else {
                    Result.failure(IllegalStateException("Webhook returned HTTP ${resp.code}: ${resp.message}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
