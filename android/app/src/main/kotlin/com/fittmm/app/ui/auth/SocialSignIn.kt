package com.fittmm.app.ui.auth

import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.lifecycleScope
import com.fittmm.app.BuildConfig
import com.fittmm.app.data.FittmmRepository
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.launch

private const val TAG = "GoogleSignIn"

/** Used by debug builds that have no Google client ID (see continueWithGoogle). example.com is reserved for tests. */
const val DEBUG_TEST_EMAIL = "test-account@example.com"

/**
 * "Continue with Google". Android's Credential Manager shows the Google
 * accounts on the phone and returns the one picked; Firebase Authentication
 * checks its ID token. I keep only the email and name, on this phone.
 *
 * onDone gets whether the account is new on this phone; onError gets a
 * message to show.
 */
fun AppCompatActivity.continueWithGoogle(
    repo: FittmmRepository,
    onDone: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    val webClientId = googleWebClientId()
    if (webClientId == null) {
        if (BuildConfig.DEBUG) {
            // No google-services.json in this build, so Google can't be asked. Debug builds
            // sign in to a local test account instead, so the app can still be tried on an emulator.
            repo.auth().signInWithGoogle(DEBUG_TEST_EMAIL, "Test Account", "Test", "Account", callback(onDone, onError))
        } else {
            onError("Google sign-in isn't set up in this build of the app.")
        }
        return
    }
    lifecycleScope.launch {
        try {
            val option = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val result = CredentialManager.create(this@continueWithGoogle)
                .getCredential(this@continueWithGoogle, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                firebaseWithGoogle(
                    repo, google.idToken, google.id,
                    google.displayName.orEmpty(),
                    google.givenName.orEmpty(),
                    google.familyName.orEmpty(),
                    onDone, onError,
                )
            } else {
                onError("Google didn't return an account. Try again.")
            }
        } catch (cancelled: GetCredentialCancellationException) {
            // Android also reports a refused token this way, so I say something rather than nothing
            Log.w(TAG, "Google sign-in cancelled or refused", cancelled)
            onError("Google sign-in didn't finish. Try again, or use your email and password.")
        } catch (error: GetCredentialException) {
            Log.w(TAG, "Google sign-in failed: ${error.type}", error)
            onError("Couldn't sign in with Google. Try again, or use your email and password.")
        } catch (error: GoogleIdTokenParsingException) {
            onError("Couldn't read the Google account. Try again.")
        }
    }
}

internal fun callback(onDone: (Boolean) -> Unit, onError: (String) -> Unit) =
    object : FittmmRepository.ValueCallback<Boolean> {
        override fun onSuccess(value: Boolean?) = onDone(value == true)
        override fun onError(message: String) = onError(message)
    }

/** The OAuth web client ID the google-services plugin generates from google-services.json. */
private fun AppCompatActivity.googleWebClientId(): String? {
    val id = resources.getIdentifier("default_web_client_id", "string", packageName)
    return if (id == 0) null else getString(id).takeIf { it.isNotBlank() }
}
