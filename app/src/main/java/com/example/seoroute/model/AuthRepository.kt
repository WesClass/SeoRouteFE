package com.example.seoroute.model

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.example.seoroute.BuildConfig
import com.example.seoroute.R
import com.example.seoroute.network.PushNotifications
import com.example.seoroute.network.SeoRouteApiClient
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class SignedInUser(
    val username: String,
    val email: String,
    val password: String,
    val isOrganizer: Boolean = false,
    val role: String = if (isOrganizer) "organizer" else "attendee",
    val userId: String? = null,
    val organizerId: String? = null,
    val photoUrl: String? = null
) {
    val isTicketingStaffOnly: Boolean
        get() = role.equals("ticketing", ignoreCase = true)

    val isAdmin: Boolean
        get() = role.equals("admin", ignoreCase = true)

    val isFullOrganizer: Boolean
        get() = role.equals("organizer", ignoreCase = true) || role.equals("admin", ignoreCase = true)
}

/**
 * Exchanges Firebase credentials for a SeoRoute session and supports seeded accounts in debug builds.
 */
object AuthRepository {
    val demoAccount = SignedInUser(
        username = "Kim Minji",
        email = "attendee1@example.com",
        password = "password123",
        isOrganizer = false,
        role = "attendee"
    )

    val demoOrganizerAccount = SignedInUser(
        username = "Hangang Live EO",
        email = "organizer@hanganglive.example",
        password = "password123",
        isOrganizer = true,
        role = "organizer",
        organizerId = "00000000-0000-0000-0000-000000000002"
    )

    val demoTicketingAccount = SignedInUser(
        username = "Gate A Scanner",
        email = "gate1@hanganglive.example",
        password = "password123",
        isOrganizer = true,
        role = "ticketing",
        organizerId = "00000000-0000-0000-0000-000000000002"
    )

    val demoAdminAccount = SignedInUser(
        username = "Platform Admin",
        email = "admin@seoroute.example",
        password = "password123",
        isOrganizer = true,
        role = "admin"
    )

    private val registeredUsers = mutableStateListOf(
        demoAccount,
        demoOrganizerAccount,
        demoTicketingAccount,
        demoAdminAccount,
        SignedInUser(
            username = "Gate B Scanner",
            email = "gate2@hanganglive.example",
            password = "password123",
            isOrganizer = true,
            role = "ticketing",
            organizerId = "00000000-0000-0000-0000-000000000002"
        ),
        SignedInUser(
            username = "SeoulExplorer",
            email = "demo@seoroute.com",
            password = "password123",
            isOrganizer = false
        ),
        SignedInUser(
            username = "JisooKim",
            email = "jisoo@seoroute.com",
            password = "password123",
            isOrganizer = false
        )
    )

    val currentUser = mutableStateOf<SignedInUser?>(null)

    private fun setCurrentAccount(account: SignedInUser?) {
        OrganizerRepository.clearAccountData()
        SampleEvents.clearAccountData()
        currentUser.value = account
    }

