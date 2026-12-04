package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class GoogleSessionEvaluation(
    val isVerifiedGoogle: Boolean,
    val uid: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val isAdmin: Boolean = false,
    val tokenRefreshed: Boolean = false,
    val hasTrustedAdminAuthority: Boolean = false
)

/**
 * Evaluates Firebase Authentication strictly against verified Google Sign-In credentials.
 * Anonymous authentication is permanently disabled; all warehouse devices and cloned
 * instances must authenticate with a verified Google account (such as Xelnarek@gmail.com
 * or an authorized employee Google account) while retaining separate per-installation presence.
 */
object DeviceAuthManager {
    private const val TAG = "DeviceAuthManager"
    const val PRIMARY_ADMIN_EMAIL = "Xelnarek@gmail.com"

    fun isVerifiedGoogleSession(
        uid: String?,
        isAnonymous: Boolean,
        emailVerified: Boolean,
        providerIds: List<String>,
        email: String?
    ): Boolean {
        return !uid.isNullOrBlank() &&
            !isAnonymous &&
            emailVerified &&
            !email.isNullOrBlank() &&
            providerIds.any { it == "google.com" }
    }

    fun isVerifiedGoogleUser(user: FirebaseUser?): Boolean {
        if (user == null) return false
        return isVerifiedGoogleSession(
            uid = user.uid,
            isAnonymous = user.isAnonymous,
            emailVerified = user.isEmailVerified,
            providerIds = user.providerData.mapNotNull { it.providerId },
            email = user.email
        )
    }

    fun isPrimaryAdminEmail(
        email: String?,
        emailVerified: Boolean,
        providerIds: List<String>,
        isAnonymous: Boolean
    ): Boolean {
        return !isAnonymous &&
            emailVerified &&
            providerIds.any { it == "google.com" } &&
            email.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)
    }

    fun currentUser(): FirebaseUser? =
        runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()

    fun currentGoogleUser(): FirebaseUser? =
        currentUser()?.takeIf { isVerifiedGoogleUser(it) }

    fun isDeviceSessionActive(): Boolean = currentGoogleUser() != null

    fun currentDeviceUid(): String? = currentGoogleUser()?.uid

    fun currentGoogleEmail(): String? = currentGoogleUser()?.email?.takeIf { it.isNotBlank() }

    /**
     * Refreshes the Firebase ID token when network is available and evaluates trusted admin
     * privileges via ID token custom claims (`admin == true`), `/admins/{uid}` document, or
     * verified primary workspace administrator email (`Xelnarek@gmail.com`).
     * Never fails destructively when offline — falls back to cached verified FirebaseUser state.
     */
    suspend fun evaluateCurrentSession(
        firestore: FirebaseFirestore? = null,
        forceTokenRefresh: Boolean = true
    ): GoogleSessionEvaluation = withContext(Dispatchers.IO) {
        val user = currentGoogleUser() ?: return@withContext GoogleSessionEvaluation(isVerifiedGoogle = false)

        var tokenRefreshed = false
        var hasAdminClaim = false
        try {
            val tokenResult = user.getIdToken(forceTokenRefresh).await()
            tokenRefreshed = true
            hasAdminClaim = tokenResult?.claims?.get("admin") == true
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.d(TAG, "Offline or transient ID token refresh skipped: ${e.message}")
            // Read cached token claims if available offline
            val cached = runCatching { user.getIdToken(false).await() }.getOrNull()
            hasAdminClaim = cached?.claims?.get("admin") == true
        }

        val hasAdminsDoc = if (!hasAdminClaim && firestore != null) {
            runCatching {
                firestore.collection("admins").document(user.uid).get().await().exists()
            }.getOrDefault(false)
        } else {
            false
        }

        val verifiedPrimaryEmail = user.email.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
        val isAdmin = hasAdminClaim || hasAdminsDoc || verifiedPrimaryEmail

        GoogleSessionEvaluation(
            isVerifiedGoogle = true,
            uid = user.uid,
            email = user.email,
            displayName = user.displayName,
            isAdmin = isAdmin,
            tokenRefreshed = tokenRefreshed,
            hasTrustedAdminAuthority = hasAdminClaim || hasAdminsDoc || verifiedPrimaryEmail
        )
    }

    suspend fun refreshTokenIfSignedIn(forceRefresh: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        val user = currentGoogleUser() ?: return@withContext false
        try {
            user.getIdToken(forceRefresh).await()
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.d(TAG, "Odświeżenie tokenu Google pominięte (offline/błąd): ${e.message}")
            false
        }
    }

    fun currentDiagnosticLabel(): String {
        val user = currentUser() ?: return "Wymagane logowanie Google"
        if (!isVerifiedGoogleUser(user)) {
            return if (user.isAnonymous) "Nieobsługiwana sesja anonimowa — wymagane konto Google"
            else "Niezweryfikowana sesja — wymagane logowanie Google"
        }
        return "Konto Google: ${user.email ?: user.displayName ?: user.uid}"
    }
}
