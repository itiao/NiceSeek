package io.github.nodyssey.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.nodyssey.core.ActiveSite
import io.github.nodyssey.core.Site
import io.github.nodyssey.data.ProfileRepository
import io.github.nodyssey.data.imagehost.ConfigProblem
import io.github.nodyssey.data.imagehost.CustomHostFields
import io.github.nodyssey.data.imagehost.HostedImage
import io.github.nodyssey.data.imagehost.ImageHostConfig
import io.github.nodyssey.data.imagehost.ImageHostEncryptionException
import io.github.nodyssey.data.imagehost.ImageHostError
import io.github.nodyssey.data.imagehost.ImageHostException
import io.github.nodyssey.data.imagehost.ImageHostProvider
import io.github.nodyssey.data.imagehost.ImageHostRepository
import io.github.nodyssey.data.imagehost.normalizedSiteUrl
import io.github.nodyssey.data.imagehost.sameImageHostOrigin
import io.github.nodyssey.data.session.SessionRepository
import io.github.nodyssey.di.AppContainer
import io.github.nodyssey.ui.resources.Res
import io.github.nodyssey.ui.resources.imagehost_connected_notice
import io.github.nodyssey.ui.resources.imagehost_deleted
import io.github.nodyssey.ui.resources.imagehost_error_account_changed
import io.github.nodyssey.ui.resources.imagehost_key_cleared
import io.github.nodyssey.ui.resources.imagehost_key_not_stored
import io.github.nodyssey.ui.resources.imagehost_key_saved
import io.github.nodyssey.ui.resources.imagehost_storage_error
import io.github.nodyssey.ui.resources.status_network_title
import io.github.plaza.core.net.SiteError
import io.github.plaza.core.net.SiteException
import io.github.plaza.core.runCatchingExceptCancellation
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder for 图床.
 *
 * The screen exists because NodeSeek has no image host of its own: the forum stores Markdown, and
 * every inline picture on it is a link to somewhere else. Which somewhere is the user's decision —
 * six of them are on offer, from the one the forum's own extension uses to a server they run
 * themselves — so this screen is a *connection*, not a preference. It says which host is selected,
 * takes the credential that host wants, and then shows what is stored on the other end, because a
 * connection nobody can see the far side of is just a checkmark.
 *
 * The token is never echoed back into the field after it is saved. [ImageHostUiState.credentialMask]
 * is what the screen shows; the real value stays in [storedConfig] here and in the settings store,
 * so a settings page left open on a desk does not display a working credential. Editing the address
 * without re-pasting the token is still allowed while the origin is unchanged — an empty token
 * field on save means "keep the one you have" only for that same server.
 */