    fun signOut() {
        val firebase = FirebaseAuth.getInstance()
        val wasFirebaseSession = firebase.currentUser != null
        val session = SeoRouteApiClient.accessToken
        firebase.signOut()
        SeoRouteApiClient.accessToken = null
        setCurrentAccount(null)
        PushNotifications.signOut(FirebaseApp.getInstance().applicationContext, session)
        if (wasFirebaseSession) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    CredentialManager.create(FirebaseApp.getInstance().applicationContext)
                        .clearCredentialState(ClearCredentialStateRequest())
                }
            }
        }
    }

    /**
     * Re-opens the Firebase session saved on the device when the app starts, so the user stays
     * signed in. Returns null when there is no session or the backend cannot be reached; the
     * Firebase session is kept in that case and tried again on the next start.
     */
    suspend fun restoreSession(): SignedInUser? {
        val user = FirebaseAuth.getInstance().currentUser?.takeIf { it.isEmailVerified } ?: return null
        return try {
            exchangeFirebaseUser(user)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            null
        }
    }

    /**
     * Authenticates against the deployed backend `POST /api/v1/auth/dev` and stores the JWT token,
     * then syncs live events/tickets/organizer data. Falls back to local validation if offline.
     */
    suspend fun signInRemoteOrLocal(emailInput: String, passwordInput: String): Result<SignedInUser> {
        check(BuildConfig.DEBUG) { "Dev login is available in debug builds only." }
        val trimmedEmail = emailInput.trim()
        if (trimmedEmail.isEmpty() || passwordInput.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter both your email and password."))
        }

        val knownLocal = registeredUsers.firstOrNull {
            it.email.equals(trimmedEmail, ignoreCase = true)
        }
        val role = when {
            knownLocal != null -> knownLocal.role
            trimmedEmail.contains("admin", ignoreCase = true) -> "admin"
            trimmedEmail.contains("gate", ignoreCase = true) ||
                trimmedEmail.contains("ticket", ignoreCase = true) ||
                trimmedEmail.contains("staff", ignoreCase = true) -> "ticketing"
            trimmedEmail.contains("organizer", ignoreCase = true) -> "organizer"
            else -> "attendee"
        }
        val displayName = knownLocal?.username
            ?: trimmedEmail.substringBefore("@").replaceFirstChar { it.uppercaseChar() }
        val defaultOrgId = knownLocal?.organizerId
            ?: if (trimmedEmail.endsWith("@hanganglive.example", ignoreCase = true)) {
                "00000000-0000-0000-0000-000000000002"
            } else null

        val remoteResult = SeoRouteApiClient.devLogin(
            email = trimmedEmail,
            name = displayName,
            role = role,
            organizerId = defaultOrgId
        )

        return remoteResult.fold(
            onSuccess = { session ->
                val isOrgOrTicketing = session.user.role == "organizer" ||
                    session.user.role == "ticketing" ||
                    session.user.role == "admin"
                val userAccount = SignedInUser(
                    username = session.user.name,
                    email = session.user.email,
                    password = passwordInput,
                    isOrganizer = isOrgOrTicketing,
                    role = session.user.role,
                    userId = session.user.id,
                    organizerId = session.user.organizerId,
                    photoUrl = session.user.photoUrl
                )
                setCurrentAccount(userAccount)
                SampleEvents.syncFromBackend()
                if (userAccount.isOrganizer) {
                    OrganizerRepository.syncFromBackend()
                }
                Result.success(userAccount)
            },
            onFailure = {
                // Offline fallback
                signIn(emailInput, passwordInput)
            }
        )
    }

    fun signIn(emailInput: String, passwordInput: String): Result<SignedInUser> {
        val trimmedEmail = emailInput.trim()
        if (trimmedEmail.isEmpty() || passwordInput.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter both your email and password."))
        }
        val matchedUser = registeredUsers.firstOrNull {
            it.email.equals(trimmedEmail, ignoreCase = true) && it.password == passwordInput
        }
        return if (matchedUser != null) {
            setCurrentAccount(matchedUser)
            Result.success(matchedUser)
        } else {
            Result.failure(
                IllegalArgumentException(
                    "Invalid email or password. Try attendee1@example.com or organizer@hanganglive.example / password123"
                )
            )
        }
    }

    suspend fun signInWithGoogle(context: Context): Result<SignedInUser> {
        val firebase = FirebaseAuth.getInstance()
        try {
            val option = GetSignInWithGoogleOption.Builder(context.getString(R.string.default_web_client_id)).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential = CredentialManager.create(context).getCredential(context, request).credential
            check(credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                "Google did not return a sign-in credential."
            }
            val googleToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val user = firebase.signInWithCredential(GoogleAuthProvider.getCredential(googleToken, null))
                .await().user ?: error("Firebase sign-in returned no user.")
            return Result.success(exchangeFirebaseUser(user))
        } catch (cancelled: CancellationException) {
            signOut()
            throw cancelled
        } catch (failure: Exception) {
            signOut()
            return Result.failure(failure)
        }
    }

    /**
     * Email/password sign-in. Firebase checks the password; the backend only sees the resulting
     * ID token (`POST /auth/sync`) and returns the SeoRoute session with the role stored in the DB.
     */
    suspend fun signInWithEmail(emailInput: String, passwordInput: String): Result<SignedInUser> {
        val email = emailInput.trim()
        if (email.isEmpty() || passwordInput.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter both your email and password."))
        }
        val firebase = FirebaseAuth.getInstance()
        try {
            val user = firebase.signInWithEmailAndPassword(email, passwordInput).await().user
                ?: error("Firebase sign-in returned no user.")
            if (!user.isEmailVerified) {
                // The backend rejects unverified addresses, so stop here and resend the link.
                val resent = runCatching { user.sendEmailVerification().await() }.isSuccess
                firebase.signOut()
                return Result.failure(
                    IllegalStateException(
                        if (resent) "Please verify your email first. We sent a new verification link to $email."
                        else "Please verify your email first using the link we sent to $email."
                    )
                )
            }
            return Result.success(exchangeFirebaseUser(user))
        } catch (cancelled: CancellationException) {
            signOut()
            throw cancelled
        } catch (failure: Exception) {
            signOut()
            return Result.failure(IllegalArgumentException(friendlyAuthError(failure), failure))
        }
    }

    /**
     * Creates a Firebase email/password account and sends the verification email. The user is
     * signed out afterwards and signs in once the address is verified; the backend then creates
     * the SeoRoute user (role attendee) on the first `/auth/sync`.
     *
     * @return the message to show on success.
     */
    suspend fun createAccountWithEmail(
        nameInput: String,
        emailInput: String,
        passwordInput: String
    ): Result<String> {
        val name = nameInput.trim()
        val email = emailInput.trim()
        when {
            name.isEmpty() -> return Result.failure(IllegalArgumentException("Please enter your name."))
            !email.contains("@") -> return Result.failure(IllegalArgumentException("Please enter a valid email address."))
            passwordInput.length < 8 -> return Result.failure(IllegalArgumentException("Password must be at least 8 characters."))
        }
        val firebase = FirebaseAuth.getInstance()
        return try {
            val user = firebase.createUserWithEmailAndPassword(email, passwordInput).await().user
                ?: error("Firebase did not create the account.")
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
            user.sendEmailVerification().await()
            firebase.signOut()
            Result.success("Account created. We sent a verification link to $email. Open it, then sign in.")
        } catch (cancelled: CancellationException) {
            firebase.signOut()
            throw cancelled
        } catch (failure: Exception) {
            firebase.signOut()
            Result.failure(IllegalArgumentException(friendlyAuthError(failure), failure))
        }
    }

    /** Sends Firebase's password reset email. */
    suspend fun sendPasswordReset(emailInput: String): Result<String> {
        val email = emailInput.trim()
        if (!email.contains("@")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        return try {
            FirebaseAuth.getInstance().sendPasswordResetEmail(email).await()
            // Same message whether or not the account exists, so the screen does not reveal registered emails.
            Result.success("If an account exists for $email, a password reset link is on its way.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (failure is FirebaseAuthInvalidUserException) {
                Result.success("If an account exists for $email, a password reset link is on its way.")
            } else {
                Result.failure(IllegalArgumentException(friendlyAuthError(failure), failure))
            }
        }
    }

    /** Exchanges a signed-in Firebase user for a SeoRoute session (`POST /auth/sync`). */
    private suspend fun exchangeFirebaseUser(user: FirebaseUser): SignedInUser {
        val token = user.getIdToken(false).await().token ?: error("Could not get a Firebase ID token.")
        val session = SeoRouteApiClient.firebaseSync(token).getOrThrow()
        val account = SignedInUser(
            username = session.user.name,
            email = session.user.email,
            password = "",
            isOrganizer = session.user.role in setOf("organizer", "ticketing", "admin"),
            role = session.user.role,
            userId = session.user.id,
            organizerId = session.user.organizerId,
            photoUrl = session.user.photoUrl
        )
        setCurrentAccount(account)
        SampleEvents.syncFromBackend()
        if (account.isOrganizer) OrganizerRepository.syncFromBackend()
        return account
    }

    /**
     * Changes the signed-in user's display name: on the backend (`PATCH /me`) when there is a
     * session, and on the Firebase profile when the user signed in with Firebase.
     */
    suspend fun updateProfile(nameInput: String): Result<SignedInUser> {
        val current = currentUser.value ?: return Result.failure(IllegalStateException("You are not signed in."))
        val name = nameInput.trim()
        if (name.isEmpty() || name.length > 120) {
            return Result.failure(IllegalArgumentException("Name must be between 1 and 120 characters."))
        }
        val updated = if (SeoRouteApiClient.accessToken != null) {
            val user = SeoRouteApiClient.updateMe(name).getOrElse { return Result.failure(it) }
            current.copy(username = user.name, photoUrl = user.photoUrl)
        } else {
            current.copy(username = name)
        }
        FirebaseAuth.getInstance().currentUser?.let { firebaseUser ->
            runCatching {
                firebaseUser.updateProfile(
                    UserProfileChangeRequest.Builder().setDisplayName(updated.username).build()
                ).await()
            }
        }
        val index = registeredUsers.indexOfFirst { it.email.equals(current.email, ignoreCase = true) }
        if (index >= 0) registeredUsers[index] = registeredUsers[index].copy(username = updated.username)
        // Skip if the user signed out or switched accounts while the request was running.
        if (currentUser.value === current) currentUser.value = updated
        return Result.success(updated)
    }

    /**
     * Gate staff leave the organizer that added them (`POST /me/leave-organizer`) and continue as a
     * normal attendee. The backend JWT stays valid: the role is read from the database per request.
     */
    suspend fun leaveOrganizer(): Result<SignedInUser> {
        val current = currentUser.value ?: return Result.failure(IllegalStateException("You are not signed in."))
        SeoRouteApiClient.leaveOrganizer().getOrElse { return Result.failure(it) }
        val updated = current.copy(role = "attendee", organizerId = null, isOrganizer = false)
        if (currentUser.value === current) setCurrentAccount(updated)
        return Result.success(updated)
    }

    private fun friendlyAuthError(failure: Exception): String = when (failure) {
        is FirebaseAuthInvalidUserException,
        is FirebaseAuthInvalidCredentialsException -> "Incorrect email or password."
        is FirebaseAuthUserCollisionException -> "An account with this email already exists. Try signing in."
        is FirebaseAuthWeakPasswordException -> "That password is too weak. Use at least 8 characters."
        is FirebaseTooManyRequestsException -> "Too many attempts. Please wait a moment and try again."
        is FirebaseNetworkException -> "No internet connection. Check your network and try again."
        else -> failure.localizedMessage ?: "Sign-in failed. Please try again."
    }
}
