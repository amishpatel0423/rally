package com.rally.tracker.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.rally.tracker.BuildConfig
import com.rally.tracker.data.prefs.UserProfile
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SignInResult {
    data class Success(val profile: UserProfile) : SignInResult
    data object Cancelled : SignInResult
    data class Failed(val message: String) : SignInResult
}

/**
 * "Sign in with Google" through Credential Manager. Used for identity only: the profile is kept
 * on the device and nothing is sent to a server.
 */
@Singleton
class GoogleAuthClient @Inject constructor() {
    val isConfigured: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    /** [activityContext] must be an Activity so the account picker can be shown. */
    suspend fun signIn(activityContext: Context): SignInResult {
        if (!isConfigured) {
            return SignInResult.Failed("Google sign-in isn't set up in this build yet. You can keep using Rally without it.")
        }
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID).build())
            .build()
        return try {
            val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                val uniqueId: String? = google.uniqueId
                val email: String = google.email.orEmpty()
                SignInResult.Success(
                    UserProfile(
                        googleId = uniqueId?.takeIf { it.isNotBlank() } ?: email,
                        displayName = google.displayName?.takeIf { it.isNotBlank() } ?: email,
                        givenName = google.givenName,
                        email = email,
                        photoUrl = google.profilePictureUri?.toString(),
                    ),
                )
            } else {
                SignInResult.Failed("That account type isn't supported. Please choose a Google account.")
            }
        } catch (_: GetCredentialCancellationException) {
            SignInResult.Cancelled
        } catch (_: NoCredentialException) {
            SignInResult.Failed("No Google account is available on this phone. Add one in Settings, or continue without signing in.")
        } catch (_: GoogleIdTokenParsingException) {
            SignInResult.Failed("Google sent back something unexpected. Please try again.")
        } catch (_: GetCredentialException) {
            SignInResult.Failed("Couldn't reach Google right now. Check your connection and try again, or continue offline.")
        }
    }

    suspend fun signOut(context: Context) {
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }
}
