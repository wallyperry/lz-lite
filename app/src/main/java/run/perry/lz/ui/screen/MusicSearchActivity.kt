package run.perry.lz.ui.screen

import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import org.koin.androidx.viewmodel.ext.android.viewModel
import run.perry.lz.R
import run.perry.lz.base.BaseActivity
import run.perry.lz.databinding.ActivitySearchMusicBinding
import run.perry.lz.player.PlayerManager
import run.perry.lz.ui.adapter.MusicAdapter
import run.perry.lz.ui.adapter.withCacheStatus
import run.perry.lz.ui.vm.MusicSearchViewModel
import run.perry.lz.utils.collectLatestOnLifecycle
import run.perry.lz.utils.inflateStateView
import run.perry.lz.utils.showDynamicPopup
import run.perry.lz.utils.toMediaItem
import run.perry.lz.utils.toastError
import run.perry.lz.utils.toastSuccess

class MusicSearchActivity : BaseActivity<ActivitySearchMusicBinding>({ ActivitySearchMusicBinding.inflate(it) }) {

    private val mKeyword by lazy { intent.getStringExtra("keyword").orEmpty() }

    private val mViewModel by viewModel<MusicSearchViewModel>()
    private val rvAdapter by lazy { MusicAdapter(showAlbum = true) }

    override fun main() {
        initBar()
        initRecyclerView()

        rvAdapter.observePlayback(this)
        mViewModel.searchMusic(mKeyword).collectLatestOnLifecycle(this, Lifecycle.State.STARTED) { tracks ->
            val list = tracks.withCacheStatus()
            rvAdapter.submitList(list)
            rvAdapter.stateView = inflateStateView(R.raw.lottie_empty, "暂无搜索结果")
            binding.tvTitle.text = "找到${list.size}条结果"
        }
    }

    private fun initRecyclerView() {
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = rvAdapter
        rvAdapter.isStateViewEnable = true
        rvAdapter.stateView = inflateStateView(R.raw.lottie_loading)
        rvAdapter.addOnItemChildClickListener(R.id.ll_root) { adapter, view, position ->
            val item = rvAdapter.getItem(position)?.toMediaItem()
            if (item == null) {
                "该歌曲没有可播放的音源".toastError()
                return@addOnItemChildClickListener
            }
            PlayerManager.getController().addAndPlay(item) {
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !isFinishing) {
                    startActivity(Intent(this, PlayerActivity::class.java))
                }
            }
        }

        rvAdapter.addOnItemChildClickListener(R.id.ib_more) { adapter, view, position ->
            val item = rvAdapter.getItem(position)?.toMediaItem()
            if (item == null) {
                "该歌曲没有可播放的音源".toastError()
                return@addOnItemChildClickListener
            }
            view.showDynamicPopup(
                listOf("添加到播放列表" to {
                    PlayerManager.getController().add(item) { "已添加".toastSuccess() }
                })
            )
        }
    }

    private fun initBar() {
        binding.apply {
            ibBack.setOnClickListener { backPressed() }
            tvTitle.text = "搜索结果"
        }
    }
}