class ImageHostViewModel(
    private val repository: ImageHostRepository,
    private val sessionRepository: SessionRepository? = null,
    private val profileRepository: ProfileRepository? = null,
    private val site: Site = ActiveSite.current,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        ImageHostUiState(supportsAutoConnect = site == Site.NODESEEK && repository.supportsNodeImageAutoConnect),
    )
    val uiState: StateFlow<ImageHostUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var selectJob: Job? = null
    private var connectJob: Job? = null

    // A write can outlive a switch away from a host and back to it.
    private var stateGeneration: Long = 0L

    /** Bind the gallery to the saved endpoint and credential, independent of unsaved edits. */
    private var storedConfig = ImageHostConfig(ImageHostProvider.DEFAULT)

    init {
        observeSelection()
    }

    fun selectProvider(provider: ImageHostProvider) {
        val state = _uiState.value
        if (!state.isLoading && provider == state.provider) return
        beginLoading()
        observeSelection(provider)
    }

    private fun observeSelection(requested: ImageHostProvider? = null) {
        selectJob?.cancel()
        selectJob = viewModelScope.launch {
            if (requested != null) {
                runCatchingExceptCancellation { repository.select(requested) }.onFailure {
                    _uiState.update { it.copy(message = AccountMessage.Info(Res.string.imagehost_storage_error)) }
                }
            }
            // Re-subscribe after the write so A -> B -> A loads A even if the store conflates B.
            // Only observe selection changes: config emissions would overwrite unsaved edits.
            repository.selected.distinctUntilChanged().collectLatest { provider ->
                load(provider)
            }
        }
    }

    fun updateSiteUrl(value: String) = _uiState.update { state ->
        val clearSecrets = state.provider == ImageHostProvider.CUSTOM &&
            state.siteUrlInput.isNotBlank() && !sameImageHostOrigin(state.siteUrlInput, value)
        state.copy(
            siteUrlInput = value,
            custom = if (clearSecrets) state.custom.copy(headerValue = "", formFields = "") else state.custom,
            problem = null,
        )
    }

    fun updateToken(value: String) =
        _uiState.update { it.copy(tokenInput = value, problem = null) }

    fun updateCustom(transform: (CustomHostFields) -> CustomHostFields) =
        _uiState.update { it.copy(custom = transform(it.custom), problem = null) }

    fun toggleCustomFields() =
        _uiState.update { it.copy(customFieldsExpanded = !it.customFieldsExpanded) }

    fun toggleManualKey() =
        _uiState.update { it.copy(manualKeyExpanded = !it.manualKeyExpanded) }

    fun expandManualKey() =
        _uiState.update { it.copy(manualKeyExpanded = true) }

    fun connectNodeImage() {
        val state = _uiState.value
        if (site != Site.NODESEEK || state.provider != ImageHostProvider.NODE_IMAGE ||
            !state.supportsAutoConnect || state.isConnectingNodeImage || state.isSaving
        ) {
            return
        }
        if (sessionRepository != null && !sessionRepository.state.value.isSignedIn) {
            _uiState.update { it.copy(message = AccountMessage.Failure(SiteError.LoginRequired)) }
            return
        }
        val startState = sessionRepository?.state?.value
        val startRevision = sessionRepository?.accountRevision
        val checkCurrent: () -> Unit = {
            if (sessionRepository != null && startState != null && startRevision != null) {
                val now = sessionRepository.state.value
                if (!now.isSignedIn ||
                    now.fingerprint != startState.fingerprint ||
                    sessionRepository.accountRevision != startRevision
                ) {
                    throw SessionChangedException()
                }
            }
        }
        connectJob?.cancel()
        val generation = ++stateGeneration
        refreshJob?.cancel()
        _uiState.update { it.copy(isConnectingNodeImage = true, isLoadingImages = false, problem = null, deleting = null) }
        connectJob = viewModelScope.launch {
            runCatchingExceptCancellation {
                val expectedUid = profileRepository?.let { it.selfUid.value ?: it.profile().uid }
                checkCurrent()
                val config = repository.connectNodeImage(expectedUid = expectedUid, checkCurrent = checkCurrent)
                checkCurrent()
                config
            }.onSuccess { config ->
                if (generation != stateGeneration) return@onSuccess
                if (_uiState.value.provider != ImageHostProvider.NODE_IMAGE) {
                    _uiState.update { it.copy(isConnectingNodeImage = false) }
                    return@onSuccess
                }
                val persisted = repository.config(ImageHostProvider.NODE_IMAGE).first()
                if (config.secret.isNotBlank() && persisted.secret != config.secret.trim()) {
                    storedConfig = persisted
                    _uiState.update {
                        it.copy(
                            isConnectingNodeImage = false,
                            connected = persisted.isConfigured,
                            credentialMask = persisted.secret.mask(),
                            problem = null,
                            deleting = null,
                            message = AccountMessage.Info(Res.string.imagehost_key_not_stored),
                        )
                    }
                    return@onSuccess
                }
                storedConfig = config
                _uiState.update {
                    it.copy(
                        isConnectingNodeImage = false,
                        isLoadingImages = false,
                        tokenInput = "",
                        manualKeyExpanded = false,
                        connected = true,
                        credentialMask = config.secret.mask(),
                        siteUrlInput = config.siteUrl,
                        problem = null,
                        deleting = null,
                        images = emptyList(),
                        imagesError = null,
                        message = AccountMessage.Info(Res.string.imagehost_connected_notice),
                    )
                }
                refresh()
            }.onFailure { throwable ->
                if (generation != stateGeneration) return@onFailure
                val message = when (throwable) {
                    is SessionChangedException -> AccountMessage.Info(Res.string.imagehost_error_account_changed)
                    is SiteException -> AccountMessage.Failure(throwable.error)
                    is ImageHostEncryptionException -> AccountMessage.Info(Res.string.imagehost_key_not_stored)
                    is ImageHostException -> AccountMessage.Info(throwable.error.messageRes())
                    else -> AccountMessage.Info(Res.string.status_network_title)
                }
                _uiState.update {
                    it.copy(
                        isConnectingNodeImage = false,
                        message = message,
                    )
                }
            }
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.busy || state.isConnectingNodeImage) return
        // A blank field means "unchanged", not "erase" — and only for the same server. Changing the
        // origin without pasting a new credential must not send the saved key to the new host.
        val token = state.tokenInput.trim().ifBlank {
            if (!state.provider.needsSiteUrl || sameImageHostOrigin(storedConfig.siteUrl, state.siteUrlInput)) {
                storedConfig.token
            } else {
                ""
            }
        }
        val config = state.toConfig(token)
        val problem = config.problem()
        if (problem != null) {
            _uiState.update { it.copy(problem = problem) }
            return
        }
        writeSettings({ repository.save(config) }) {
            storedConfig = config
            _uiState.update {
                it.copy(
                    isSaving = false,
                    tokenInput = if (it.tokenInput == state.tokenInput) "" else it.tokenInput,
                    manualKeyExpanded = false,
                    images = emptyList(),
                    connected = true,
                    message = AccountMessage.Info(Res.string.imagehost_key_saved),
                    credentialMask = config.secret.mask(),
                    siteUrlInput = if (it.siteUrlInput == state.siteUrlInput) config.siteUrl else it.siteUrlInput,
                    custom = if (it.custom == state.custom) config.custom else it.custom,
                    problem = null,
                )
            }
            refresh()
        }
    }

    fun requestDisconnect() = _uiState.update { it.copy(confirmingDisconnect = !it.busy) }

    fun dismissDisconnect() = _uiState.update { it.copy(confirmingDisconnect = false) }

    fun confirmDisconnect() {
        if (_uiState.value.busy || !_uiState.value.confirmingDisconnect) return
        val provider = _uiState.value.provider
        connectJob?.cancel()
        connectJob = null
        writeSettings({ repository.disconnect(provider) }) {
            storedConfig = ImageHostConfig(provider)
            val isCustom = provider == ImageHostProvider.CUSTOM
            _uiState.update {
                it.copy(
                    confirmingDisconnect = false,
                    isSaving = false,
                    isConnectingNodeImage = false,
                    connected = false,
                    credentialMask = null,
                    tokenInput = "",
                    // A custom host loses its whole record, so the fields on screen go with it —
                    // see [ImageHostSettings.disconnect]. Leaving the address and the paths sitting
                    // in the inputs of a host that no longer exists is how 断开 came to read as
                    // "nothing was deleted": the next 保存 would write the same host straight back.
                    siteUrlInput = if (isCustom) "" else it.siteUrlInput,
                    custom = if (isCustom) CustomHostFields() else it.custom,
                    images = emptyList(),
                    isLoadingImages = false,
                    imagesError = ImageHostError.NotConfigured,
                    deleting = null,
                    message = AccountMessage.Info(Res.string.imagehost_key_cleared),
                )
            }
        }
    }

    private fun writeSettings(write: suspend () -> Unit, onSuccess: () -> Unit) {
        val generation = ++stateGeneration
        refreshJob?.cancel()
        _uiState.update {
            it.copy(isSaving = true, isLoadingImages = false, deleting = null, confirmingDisconnect = false)
        }
        viewModelScope.launch {
            val failure = runCatchingExceptCancellation { write() }.exceptionOrNull()
            if (generation != stateGeneration) return@launch
            if (failure == null) {
                onSuccess()
            } else {
                val message = if (failure is ImageHostEncryptionException) {
                    Res.string.imagehost_key_not_stored
                } else {
                    Res.string.imagehost_storage_error
                }
                _uiState.update { it.copy(isSaving = false, message = AccountMessage.Info(message)) }
            }
        }
    }

    fun refresh() {
        val state = _uiState.value
        if (state.busy || state.deleting != null) return
        val config = storedConfig
        val blocker = when {
            !config.provider.browsable -> ImageHostError.Unsupported
            !config.isConfigured -> ImageHostError.NotConfigured
            else -> null
        }
        if (blocker != null) {
            _uiState.update { it.copy(images = emptyList(), imagesError = blocker) }
            return
        }
        val generation = stateGeneration
        _uiState.update { it.copy(isLoadingImages = true, imagesError = null) }
        refreshJob = viewModelScope.launch {
            val result = runCatchingExceptCancellation { repository.images(config) }
            if (generation != stateGeneration) return@launch
            _uiState.update {
                it.copy(
                    isLoadingImages = false,
                    images = result.getOrDefault(it.images),
                    imagesError = result.exceptionOrNull()?.toImageHostError(),
                )
            }
        }
    }

    fun requestDelete(item: HostedImage) = _uiState.update {
        if (it.busy || item !in it.images) it else it.copy(deleting = item)
    }

    fun dismissDelete() = _uiState.update { it.copy(deleting = null) }

    fun confirmDelete() {
        val state = _uiState.value
        if (state.busy) return
        val target = state.deleting ?: return
        val config = storedConfig
        val generation = stateGeneration
        // A list fetched during deletion could put the deleted image back.
        _uiState.update { it.copy(deleting = null, isLoadingImages = true) }
        viewModelScope.launch {
            val failure = runCatchingExceptCancellation { repository.delete(config, target) }.exceptionOrNull()
            if (generation != stateGeneration) return@launch
            _uiState.update { current ->
                current.copy(
                    isLoadingImages = false,
                    images = if (failure == null) current.images.filterNot { it.id == target.id } else current.images,
                    message = AccountMessage.Info(failure?.toImageHostError()?.messageRes() ?: Res.string.imagehost_deleted),
                )
            }
        }
    }

    fun consumeMessage() = _uiState.update { it.copy(message = null) }

    private fun beginLoading() {
        stateGeneration++
        refreshJob?.cancel()
        connectJob?.cancel()
        connectJob = null
        _uiState.update {
            it.copy(
                isLoading = true,
                isSaving = false,
                isConnectingNodeImage = false,
                confirmingDisconnect = false,
                deleting = null,
                isLoadingImages = false,
            )
        }
    }

    private suspend fun load(provider: ImageHostProvider) {
        if (!_uiState.value.isLoading) beginLoading()
        connectJob?.cancel()
        connectJob = null
        val config = repository.config(provider).first()
        storedConfig = config
        _uiState.update {
            it.copy(
                isLoading = false,
                provider = provider,
                siteUrlInput = config.siteUrl,
                // Blank, always: switching to a host shows whether it is connected, never with what.
                tokenInput = "",
                manualKeyExpanded = false,
                isConnectingNodeImage = false,
                connected = config.isConfigured,
                credentialMask = config.secret.mask(),
                custom = config.custom,
                problem = null,
                confirmingDisconnect = false,
                deleting = null,
                isLoadingImages = false,
                images = emptyList(),
                imagesError = null,
            )
        }
        refresh()
    }

    private class SessionChangedException : Exception()

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ImageHostViewModel(
                    repository = container.imageHostRepository,
                    sessionRepository = container.sessionRepository,
                    profileRepository = container.profileRepository,
                )
            }
        }
    }
}

