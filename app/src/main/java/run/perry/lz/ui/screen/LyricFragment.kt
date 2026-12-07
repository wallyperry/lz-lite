package run.perry.lz.ui.screen

import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.flow.map
import org.koin.androidx.viewmodel.ext.android.viewModel
import run.perry.lz.R
import run.perry.lz.base.BaseFragment
import run.perry.lz.databinding.FragmentLyricBinding
import run.perry.lz.player.PlayerManager
import run.perry.lz.ui.intent.LyricIntent
import run.perry.lz.ui.state.LyricUiState
import run.perry.lz.ui.vm.LyricViewModel
import run.perry.lz.utils.asString
import run.perry.lz.utils.collectLatestOnLifecycle
import run.perry.lz.utils.getLrc
import java.io.File

class LyricFragment :
    BaseFragment<FragmentLyricBinding>({ FragmentLyricBinding.inflate(it) }) {

    private val mViewModel by viewModel<LyricViewModel>()

    override fun main() {

        binding.lrcView.run {
            setOnTapListener { _, _, _ -> (activity as? PlayerActivity)?.showPlayer() }
            setDraggable(true) { _, time ->
                val playState = PlayerManager.getController().playState.value
                if (playState.isPlaying || playState.isPausing) {
                    PlayerManager.getController().seekTo(time.toInt())
                    if (playState.isPausing) {
                        PlayerManager.getController().playPause()
                    }
                    return@setDraggable true
                }
                return@setDraggable false
            }
        }

        val controller = PlayerManager.getController()
        var requestedLyrics: Pair<String, String?>? = null
        var renderedState: LyricUiState? = null
        controller.currentSong.observe(viewLifecycleOwner) { song ->
            val lyrics = song?.let { it.mediaId to it.mediaMetadata.getLrc() }
            if (lyrics == requestedLyrics) return@observe
            requestedLyrics = lyrics
            renderedState = null
            binding.lrcView.loadLrc("")
            binding.lrcView.setLabel(if (song == null) R.string.lrc_no.asString else R.string.lrc_loading.asString)
            mViewModel.sendUiIntent(LyricIntent.GetLyric(song))
        }

        controller.playProgress.collectLatestOnLifecycle(viewLifecycleOwner, Lifecycle.State.STARTED) {
            binding.lrcView.run { if (hasLrc()) updateTime(it) }
        }

        mViewModel.uiStateFlow.map { it.lyricUiState }
            .collectLatestOnLifecycle(viewLifecycleOwner, Lifecycle.State.STARTED) { state ->
                if (state.mediaId != controller.currentSong.value?.mediaId || state == renderedState) {
                    return@collectLatestOnLifecycle
                }
                renderedState = state
                when (state) {
                    LyricUiState.Empty, is LyricUiState.Unavailable ->
                        binding.lrcView.setLabel(R.string.lrc_no.asString)
                    is LyricUiState.Loading -> binding.lrcView.setLabel(R.string.lrc_loading.asString)
                    is LyricUiState.Ready -> binding.lrcView.loadLrc(File(state.path))
                }
            }
    }
}
