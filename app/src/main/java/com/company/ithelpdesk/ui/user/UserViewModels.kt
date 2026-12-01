// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.user

import android.net.Uri
import android.os.Build
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.company.ithelpdesk.BuildConfig
import com.company.ithelpdesk.data.SessionManager
import com.company.ithelpdesk.data.SessionState
import com.company.ithelpdesk.domain.logic.SmartTriage
import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.AssetTags
import com.company.ithelpdesk.domain.model.Category
import com.company.ithelpdesk.domain.model.ContactMethod
import com.company.ithelpdesk.domain.model.DeviceInfo
import com.company.ithelpdesk.domain.model.Priority
import com.company.ithelpdesk.domain.model.SlaSettings
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.domain.model.TicketStatus
import com.company.ithelpdesk.domain.model.UserProfile
import com.company.ithelpdesk.domain.repository.AssetRepository
import com.company.ithelpdesk.domain.repository.SettingsRepository
import com.company.ithelpdesk.domain.repository.TicketRepository
import com.company.ithelpdesk.domain.repository.UserRepository
import com.company.ithelpdesk.domain.repository.WriteResult
import com.company.ithelpdesk.util.userMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MyTicketsUi(
    val loading: Boolean = true,
    val error: String? = null,
    val tickets: List<Ticket> = emptyList(),
) {
    val open get() = tickets.filter { it.status.isOpen }
    val done get() = tickets.filter { !it.status.isOpen }
    val needsMe get() = tickets.filter { it.status == TicketStatus.RESOLVED || it.status == TicketStatus.ON_HOLD_USER }
}

@HiltViewModel
class MyTicketsViewModel @Inject constructor(
    repo: TicketRepository,
    settings: SettingsRepository,
    private val session: SessionManager,
    private val users: UserRepository,
) : ViewModel() {
    val me: UserProfile = session.requireProfile()

    val profile: StateFlow<UserProfile> = session.state
        .filterIsInstance<SessionState.Ready>()
        .map { it.profile }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), me)

    private val _photoBusy = MutableStateFlow(false)
    val photoBusy: StateFlow<Boolean> = _photoBusy.asStateFlow()

    private val _photoMessage = MutableStateFlow<String?>(null)
    val photoMessage: StateFlow<String?> = _photoMessage.asStateFlow()

    fun consumePhotoMessage() { _photoMessage.value = null }

    fun setPhoto(uri: Uri) = photoAction("Profile photo updated 📸") { users.setPhoto(profile.value.uid, uri) }
    fun setPhotoBytes(bytes: ByteArray) = photoAction("Profile photo updated 📸") { users.setPhotoBytes(profile.value.uid, bytes) }
    fun removePhoto() = photoAction("Profile photo removed") { users.removePhoto(profile.value.uid) }

    private fun photoAction(success: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _photoBusy.value = true
            try {
                block()
                _photoMessage.value = success
            } catch (e: Exception) {
                _photoMessage.value = e.userMessage()
            } finally {
                _photoBusy.value = false
            }
        }
    }

    val ui: StateFlow<MyTicketsUi> = repo.observeMyTickets(me.uid)
        .map { MyTicketsUi(loading = false, tickets = it) }
        .catch { emit(MyTicketsUi(loading = false, error = it.userMessage())) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MyTicketsUi())

    val categories: StateFlow<List<Category>> = settings.observeCategories()
        .map { it.ifEmpty { Category.DEFAULTS } }
        .catch { emit(Category.DEFAULTS) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Category.DEFAULTS)
}

data class CreateTicketForm(
    val title: String = "",
    val description: String = "",
    val category: Category? = null,
    val subCategory: String = "",
    val priority: Priority = Priority.MEDIUM,
    val contactMethod: ContactMethod = ContactMethod.IN_APP,
    val assetTag: String = "",
    val asset: Asset? = null,
    val photos: List<Uri> = emptyList(),
    val submitting: Boolean = false,
    val progress: String? = null,
    val error: String? = null,
    val showErrors: Boolean = false,
) {
    val titleError get() = if (title.isBlank()) "Give the problem a short title" else null
    val descriptionError: String? get() = null
    val categoryError get() = if (category == null) "Choose a category" else null
    val isValid get() = titleError == null && descriptionError == null && categoryError == null
}

sealed interface CreateTicketEvent {
    data class Created(val ticketId: String, val queued: Boolean) : CreateTicketEvent
}

