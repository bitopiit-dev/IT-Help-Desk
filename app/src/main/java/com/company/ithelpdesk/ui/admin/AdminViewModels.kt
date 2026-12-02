// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.company.ithelpdesk.data.SessionManager
import com.company.ithelpdesk.domain.logic.AssetCsv
import com.company.ithelpdesk.domain.logic.SlaCalculator
import com.company.ithelpdesk.domain.logic.SlaRiskPredictor
import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.Category
import com.company.ithelpdesk.domain.model.Department
import com.company.ithelpdesk.domain.model.Priority
import com.company.ithelpdesk.domain.model.Role
import com.company.ithelpdesk.domain.model.SlaSettings
import com.company.ithelpdesk.domain.model.SlaState
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.domain.model.TicketStatus
import com.company.ithelpdesk.domain.model.UserPriority
import com.company.ithelpdesk.domain.model.UserProfile
import com.company.ithelpdesk.domain.repository.AssetRepository
import com.company.ithelpdesk.domain.repository.AuthRepository
import com.company.ithelpdesk.domain.repository.SettingsRepository
import com.company.ithelpdesk.domain.repository.TicketRepository
import com.company.ithelpdesk.domain.repository.UserRepository
import com.company.ithelpdesk.util.userMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shared message plumbing for the admin screens. */
abstract class AdminBaseViewModel : ViewModel() {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }
    protected fun setMessage(msg: String) { _message.value = msg }

    protected fun action(success: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (success != null) _message.value = success
            } catch (e: Exception) {
                _message.value = e.userMessage()
            }
        }
    }
}

// ---------- People & approvals ----------

enum class PeopleTab(val label: String) { PENDING("Pending"), USERS("Users"), ADMINS("Admins"), BLOCKED("Blocked") }

data class PeopleUi(
    val loading: Boolean = true,
    val error: String? = null,
    val all: List<UserProfile> = emptyList(),
) {
    fun list(tab: PeopleTab): List<UserProfile> = when (tab) {
        PeopleTab.PENDING -> all.filter { it.isPending }.sortedByDescending { it.createdAt }
        PeopleTab.USERS -> all.filter { it.isActive && it.isApproved && !it.role.isAdmin }
        PeopleTab.ADMINS -> all.filter { it.isActive && it.isApproved && it.role.isAdmin }
        PeopleTab.BLOCKED -> all.filter { it.isBlocked }
    }
    val pendingCount: Int get() = all.count { it.isPending }
}

@HiltViewModel
class PeopleViewModel @Inject constructor(
    private val users: UserRepository,
    private val auth: AuthRepository,
    private val ticketRepo: TicketRepository,
    session: SessionManager,
) : AdminBaseViewModel() {
    val me: UserProfile = session.requireProfile()

    val ui: StateFlow<PeopleUi> = users.observeAllUsers()
        .map { PeopleUi(loading = false, all = it) }
        .catch { emit(PeopleUi(loading = false, error = it.userMessage())) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PeopleUi())

    fun observeUserTickets(uid: String): Flow<List<Ticket>> = ticketRepo.observeMyTickets(uid)

    fun setUserPriority(u: UserProfile, priority: UserPriority) {
        if (!me.isSuperAdmin) {
            setMessage("Only Super Admin can change user priority.")
            return
        }
        action("${u.firstName}'s priority updated to ${priority.label} ${priority.emoji}") {
            users.setUserPriority(u.uid, priority)
        }
    }

    fun approve(u: UserProfile) = action("${u.firstName} approved 🎉") { users.approve(u, me) }
    fun decline(u: UserProfile) = action("Request from ${u.firstName} declined") { users.decline(u, me) }
    fun approveAll() {
        val pending = ui.value.list(PeopleTab.PENDING)
        action("${pending.size} people approved 🎉") { pending.forEach { users.approve(it, me) } }
    }
    fun setRole(u: UserProfile, role: Role) {
        if (u.isSuperAdmin) {
            setMessage("${u.firstName} is permanent Super Admin and cannot be demoted.")
            return
        }
        action("${u.firstName} is now ${role.label}") { users.setRole(u.uid, role) }
    }
    fun setActive(u: UserProfile, active: Boolean) {
        if (!active && u.isSuperAdmin) {
            setMessage("${u.firstName} is permanent Super Admin and cannot be blocked.")
            return
        }
        action(if (active) "${u.firstName} reactivated" else "${u.firstName} blocked") {
            if (active) users.approve(u, me) else users.setActive(u.uid, false)
        }
    }
    fun resetPassword(u: UserProfile) {
        if (u.email.isBlank()) {
            setMessage("User has no email address.")
            return
        }
        action("Password reset link sent to ${u.email}") {
            auth.sendPasswordReset(u.email)
        }
    }
    fun updateUserProfile(
        u: UserProfile,
        name: String,
        employeeId: String,
        department: String,
        phone: String,
        location: String,
        extraFields: Map<String, String>,
    ) {
        action("Profile updated for ${name.ifBlank { u.firstName }} ✅") {
            users.updateUserProfile(u.uid, name, employeeId, department, phone, location, extraFields)
        }
    }
}

