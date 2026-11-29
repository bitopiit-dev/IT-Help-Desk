// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.data

import com.company.ithelpdesk.domain.model.AuthUser
import com.company.ithelpdesk.domain.model.MfaRequiredException
import com.company.ithelpdesk.domain.model.TotpEnrollment
import com.company.ithelpdesk.domain.repository.AuthRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthMultiFactorException
import com.google.firebase.auth.MultiFactorResolver
import com.google.firebase.auth.TotpMultiFactorGenerator
import com.google.firebase.auth.TotpSecret
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val auth: FirebaseAuth,
) : AuthRepository {

    override val currentUser: AuthUser?
        get() = auth.currentUser?.let { AuthUser(it.uid, it.email ?: "") }

    override fun observeAuthUser(): Flow<AuthUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { a ->
            trySend(a.currentUser?.let { AuthUser(it.uid, it.email ?: "") })
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    private var pendingResolver: MultiFactorResolver? = null
    private var pendingSecret: TotpSecret? = null

    override suspend fun signIn(email: String, password: String) {
        try {
            auth.signInWithEmailAndPassword(email.trim(), password).await()
        } catch (e: FirebaseAuthMultiFactorException) {
            pendingResolver = e.resolver
            throw MfaRequiredException()
        }
    }

    override suspend fun completeMfaSignIn(code: String) {
        val resolver = checkNotNull(pendingResolver) { "No two-factor sign-in in progress" }
        val hint = resolver.hints.firstOrNull { it.factorId == TotpMultiFactorGenerator.FACTOR_ID }
            ?: error("No authenticator app is set up for this account")
        val assertion = TotpMultiFactorGenerator.getAssertionForSignIn(hint.uid, code.trim())
        resolver.resolveSignIn(assertion).await()
        pendingResolver = null
    }

    override suspend fun startTotpEnrollment(): TotpEnrollment {
        val user = checkNotNull(auth.currentUser) { "Not signed in" }
        val session = user.multiFactor.session.await()
        val secret = TotpMultiFactorGenerator.generateSecret(session).await()
        pendingSecret = secret
        return TotpEnrollment(
            secretKey = secret.sharedSecretKey,
            qrCodeUrl = secret.generateQrCodeUrl(user.email ?: user.uid, "BGL-IT Help"),
        )
    }

    override suspend fun confirmTotpEnrollment(code: String) {
        val user = checkNotNull(auth.currentUser) { "Not signed in" }
        val secret = checkNotNull(pendingSecret) { "Start 2FA setup first" }
        val assertion = TotpMultiFactorGenerator.getAssertionForEnrollment(secret, code.trim())
        user.multiFactor.enroll(assertion, "Authenticator app").await()
        pendingSecret = null
    }

    override suspend fun disableTotp() {
        val user = checkNotNull(auth.currentUser) { "Not signed in" }
        user.multiFactor.enrolledFactors
            .filter { it.factorId == TotpMultiFactorGenerator.FACTOR_ID }
            .forEach { user.multiFactor.unenroll(it).await() }
    }

    override fun isTotpEnrolled(): Boolean =
        auth.currentUser?.multiFactor?.enrolledFactors
            ?.any { it.factorId == TotpMultiFactorGenerator.FACTOR_ID } == true

    override suspend fun register(email: String, password: String): AuthUser {
        val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = checkNotNull(result.user) { "Registration failed" }
        return AuthUser(user.uid, user.email ?: email.trim())
    }

    override suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    override suspend fun updatePassword(newPassword: String) {
        val user = checkNotNull(auth.currentUser) { "Not signed in" }
        user.updatePassword(newPassword).await()
    }

    override fun signOut() = auth.signOut()
}
