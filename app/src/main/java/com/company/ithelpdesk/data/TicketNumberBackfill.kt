// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.data

import com.company.ithelpdesk.di.ApplicationScope
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.domain.repository.TicketRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A ticket raised offline (or on a very slow connection) is saved without a number, because numbers
 * come from a server transaction. This watches the tickets this person can see and numbers any such
 * ticket once the phone is online: the requester's own app does it for their tickets, and every admin
 * app does it for open tickets, so a number arrives even if the requester never opens the app again.
 * Two phones trying at once is safe: the transaction re-reads the ticket and only one of them numbers it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class TicketNumberBackfill @Inject constructor(
    private val session: SessionManager,
    private val tickets: TicketRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private var started = false

    /** Ticket ids being numbered right now, so each snapshot does not start the same work again. */
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    fun start() {
        if (started) return
        started = true
        session.state
            .map { (it as? SessionState.Ready)?.profile }
            .distinctUntilChanged { a, b -> a?.uid == b?.uid && a?.role == b?.role }
            .flatMapLatest { profile ->
                when {
                    profile == null -> emptyFlow()
                    profile.role.isAdmin -> tickets.observeOpenTickets()
                    else -> tickets.observeMyTickets(profile.uid)
                }.catch { emit(emptyList()) }
            }
            .onEach { list -> list.filter(::needsNumber).forEach(::number) }
            .launchIn(scope)
    }

    private fun needsNumber(t: Ticket) = t.ticketNumber.isBlank() && t.id !in inFlight

    private fun number(t: Ticket) {
        if (!inFlight.add(t.id)) return
        scope.launch {
            try {
                // Offline the transaction fails: wait and try again for a while. After that, the next
                // snapshot (for example when the offline ticket finally syncs) or the next app start retries.
                repeat(MAX_ATTEMPTS) {
                    if (runCatching { tickets.assignMissingNumber(t.id) }.isSuccess) return@launch
                    delay(RETRY_PAUSE_MS)
                }
            } finally {
                inFlight.remove(t.id)
            }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 6
        const val RETRY_PAUSE_MS = 30_000L
    }
}
