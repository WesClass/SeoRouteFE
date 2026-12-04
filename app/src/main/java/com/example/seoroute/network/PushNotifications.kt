package com.example.seoroute.network

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

object PushNotifications {
    const val CHANNEL_ID = "seoroute_events"
    private const val REGISTERED_TOKEN = "registered_token"
    private const val DELIVERY_ENABLED = "delivery_enabled"
    private const val REPLACE_TOKEN = "replace_token"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tokenLock = Mutex()

    private fun preferences(context: Context) =
        context.getSharedPreferences("seoroute_push", Context.MODE_PRIVATE)

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Event updates", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun canDisplayMessage(context: Context): Boolean =
        hasPermission(context) && preferences(context).getBoolean(DELIVERY_ENABLED, false)

    fun register(context: Context) {
        val session = SeoRouteApiClient.accessToken ?: return
        if (!hasPermission(context)) return
        val appContext = context.applicationContext
        scope.launch {
            tokenLock.withLock {
                if (SeoRouteApiClient.accessToken != session || !hasPermission(appContext)) return@withLock
                val prefs = preferences(appContext)
                val messaging = FirebaseMessaging.getInstance()
                if (prefs.getBoolean(REPLACE_TOKEN, false)) {
                    if (runCatching { messaging.deleteToken().await() }.isFailure) return@withLock
                    prefs.edit().remove(REPLACE_TOKEN).remove(REGISTERED_TOKEN).apply()
                }
                suspend fun tryRegister(): Boolean {
                    val token = runCatching { messaging.token.await() }.getOrNull() ?: return false
                    if (SeoRouteApiClient.accessToken != session) return false
                    // Remember attempted registrations so sign-out can clean up even if the response is lost.
                    prefs.edit().putString(REGISTERED_TOKEN, token).apply()
                    return SeoRouteApiClient.registerDeviceToken(session, token).isSuccess
                }
                var registered = tryRegister()
                // A 409 means this token still belongs to an account that never signed out on this device
                // (e.g. the app was closed and another account signed in). Get a fresh token and try once more;
                // the backend drops the old row when FCM reports that token as unregistered.
                if (!registered && SeoRouteApiClient.accessToken == session &&
                    runCatching { messaging.deleteToken().await() }.isSuccess
                ) {
                    registered = tryRegister()
                }
                if (SeoRouteApiClient.accessToken == session) {
                    prefs.edit().putBoolean(DELIVERY_ENABLED, registered).apply()
                }
            }
        }
    }

    fun signOut(context: Context, session: String?) {
        val appContext = context.applicationContext
        val prefs = preferences(appContext)
        prefs.edit().putBoolean(DELIVERY_ENABLED, false).apply()
        appContext.getSystemService(NotificationManager::class.java)?.cancelAll()
        if (session.isNullOrBlank()) return
        scope.launch {
            tokenLock.withLock {
                val token = prefs.getString(REGISTERED_TOKEN, null) ?: return@withLock
                prefs.edit().putBoolean(REPLACE_TOKEN, true).apply()
                if (SeoRouteApiClient.unregisterDeviceToken(session, token).isSuccess) {
                    prefs.edit().remove(REGISTERED_TOKEN).remove(REPLACE_TOKEN).apply()
                } else {
                    // If offline, replace the token before registering the next signed-in account.
                    if (runCatching { FirebaseMessaging.getInstance().deleteToken().await() }.isSuccess) {
                        prefs.edit().remove(REGISTERED_TOKEN).remove(REPLACE_TOKEN).apply()
                    }
                }
            }
        }
    }
}
