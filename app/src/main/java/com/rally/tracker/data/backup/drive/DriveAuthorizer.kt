package com.rally.tracker.data.backup.drive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface DriveAccess {
    data class Granted(val token: String) : DriveAccess
    /** The user has to approve Drive access first: launch [intent] from an Activity. */
    data class NeedsConsent(val intent: PendingIntent) : DriveAccess
    data class Failed(val message: String) : DriveAccess
}

/** Gets a token for the hidden Drive app folder through Google Identity Services. */
interface DriveAuthorizer {
    suspend fun authorize(): DriveAccess
    /** Reads the token from the consent screen's result. */
    fun tokenFromConsent(data: Intent?): String?
    /** Forgets a token Google rejected, so the next [authorize] fetches a fresh one. */
    suspend fun invalidate(token: String)
}

@Singleton
class GoogleDriveAuthorizer @Inject constructor(@ApplicationContext private val context: Context) : DriveAuthorizer {
    private val client get() = Identity.getAuthorizationClient(context)

    override suspend fun authorize(): DriveAccess {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .build()
        return try {
            val result = client.authorize(request).await()
            val intent = result.pendingIntent
            val token = result.accessToken
            when {
                result.hasResolution() && intent != null -> DriveAccess.NeedsConsent(intent)
                token != null -> DriveAccess.Granted(token)
                else -> DriveAccess.Failed("Google didn't grant Drive access.")
            }
        } catch (e: Exception) {
            DriveAccess.Failed("Couldn't reach Google. Check your connection and try again.")
        }
    }

    override fun tokenFromConsent(data: Intent?): String? = runCatching {
        client.getAuthorizationResultFromIntent(data).accessToken
    }.getOrNull()

    override suspend fun invalidate(token: String) {
        withContext(Dispatchers.IO) { runCatching { GoogleAuthUtil.clearToken(context, token) } }
    }

    private suspend fun Task<AuthorizationResult>.await(): AuthorizationResult = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
