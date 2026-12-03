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
import com.google.firebase.auth.FirebaseAuth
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
        CoroutineScope(Dispatchers.IO).launch {
            SeoRouteApiClient.clearStoredSession(session)
            if (wasFirebaseSession) {
                runCatching {
                    CredentialManager.create(FirebaseApp.getInstance().applicationContext)
                        .clearCredentialState(ClearCredentialStateRequest())
                }
            }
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
            return Result.success(account)
        } catch (cancelled: CancellationException) {
            signOut()
            throw cancelled
        } catch (failure: Exception) {
            signOut()
            return Result.failure(failure)
        }
    }

    suspend fun createAccountRemoteOrLocal(
        usernameInput: String,
        emailInput: String,
        passwordInput: String
    ): Result<SignedInUser> {
        check(BuildConfig.DEBUG) { "Dev account creation is available in debug builds only." }
        val localValidation = createAccount(usernameInput, emailInput, passwordInput)
        if (localValidation.isFailure) return localValidation

        val createdLocal = localValidation.getOrThrow()
        val role = if (createdLocal.isOrganizer) "organizer" else "attendee"
        SeoRouteApiClient.devLogin(
            email = createdLocal.email,
            name = createdLocal.username,
            role = role
        ).onSuccess { session ->
            val synced = createdLocal.copy(
                userId = session.user.id,
                organizerId = session.user.organizerId,
                photoUrl = session.user.photoUrl,
                isOrganizer = session.user.role == "organizer"
            )
            setCurrentAccount(synced)
            SampleEvents.syncFromBackend()
            if (synced.isOrganizer) {
                OrganizerRepository.syncFromBackend()
            }
            return Result.success(synced)
        }
        return Result.success(createdLocal)
    }

    fun createAccount(
        usernameInput: String,
        emailInput: String,
        passwordInput: String
    ): Result<SignedInUser> {
        val trimmedUsername = usernameInput.trim()
        val trimmedEmail = emailInput.trim()

        if (trimmedUsername.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please choose a username."))
        }
        if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (passwordInput.length < 8) {
            return Result.failure(IllegalArgumentException("Password must be at least 8 characters."))
        }
        if (registeredUsers.any { it.email.equals(trimmedEmail, ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException("An account with this email already exists."))
        }

        val newUser = SignedInUser(
            username = trimmedUsername,
            email = trimmedEmail,
            password = passwordInput,
            isOrganizer = trimmedEmail.contains("organizer", ignoreCase = true)
        )
        registeredUsers.add(newUser)
        setCurrentAccount(newUser)
        return Result.success(newUser)
    }

    /**
     * Renames the signed-in user. Saves to the backend when there is a session, and mirrors the
     * name into the Firebase profile so the next `/auth/sync` token carries it. Offline demo
     * accounts (debug builds) are updated locally only.
     */
    suspend fun updateProfile(nameInput: String): Result<SignedInUser> {
        val current = currentUser.value
            ?: return Result.failure(IllegalStateException("You are not signed in."))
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

        // Keep the seeded list in sync so an offline re-login shows the new name.
        val index = registeredUsers.indexOfFirst { it.email.equals(current.email, ignoreCase = true) }
        if (index >= 0) registeredUsers[index] = registeredUsers[index].copy(username = updated.username)

        // Guard against a sign-out that happened while the request was in flight.
        if (currentUser.value === current) currentUser.value = updated
        return Result.success(updated)
    }

    fun sendPasswordReset(emailInput: String): Result<String> {
        val trimmedEmail = emailInput.trim()
        if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        return Result.success("Password reset link sent to $trimmedEmail!")
    }
}