// ---------- Ticket queue ----------

enum class QueueTab(val label: String) { UNASSIGNED("Unassigned"), MINE("Mine"), ALL("All open"), CLOSED("Closed") }

enum class QueueSort(val label: String) { PRIORITY("Priority"), RISK("Risk"), SLA("SLA due"), OLDEST("Oldest"), NEWEST("Newest") }

data class QueueFilters(
    val priority: Priority? = null,
    val category: String? = null,
    val status: TicketStatus? = null,
    val sla: SlaState? = null,
    val assignee: String? = null,
) {
    val isEmpty get() = this == QueueFilters()
}

data class QueueUi(
    val loading: Boolean = true,
    val error: String? = null,
    val tab: QueueTab = QueueTab.UNASSIGNED,
    val sort: QueueSort = QueueSort.PRIORITY,
    val filters: QueueFilters = QueueFilters(),
    val query: String = "",
    val tickets: List<Ticket> = emptyList(),
    val counts: Map<QueueTab, Int> = emptyMap(),
    val categories: List<String> = emptyList(),
    val assignees: List<Pair<String, String>> = emptyList(),
    val now: Long = System.currentTimeMillis(),
)

private sealed interface QLoad {
    data object Loading : QLoad
    data class Data(val open: List<Ticket>, val closed: List<Ticket>) : QLoad
    data class Failed(val message: String) : QLoad
}

