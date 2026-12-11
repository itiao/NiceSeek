package io.github.nodyssey.ui.viewer

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One completed gallery write with a unique completion [id] and its start order [requestSequence].
 * Keeping both lets presentation preserve every result even when concurrent saves finish out of order.
 */
@Immutable
data class ImageSaveEvent(
    val id: Long,
    val outcome: SaveOutcome,
    val requestSequence: Long = id,
)

/**
 * Owns gallery-save side effects beyond the composition and retains results until the viewer presents
 * them. The ViewModel-owned save jobs outlive composition changes, and in-flight URLs are tracked
 * independently so repeated taps cannot start duplicate writes.
 */
class ImageViewerViewModel(
    private val saver: ImageGallerySaver,
) : ViewModel() {
    private var nextRequestSequence = 0L
    private var nextEventId = 0L
    private val _savingUrls = MutableStateFlow<Set<String>>(emptySet())

    /** URLs currently being written to the gallery. */
    val savingUrls: StateFlow<Set<String>> = _savingUrls.asStateFlow()
    private val _saveEvents = MutableStateFlow<List<ImageSaveEvent>>(emptyList())

    /** Completed writes waiting to be presented by the viewer. */
    val saveEvents: StateFlow<List<ImageSaveEvent>> = _saveEvents.asStateFlow()

    fun save(url: String) {
        val previous = _savingUrls.getAndUpdate { it + url }
        if (url in previous) return
        val requestSequence = ++nextRequestSequence
        viewModelScope.launch {
            try {
                val outcome = saver.save(url)
                val event = ImageSaveEvent(
                    id = ++nextEventId,
                    outcome = outcome,
                    requestSequence = requestSequence,
                )
                _saveEvents.update { it + event }
            } finally {
                _savingUrls.update { it - url }
            }
        }
    }

    /** Removes one completed result after the viewer has presented it. */
    fun consumeSaveEvent(id: Long) {
        _saveEvents.update { events -> events.filterNot { it.id == id } }
    }

    companion object {
        /*
         * Takes the saver as a parameter instead of reading APPLICATION_KEY from CreationExtras:
         * Navigation 3's ViewModelStoreNavEntryDecorator does not supply that key, so the lookup
         * crashed on every open. It was the Android context that used to arrive this way; since step
         * D1 the thing that needs one is `rememberImageGallerySaver`, and the route reads it.
         */
        fun factory(saver: ImageGallerySaver): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { ImageViewerViewModel(saver) }
            }
    }
}