data class ImageHostUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val provider: ImageHostProvider = ImageHostProvider.DEFAULT,
    val supportsAutoConnect: Boolean = false,
    val isConnectingNodeImage: Boolean = false,
    val manualKeyExpanded: Boolean = false,
    val siteUrlInput: String = "",
    val tokenInput: String = "",
    /** Whether what is *stored* for this host is complete enough to upload with. */
    val connected: Boolean = false,
    /** `cfbe……ac3f`, or null when this host holds no secret. Never the credential itself. */
    val credentialMask: String? = null,
    val custom: CustomHostFields = CustomHostFields(),
    /** The six extra fields only 自定义图床 has; collapsed until asked for. */
    val customFieldsExpanded: Boolean = false,
    /** Set when a save was refused, and cleared by the next keystroke. */
    val problem: ConfigProblem? = null,
    val confirmingDisconnect: Boolean = false,
    val isLoadingImages: Boolean = false,
    val images: List<HostedImage> = emptyList(),
    val imagesError: ImageHostError? = null,
    val deleting: HostedImage? = null,
    val message: AccountMessage? = null,
) {
    val busy: Boolean get() = isLoading || isSaving || isLoadingImages || isConnectingNodeImage

    val totalBytes: Long get() = images.sumOf { it.sizeBytes }

    /**
     * The inputs as a configuration.
     *
     * [token] is passed in rather than read from [tokenInput] because the stored one is not on this
     * object — the screen must not be handed a live credential just so it can be validated.
     */
    internal fun toConfig(token: String) = ImageHostConfig(
        provider = provider,
        siteUrl = siteUrlInput.normalizedSiteUrl(),
        token = token,
        custom = custom,
    )
}

internal fun Throwable.toImageHostError(): ImageHostError =
    (this as? ImageHostException)?.error ?: ImageHostError.Network

/** Enough of the token to tell two of them apart, and far too little to use. */
private fun String.mask(): String? = when {
    isBlank() -> null
    length <= MASK_EDGE * 2 -> "*".repeat(length)
    else -> "${take(MASK_EDGE)}……${takeLast(MASK_EDGE)}"
}

private const val MASK_EDGE = 4
