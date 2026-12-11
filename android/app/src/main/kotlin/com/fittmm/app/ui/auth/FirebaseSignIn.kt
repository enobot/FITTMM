package com.fittmm.app.ui.auth

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import com.fittmm.app.BuildConfig
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.logic.AuthRules
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider

/**
 * Email and password sign-in through Firebase Authentication. Firebase only proves who the
 * person is; once it accepts them, the phone's own account file is opened (AuthRepository).
 *
 * Debug builds without google-services.json have no Firebase, so they sign in as
 * DEBUG_TEST_EMAIL instead, the same as the Google path.
 */
fun Context.firebaseReady(): Boolean = FirebaseApp.getApps(this).isNotEmpty()

private fun firebaseMessage(error: Exception?): String = when (error) {
    is FirebaseNetworkException -> AuthRules.messageForCode("ERROR_NETWORK_REQUEST_FAILED")
    is FirebaseAuthException -> AuthRules.messageForCode(error.errorCode)
    else -> AuthRules.messageForCode(null)
}

private fun debugFallback(
    repo: FittmmRepository,
    onDone: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    if (!BuildConfig.DEBUG) {
        onError("Sign-in isn't set up in this build of the app.")
        return
    }
    repo.auth().signInWithGoogle(DEBUG_TEST_EMAIL, "Test Account", "Test", "Account", callback(onDone, onError))
}

fun AppCompatActivity.emailLogin(
    repo: FittmmRepository,
    email: String,
    password: String,
    onDone: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    AuthRules.loginProblem(email, password)?.let { return onError(it) }
    if (!firebaseReady()) {
        debugFallback(repo, onDone, onError)
        return
    }
    FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), password)
        .addOnCompleteListener { task -> afterFirebase(repo, task, "", onDone, onError) }
}

/** displayName is the first and last name typed on the sign-up form. */
fun AppCompatActivity.emailSignUp(
    repo: FittmmRepository,
    email: String,
    password: String,
    displayName: String,
    onDone: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    AuthRules.signupProblem(email, password)?.let { return onError(it) }
    if (!firebaseReady()) {
        debugFallback(repo, onDone, onError)
        return
    }
    FirebaseAuth.getInstance().createUserWithEmailAndPassword(email.trim(), password)
        .addOnCompleteListener { task -> afterFirebase(repo, task, displayName, onDone, onError) }
}

/** Firebase emails a reset link; it says nothing about whether the address has an account. */
fun AppCompatActivity.sendPasswordReset(email: String, onDone: () -> Unit, onError: (String) -> Unit) {
    AuthRules.resetProblem(email)?.let { return onError(it) }
    if (!firebaseReady()) return onError("Password reset isn't available in this build.")
    FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim()).addOnCompleteListener { task ->
        if (isDestroyed) return@addOnCompleteListener
        if (task.isSuccessful) {
            onDone()
        } else if ((task.exception as? FirebaseAuthException)?.errorCode == "ERROR_USER_NOT_FOUND") {
            onDone() // same answer either way, so the form can't be used to find out who has an account
        } else {
            onError(firebaseMessage(task.exception))
        }
    }
}

/** Signs in to Firebase with the Google ID token Credential Manager returned. */
internal fun AppCompatActivity.firebaseWithGoogle(
    repo: FittmmRepository,
    idToken: String,
    email: String,
    name: String,
    first: String,
    last: String,
    onDone: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    val credential = GoogleAuthProvider.getCredential(idToken, null)
    FirebaseAuth.getInstance().signInWithCredential(credential).addOnCompleteListener { task ->
        if (isDestroyed) return@addOnCompleteListener
        if (!task.isSuccessful) return@addOnCompleteListener onError(firebaseMessage(task.exception))
        repo.auth().signInWithGoogle(email, name, first, last, callback(onDone, onError))
    }
}

private fun AppCompatActivity.afterFirebase(
    repo: FittmmRepository,
    task: Task<AuthResult>,
    typedName: String,
    onDone: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    if (isDestroyed) return
    if (!task.isSuccessful) return onError(firebaseMessage(task.exception))
    val user = task.result?.user
    val email = user?.email.orEmpty()
    val name = typedName.ifBlank { user?.displayName.orEmpty() }
    repo.auth().signInLocal(email, name, "", "", callback(onDone, onError))
}
