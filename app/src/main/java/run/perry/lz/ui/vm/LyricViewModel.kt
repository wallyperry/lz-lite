package run.perry.lz.ui.vm

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import run.perry.lz.base.BaseViewModel
import run.perry.lz.base.IUiIntent
import run.perry.lz.domain.repository.RawRepository
import run.perry.lz.ui.intent.LyricIntent
import run.perry.lz.ui.state.LyricState
import run.perry.lz.ui.state.LyricUiState
import run.perry.lz.utils.LrcCache
import run.perry.lz.utils.getLrc
import run.perry.lz.utils.playableUrl

class LyricViewModel(private val raw: RawRepository) : BaseViewModel<LyricState, LyricIntent>() {
    private var request: Job? = null

    override suspend fun initUiState() = LyricState(LyricUiState.Empty)

    override suspend fun handleIntent(intent: IUiIntent) {
        if (intent !is LyricIntent.GetLyric) return
        request?.cancelAndJoin()
        val item = intent.item
        if (item == null) {
            sendUiState { copy(LyricUiState.Empty) }
            return
        }

        sendUiState { copy(LyricUiState.Loading(item.mediaId)) }
        request = viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                try {
                    val url = item.mediaMetadata.getLrc().playableUrl()
                    val response = url?.let { raw.raw(it) }
                    val lyrics = if (response?.isSuccessful == true) {
                        response.body()?.use { it.string() }
                    } else {
                        response?.errorBody()?.close()
                        null
                    }
                    if (!lyrics.isNullOrBlank()) return@withContext LrcCache.saveLrcFile(item, lyrics).path
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Fall back to the lyrics saved for this track.
                }
                LrcCache.getLrcFilePath(item)
            }
            val state = if (path == null) LyricUiState.Unavailable(item.mediaId)
                else LyricUiState.Ready(item.mediaId, path)
            sendUiState { copy(state) }
        }
    }
}
