package run.perry.lz.ui.screen

import android.content.Intent
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup.MarginLayoutParams
import android.widget.FrameLayout
import androidx.activity.SystemBarStyle
import androidx.core.graphics.Insets
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import org.koin.androidx.viewmodel.ext.android.viewModel
import run.perry.lz.R
import run.perry.lz.base.BaseActivity
import run.perry.lz.databinding.ActivityMusicBinding
import run.perry.lz.player.PlayerManager
import run.perry.lz.ui.adapter.MusicAdapter
import run.perry.lz.ui.adapter.withCacheStatus
import run.perry.lz.ui.components.TipsDialog
import run.perry.lz.ui.vm.MusicViewModel
import run.perry.lz.utils.asDimenPx
import run.perry.lz.utils.asString
import run.perry.lz.utils.collectLatestOnLifecycle
import run.perry.lz.utils.dp
import run.perry.lz.utils.inflateStateView
import run.perry.lz.utils.playableUrl
import run.perry.lz.utils.setMargin
import run.perry.lz.utils.showDynamicPopup
import run.perry.lz.utils.toMediaItem
import run.perry.lz.utils.toMediaItems
import run.perry.lz.utils.toastError
import run.perry.lz.utils.toastSuccess
import kotlin.math.abs

class MusicActivity : BaseActivity<ActivityMusicBinding>({ ActivityMusicBinding.inflate(it) }) {

    private val mName by lazy { intent.getStringExtra("name").orEmpty() }
    private val mCover by lazy { intent.getStringExtra("cover").orEmpty() }
    private val mInfo by lazy { intent.getStringExtra("info").orEmpty() }
    private val mYear by lazy { intent.getStringExtra("year").orEmpty() }

    private val mViewModel by viewModel<MusicViewModel>()
    private val rvAdapter by lazy { MusicAdapter() }

    override fun main() {
        initBar()
        initRecyclerView()

        rvAdapter.observePlayback(this)
        binding.viewPlayAll.llPlayAll.isEnabled = false
        mViewModel.musicsByAlbum(mName).collectLatestOnLifecycle(this, Lifecycle.State.STARTED) { tracks ->
            val list = tracks.withCacheStatus()
            rvAdapter.submitList(list)
            rvAdapter.stateView = inflateStateView(R.raw.lottie_empty, "暂无数据")
            binding.viewPlayAll.llPlayAll.isEnabled = list.any { it.url.playableUrl() != null }
            binding.viewPlayAll.tvPlayAllCount.text = if (list.isEmpty()) "" else "（${list.size}）"
        }
    }

    private fun playAlbum(items: List<MediaItem>, selected: MediaItem) {
        PlayerManager.getController().replaceAll(items, selected) {
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !isFinishing) {
                startActivity(Intent(this, PlayerActivity::class.java))
            }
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
            playAlbum(rvAdapter.items.toMediaItems(), item)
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

    override val statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)

    override fun applySafeInsets(content: FrameLayout, insets: Insets) {
        super.applySafeInsets(content, Insets.of(insets.left, 0, insets.right, insets.bottom))
        val toolbarHeight = R.dimen.dp50.asDimenPx + insets.top
        binding.run {
            toolbar.updateLayoutParams { height = toolbarHeight }
            toolbar1.updateLayoutParams { height = toolbarHeight }
            rlTitle.updateLayoutParams<MarginLayoutParams> { topMargin = insets.top }
            jukeboxLayout.jukebox.updateLayoutParams { height = (100 + 16 + 32).dp + toolbarHeight }
            jukeboxLayout.cvCover.setMargin(16.dp, 16.dp + toolbarHeight, 16.dp, 32.dp)
        }
    }

    private fun initBar() {
        binding.run {
            tvTitle.text = title
            toolbar1.background.alpha = 0

            appBarLayout.addOnOffsetChangedListener { l, i ->
                val range = l.totalScrollRange
                val alpha = if (range > 0) (255f * abs(i) / range).toInt().coerceAtMost(255) else 0
                toolbar1.background.alpha = alpha
                if (alpha > 170) {
                    tvTitle.text = mName.trim().substringAfter("-")
                } else {
                    tvTitle.text = R.string.menu_album.asString
                }
            }

            jukeboxLayout.apply {
                tvName.text = mName.trim().substringAfter("-")
                tvYear.text = if (mYear.isEmpty() || mYear == "9999") "未知年份" else mYear
                tvInfo.text = mInfo.ifBlank { "暂无详情" }
                ivCover.load(mCover)
                jukebox.setBackgroundCover(mCover, 300)

                tvInfo.setOnClickListener {
                    TipsDialog(this@MusicActivity).show {
                        title(mName.trim().substringAfter("-"))
                        content(mInfo.ifBlank { "暂无详情" }, Gravity.START)
                        hidePositive()
                        negative("好的")
                    }
                }
            }

            ibBack.setOnClickListener { backPressed() }
            ibMore.setOnClickListener {
                it.showDynamicPopup(
                    listOf(
                        "全部添加到播放列表" to {
                            val items = rvAdapter.items.toMediaItems()
                            if (items.isEmpty()) {
                                "暂无可播放的歌曲".toastError()
                            } else {
                                PlayerManager.getController().addAll(items) { "已添加".toastSuccess() }
                            }
                        }
                    )
                )
            }

            viewPlayAll.llPlayAll.setOnClickListener {
                val items = rvAdapter.items.toMediaItems()
                val first = items.firstOrNull()
                if (first == null) {
                    "暂无可播放的歌曲".toastError()
                } else {
                    playAlbum(items, first)
                }
            }
        }
    }
}