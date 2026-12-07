package run.perry.lz.ui.state

import run.perry.lz.base.IUiState

data class LyricState(val lyricUiState: LyricUiState) : IUiState

sealed interface LyricUiState {
    val mediaId: String?

    data object Empty : LyricUiState {
        override val mediaId: String? = null
    }

    data class Loading(override val mediaId: String) : LyricUiState
    data class Ready(override val mediaId: String, val path: String) : LyricUiState
    data class Unavailable(override val mediaId: String) : LyricUiState
}