private data class QueueControls(val tab: QueueTab, val sort: QueueSort, val filters: QueueFilters, val query: String)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class QueueViewModel @Inject constructor(
    repo: TicketRepository,
    session: SessionManager,
) : ViewModel() {
    private val myUid = session.requireProfile().uid
    private val refresh = MutableStateFlow(0)
    private val controls = MutableStateFlow(QueueControls(QueueTab.UNASSIGNED, QueueSort.PRIORITY, QueueFilters(), ""))

    private val clock = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000)
        }
    }

    private val load = refresh.flatMapLatest {
        combine(repo.observeOpenTickets(), repo.observeRecentClosed()) { o, c -> QLoad.Data(o, c) as QLoad }
            .onStart { emit(QLoad.Loading) }
            .catch { emit(QLoad.Failed(it.userMessage())) }
    }

    val ui: StateFlow<QueueUi> = combine(load, controls, clock) { l, c, now ->
        when (l) {
            QLoad.Loading -> QueueUi(loading = true, tab = c.tab, sort = c.sort, filters = c.filters, query = c.query)
            is QLoad.Failed -> QueueUi(loading = false, error = l.message, tab = c.tab, sort = c.sort, filters = c.filters, query = c.query)
            is QLoad.Data -> {
                fun source(tab: QueueTab) = when (tab) {
                    QueueTab.UNASSIGNED -> l.open.filter { it.assigneeId == null }
                    QueueTab.MINE -> l.open.filter { it.assigneeId == myUid }
                    QueueTab.ALL -> l.open
                    QueueTab.CLOSED -> l.closed
                }
                val f = c.filters
                val q = c.query.trim()
                val filtered = source(c.tab)
                    .filter { f.priority == null || it.priority == f.priority }
                    .filter { f.category == null || it.category == f.category }
                    .filter { f.status == null || it.status == f.status }
                    .filter { f.sla == null || SlaCalculator.evaluate(it, now) == f.sla }
                    .filter { f.assignee == null || it.assigneeId == f.assignee }
                    .filter {
                        q.isEmpty() || it.title.contains(q, true) || it.displayNumber.contains(q, true) ||
                            it.requesterName.contains(q, true) || it.department.contains(q, true)
                    }
                val openByAssignee = l.open.mapNotNull { it.assigneeId }.groupingBy { it }.eachCount()
                val sorted = when (c.sort) {
                    QueueSort.PRIORITY -> filtered.sortedWith(compareByDescending<Ticket> { it.priority.rank }.thenBy { it.createdAt })
                    QueueSort.RISK -> filtered.sortedWith(
                        compareByDescending<Ticket> { SlaRiskPredictor.predict(it, now, openByAssignee[it.assigneeId] ?: 0).score }
                            .thenBy { SlaCalculator.remainingMs(it, now) ?: Long.MAX_VALUE },
                    )
                    QueueSort.SLA -> filtered.sortedBy { SlaCalculator.remainingMs(it, now) ?: Long.MAX_VALUE }
                    QueueSort.OLDEST -> filtered.sortedBy { it.createdAt }
                    QueueSort.NEWEST -> filtered.sortedByDescending { it.createdAt }
                }
                val everything = l.open + l.closed
                QueueUi(
                    loading = false,
                    tab = c.tab,
                    sort = c.sort,
                    filters = c.filters,
                    query = c.query,
                    tickets = sorted,
                    counts = QueueTab.entries.associateWith { source(it).size },
                    categories = everything.map { it.category }.filter { it.isNotBlank() }.distinct().sorted(),
                    assignees = everything.mapNotNull { t -> t.assigneeId?.let { it to (t.assigneeName ?: "?") } }.distinctBy { it.first },
                    now = now,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QueueUi())

    fun setTab(tab: QueueTab) = controls.update { it.copy(tab = tab) }
    fun setSort(sort: QueueSort) = controls.update { it.copy(sort = sort) }
    fun setQuery(q: String) = controls.update { it.copy(query = q) }
    fun setFilters(block: QueueFilters.() -> QueueFilters) = controls.update { it.copy(filters = it.filters.block()) }
    fun clearFilters() = controls.update { it.copy(filters = QueueFilters()) }
    fun showAssignee(uid: String) = controls.update { it.copy(tab = QueueTab.ALL, filters = QueueFilters(assignee = uid)) }
    fun refresh() { refresh.value++ }
}

// ---------- Settings ----------

@HiltViewModel
class AdminSettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
) : AdminBaseViewModel() {
    val categories: StateFlow<List<Category>?> = settings.observeCategories()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val departments: StateFlow<List<Department>?> = settings.observeDepartments()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sla: StateFlow<SlaSettings?> = settings.observeSla()
        .catch { emit(SlaSettings.DEFAULT) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveCategory(c: Category) = action("Saved ${c.name}") { settings.saveCategory(c) }
    fun deleteCategory(c: Category) = action("Deleted ${c.name}") { settings.deleteCategory(c.id) }
    fun importDefaults() = action("Default categories added") { settings.addDefaultCategories() }
    fun addItemRequest() = action("Added Item Request") {
        settings.saveCategory(Category.DEFAULTS.first { it.id == Category.ITEM_REQUEST_ID })
    }

    fun addDepartment(name: String) {
        if (name.isBlank()) return
        action("Added ${name.trim()}") { settings.saveDepartment(name) }
    }
    fun deleteDepartment(d: Department) = action("Deleted ${d.name}") { settings.deleteDepartment(d.id) }

    fun saveSla(s: SlaSettings) = action("SLA targets saved. They apply to new tickets.") { settings.saveSla(s) }
}

// ---------- Assets ----------

@HiltViewModel
class AssetViewModel @Inject constructor(
    private val assets: AssetRepository,
    private val tickets: TicketRepository,
    session: SessionManager,
) : AdminBaseViewModel() {
    private val me: UserProfile = session.requireProfile()

    val assetList: StateFlow<List<Asset>?> = assets.observeAssets()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(asset: Asset) = action("Saved asset ${asset.tag}") { assets.save(asset, me) }

    fun markMaintenanceDone(asset: Asset) =
        action("Maintenance marked done for ${asset.tag}") {
            assets.save(com.company.ithelpdesk.domain.logic.MaintenancePlanner.markDone(asset, System.currentTimeMillis()), me)
        }

    fun importCsv(text: String) {
        viewModelScope.launch {
            try {
                val result = AssetCsv.parse(text)
                if (result.assets.isEmpty()) {
                    setMessage(result.errors.firstOrNull() ?: "No valid asset rows found.")
                    return@launch
                }
                val imported = assets.importAssets(result.assets, me)
                val skipped = result.errors.size
                setMessage(
                    if (skipped == 0) "Imported $imported assets"
                    else "Imported $imported assets · $skipped rows skipped",
                )
            } catch (e: Exception) {
                setMessage(e.userMessage())
            }
        }
    }

    fun history(asset: Asset): Flow<List<Ticket>> = tickets.observeTicketsByAsset(asset.id, asset.tag)
}

// ---------- TV dashboard ----------

data class TvDashboardUi(
    val loading: Boolean = true,
    val open: Int = 0,
    val critical: Int = 0,
    val breached: Int = 0,
    val atRisk: Int = 0,
    val highRisk: Int = 0,
    val inProgress: Int = 0,
    val newToday: Int = 0,
    val resolvedToday: Int = 0,
    val focus: List<Ticket> = emptyList(),
)

@HiltViewModel
class TvDashboardViewModel @Inject constructor(
    tickets: TicketRepository,
) : ViewModel() {
    val ui: StateFlow<TvDashboardUi> = combine(
        tickets.observeOpenTickets(),
        tickets.observeRecentClosed(100),
    ) { open, closed ->
        val now = System.currentTimeMillis()
        val dayStart = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Dhaka"))
            .atStartOfDay(java.time.ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli()
        val openByAssignee = open.mapNotNull { it.assigneeId }.groupingBy { it }.eachCount()
        fun riskScore(t: Ticket) = SlaRiskPredictor.predict(t, now, openByAssignee[t.assigneeId] ?: 0).score
        val focus = open.sortedWith(
            compareByDescending<Ticket> { SlaCalculator.evaluate(it, now) == SlaState.BREACHED }
                .thenByDescending { riskScore(it) }
                .thenByDescending { it.priority.rank }
                .thenBy { SlaCalculator.remainingMs(it, now) ?: Long.MAX_VALUE },
        ).take(8)
        TvDashboardUi(
            loading = false,
            open = open.size,
            critical = open.count { it.priority == Priority.CRITICAL },
            breached = open.count { SlaCalculator.evaluate(it, now) == SlaState.BREACHED },
            atRisk = open.count { SlaCalculator.evaluate(it, now) == SlaState.AT_RISK },
            highRisk = open.count { SlaCalculator.evaluate(it, now) != SlaState.BREACHED && riskScore(it) >= 65 },
            inProgress = open.count { it.status == TicketStatus.IN_PROGRESS },
            newToday = open.count { it.createdAt >= dayStart },
            resolvedToday = closed.count { (it.resolvedAt ?: 0L) >= dayStart },
            focus = focus,
        )
    }.catch { emit(TvDashboardUi(loading = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TvDashboardUi())
}
