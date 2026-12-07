package run.perry.lz.ui.vm

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import run.perry.lz.base.BaseViewModel
import run.perry.lz.base.IUiIntent
import run.perry.lz.data.room.LzDatabase
import run.perry.lz.data.room.entity.AlbumEntity
import run.perry.lz.data.room.entity.BannerEntity
import run.perry.lz.data.room.entity.MusicEntity
import run.perry.lz.data.room.stableTrackId
import run.perry.lz.domain.bean.Music
import run.perry.lz.domain.repository.ApiRepository
import run.perry.lz.ui.intent.AlbumIntent
import run.perry.lz.ui.state.AlbumState
import run.perry.lz.ui.state.AlbumUiState

class AlbumViewModel(
    private val api: ApiRepository,
    private val database: LzDatabase
) : BaseViewModel<AlbumState, AlbumIntent>() {
    private val albumDao = database.albumDao()
    private val musicDao = database.musicDao()

    val allBanner: StateFlow<List<BannerEntity>> = database.bannerDao().getAllBanner()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val allAlbumsSortedByYear: StateFlow<List<AlbumEntity>> = albumDao.getAllAlbumsSortedByYear()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    override suspend fun initUiState() = AlbumState(AlbumUiState.INIT)

    override suspend fun handleIntent(intent: IUiIntent) {
        if (intent is AlbumIntent.GetMusic) {
            requestAnyWithFlow(
                request = { api.music(intent.baseurl, intent.path) },
                success = { albums -> albums?.let { saveCatalog(it) } }
            )
        }
    }

    private suspend fun saveCatalog(catalog: List<Music?>) = withContext(Dispatchers.Default) {
        val albums = catalog.filterNotNull()
        if (catalog.isNotEmpty() && albums.isEmpty()) return@withContext
        val albumRows = albums.mapIndexed { index, album ->
            AlbumEntity(
                id = index + 1,
                name = album.name?.trim()?.substringAfter("-"),
                cover = album.cover,
                info = album.info,
                year = album.year,
                state = album.state
            )
        }
        val tracks = buildList {
            albums.zip(albumRows).forEach { (album, row) ->
                album.list.orEmpty().filterNotNull().forEach { track ->
                    val name = track.name?.trim()?.substringAfter("-")
                    add(
                        MusicEntity(
                            id = stableTrackId(row.name, name, track.artist, track.url, track.lrc),
                            name = name,
                            album = row.name,
                            artist = track.artist,
                            cover = album.cover,
                            url = track.url,
                            lrc = track.lrc,
                            state = track.state,
                            position = size
                        )
                    )
                }
            }
        }.distinctBy(MusicEntity::id)

        database.withTransaction {
            albumDao.clearAlbum()
            musicDao.clearMusic()
            albumDao.insertAlbum(albumRows)
            musicDao.insertMusic(tracks)
        }
    }
}