@HiltViewModel
class CreateTicketViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: TicketRepository,
    settings: SettingsRepository,
    private val assets: AssetRepository,
    private val session: SessionManager,
) : ViewModel() {

    companion object {
        const val MAX_PHOTOS = 4
    }

    private val preselect: String? = savedStateHandle.get<String>("category")?.takeIf { it.isNotBlank() }

    private val _form = MutableStateFlow(CreateTicketForm())
    val form: StateFlow<CreateTicketForm> = _form.asStateFlow()

    private val _event = MutableStateFlow<CreateTicketEvent?>(null)
    val event: StateFlow<CreateTicketEvent?> = _event.asStateFlow()

    val categories: StateFlow<List<Category>> = settings.observeCategories()
        .map { it.ifEmpty { Category.DEFAULTS } }
        .catch { emit(Category.DEFAULTS) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Category.DEFAULTS)

    val myTickets: StateFlow<List<Ticket>> = repo.observeMyTickets(session.requireProfile().uid)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val sla: StateFlow<SlaSettings> = settings.observeSla()
        .catch { emit(SlaSettings.DEFAULT) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SlaSettings.DEFAULT)

    init {
        if (preselect != null) {
            viewModelScope.launch {
                categories.collect { list ->
                    if (_form.value.category == null) {
                        list.firstOrNull { it.id == preselect || it.name == preselect }?.let { c ->
                            _form.update { it.copy(category = c) }
                        }
                    }
                }
            }
        }
    }

    fun update(block: CreateTicketForm.() -> CreateTicketForm) = _form.update { it.block().copy(error = null) }

    private var assetLookupJob: Job? = null

    fun setAssetTag(value: String, fromScan: Boolean = false) {
        val tag = if (fromScan) AssetTags.fromQr(value) else value.take(60)
        _form.update { form ->
            val keepAsset = form.asset?.takeIf { it.id == AssetTags.normalize(tag) }
            form.copy(assetTag = tag, asset = keepAsset, error = null)
        }
    }

    fun lookupAsset() {
        val tag = _form.value.assetTag
        assetLookupJob?.cancel()
        if (!AssetTags.isValid(tag)) {
            _form.update { it.copy(asset = null) }
            return
        }
        assetLookupJob = viewModelScope.launch {
            delay(400)
            val found = assets.getByTag(tag)
            _form.update { form ->
                if (AssetTags.normalize(form.assetTag) == AssetTags.normalize(tag)) form.copy(asset = found) else form
            }
        }
    }

    fun addPhotos(uris: List<Uri>) = _form.update { f ->
        f.copy(photos = (f.photos + uris).distinct().take(MAX_PHOTOS))
    }

    fun removePhoto(uri: Uri) = _form.update { it.copy(photos = it.photos - uri) }

    fun consumeEvent() { _event.value = null }

    fun submit() {
        val f = _form.value
        if (!f.isValid) {
            _form.update { it.copy(showErrors = true) }
            return
        }
        val me = session.requireProfile()
        viewModelScope.launch {
            _form.update { it.copy(submitting = true, error = null) }
            try {
                val id = repo.newTicketId()
                val attachments = f.photos.mapIndexed { index, uri ->
                    _form.update { it.copy(progress = "Adding photo ${index + 1} of ${f.photos.size}…") }
                    repo.saveImage(id, uri, me)
                }
                _form.update { it.copy(progress = "Sending to IT…") }
                val triage = SmartTriage.analyze(
                    title = f.title,
                    description = f.description,
                    selectedCategory = f.category?.name,
                    subCategory = f.subCategory,
                    assetType = f.asset?.type.orEmpty(),
                    categoryNames = categories.value.map { it.name },
                )
                val ticket = Ticket(
                    id = id,
                    title = f.title.trim(),
                    description = f.description.trim().ifBlank { f.title.trim() },
                    category = f.category!!.name,
                    subCategory = f.subCategory,
                    priority = f.priority,
                    requesterId = me.uid,
                    requesterName = me.name,
                    requesterPhone = me.phone,
                    requesterEmail = me.email,
                    department = me.department,
                    location = f.asset?.location?.ifBlank { me.location } ?: me.location,
                    attachments = attachments,
                    deviceInfo = DeviceInfo(
                        manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
                        model = Build.MODEL,
                        androidVersion = Build.VERSION.RELEASE,
                        appVersion = BuildConfig.VERSION_NAME,
                    ),
                    assetTag = f.asset?.tag ?: f.assetTag.trim(),
                    assetId = f.asset?.id ?: "",
                    assetName = f.asset?.displayName ?: "",
                    assetType = f.asset?.type ?: "",
                    contactMethod = f.contactMethod,
                    triageCategory = triage?.categoryName.orEmpty(),
                    triageSubCategory = triage?.subCategory.orEmpty(),
                    triagePriority = triage?.priority,
                    triageConfidence = triage?.confidence ?: 0,
                    triageReason = triage?.reason.orEmpty(),
                    triageTags = triage?.tags.orEmpty(),
                    triageTeam = triage?.team.orEmpty(),
                )
                val result = repo.createTicket(ticket, sla.value)
                _form.update { it.copy(submitting = false, progress = null) }
                _event.value = CreateTicketEvent.Created(id, queued = result == WriteResult.QUEUED)
            } catch (e: Exception) {
                _form.update { it.copy(submitting = false, progress = null, error = e.userMessage()) }
            }
        }
    }
}
