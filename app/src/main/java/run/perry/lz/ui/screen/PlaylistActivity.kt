package run.perry.lz.ui.screen

import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import org.koin.androidx.viewmodel.ext.android.viewModel
import run.perry.lz.R
import run.perry.lz.base.BaseActivity
import run.perry.lz.databinding.ActivityPlaylistBinding
import run.perry.lz.player.PlayerManager
import run.perry.lz.ui.adapter.MusicAdapter
import run.perry.lz.ui.adapter.withCacheStatus
import run.perry.lz.ui.components.TipsDialog
import run.perry.lz.ui.vm.PlaylistViewModel
import run.perry.lz.utils.collectLatestOnLifecycle
import run.perry.lz.utils.inflateStateView
import run.perry.lz.utils.playableUrl
import run.perry.lz.utils.showDynamicPopup
import run.perry.lz.utils.toMusicEntities
import run.perry.lz.utils.toastError
import run.perry.lz.utils.toastSuccess

class PlaylistActivity : BaseActivity<ActivityPlaylistBinding>({ ActivityPlaylistBinding.inflate(it) }) {

    private val rvAdapter by lazy { MusicAdapter(true) }
    private val mViewModel by viewModel<PlaylistViewModel>()

    override fun main() {

        initBar()
        initRecyclerView()

        rvAdapter.observePlayback(this)
        binding.fab.setOnClickListener {
            val index = rvAdapter.items.indexOfFirst { it.id == rvAdapter.playingId }
            if (index >= 0) binding.recyclerView.smoothScrollToPosition(index)
        }

        mViewModel.playlist.collectLatestOnLifecycle(this, Lifecycle.State.STARTED) { songs ->
            val list = songs.toMusicEntities().filter { it.url.playableUrl() != null }.withCacheStatus()
            rvAdapter.submitList(list)
            rvAdapter.stateView = inflateStateView(R.raw.lottie_empty, "暂无数据")
            binding.tvTitle.text = "$title(${list.size})"
        }
    }

    private fun initRecyclerView() {
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = rvAdapter
        rvAdapter.isStateViewEnable = true
        rvAdapter.stateView = inflateStateView(R.raw.lottie_loading)
        rvAdapter.addOnItemChildClickListener(R.id.ll_root) { adapter, view, position ->
            val item = rvAdapter.getItem(position)
            if (item == null) {
                "播放失败".toastError()
                return@addOnItemChildClickListener
            }
            PlayerManager.getController().play(item.id)
        }

        rvAdapter.addOnItemChildClickListener(R.id.ib_more) { adapter, view, position ->
            val item = rvAdapter.getItem(position)
            if (item == null) {
                "移除失败".toastError()
                return@addOnItemChildClickListener
            }
            view.showDynamicPopup(
                listOf("从列表移除" to {
                    PlayerManager.getController().delete(item.id) { "已移除".toastSuccess() }
                })
            )
        }
    }

    private fun initBar() {
        binding.apply {
            ibBack.setOnClickListener { backPressed() }
            ibMore.setOnClickListener {
                it.showDynamicPopup(
                    listOf(
                        "清空播放列表" to {
                            TipsDialog(this@PlaylistActivity).show {
                                content("是否确认清空播放列表？")
                                positive {
                                    PlayerManager.getController().clearPlaylist { "已清空".toastSuccess() }
                                }
                            }
                        }
                    )
                )
            }
            tvTitle.text = title
        }
    }
}