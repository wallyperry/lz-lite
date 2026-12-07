package run.perry.lz.ui.screen

import android.content.Intent
import android.widget.FrameLayout
import android.widget.SeekBar
import androidx.core.graphics.Insets
import run.perry.lz.R
import run.perry.lz.base.BaseActivity
import run.perry.lz.databinding.ActivityPlayerBinding
import run.perry.lz.player.PlayMode
import run.perry.lz.player.PlayState
import run.perry.lz.player.PlayerManager
import run.perry.lz.ui.components.SleepTimerSheet
import run.perry.lz.utils.FragmentSwitcher
import run.perry.lz.utils.asString
import run.perry.lz.utils.collectLatestOnLifecycle
import run.perry.lz.utils.gone
import run.perry.lz.utils.showDynamicPopup
import run.perry.lz.utils.toFormattedDuration
import run.perry.lz.utils.toMusicEntity
import run.perry.lz.utils.toastInfo
import run.perry.lz.utils.visible

class PlayerActivity : BaseActivity<ActivityPlayerBinding>({ ActivityPlayerBinding.inflate(it) }) {

    override val darkSystemBarIcons = false
    private var draggingProgress = false

    private lateinit var fragmentSwitcher: FragmentSwitcher

    override fun main() {
        initBar()

        fragmentSwitcher = FragmentSwitcher(this, R.id.player_content)
        if (!fragmentSwitcher.isCurrent(LyricFragment::class)) showPlayer()

        //循环模式
        binding.ibPlayMode.setOnClickListener {
            val mode = when (PlayerManager.getController().playMode.value) {
                PlayMode.Loop -> PlayMode.Shuffle
                PlayMode.Shuffle -> PlayMode.Single
                PlayMode.Single -> PlayMode.Loop
            }
            mode.nameRes.asString.toastInfo()
            PlayerManager.getController().setPlayMode(mode)
        }

        //上一曲
        binding.ibPrev.setOnClickListener { PlayerManager.getController().prev() }

        //播放&暂停
        binding.ibPlayPause.setOnClickListener { PlayerManager.getController().playPause() }

        //下一曲
        binding.ibNext.setOnClickListener { PlayerManager.getController().next() }

        //播放列表
        binding.ibPlaylist.setOnClickListener { startActivity(Intent(this, PlaylistActivity::class.java)) }

        binding.seekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) binding.tvTimeCurrent.text = progress.toLong().toFormattedDuration()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                draggingProgress = true
            }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                draggingProgress = false
                PlayerManager.getController().seekTo(binding.seekbar.progress)
            }

        })

        PlayerManager.getController().currentSong.observe(this) {
            it?.toMusicEntity()?.also { entity ->
                binding.tvName.text = entity.name.orEmpty().ifBlank { R.string.app_name.asString }
                binding.tvArtist.text = "${entity.artist} - ${entity.album}"
                binding.tvArtist.visible()
                binding.jukeboxLayout.setBackgroundCover(entity.cover.orEmpty(), 300)
            } ?: run {
                binding.tvName.text = R.string.app_name.asString
                binding.tvArtist.gone()
                binding.jukeboxLayout.setBackgroundResource(R.drawable.shape_jukebox_bg_default)
            }
        }

        PlayerManager.getController().songDuration.collectLatestOnLifecycle(this) {
            binding.tvTimeDuration.text = it.toFormattedDuration()
            binding.seekbar.max = it.toInt()
        }

        PlayerManager.getController().playProgress.collectLatestOnLifecycle(this) {
            if (draggingProgress) return@collectLatestOnLifecycle
            binding.tvTimeCurrent.text = it.toFormattedDuration()
            binding.seekbar.progress = it.toInt()
        }

        PlayerManager.getController().bufferedPosition.collectLatestOnLifecycle(this) {
            binding.seekbar.secondaryProgress = it.toInt()
        }

        PlayerManager.getController().playState.collectLatestOnLifecycle(this) {
            when (it) {
                PlayState.Idle -> setPlayButton(1)
                PlayState.Pause -> setPlayButton(1)
                PlayState.Playing -> setPlayButton(2)
                PlayState.Preparing -> setPlayButton(0)
            }
        }

        PlayerManager.getController().playMode.collectLatestOnLifecycle(this) {
            binding.ibPlayMode.setImageLevel(it.value)
        }
    }

    private fun setPlayButton(state: Int) {
        binding.ibPlayPause.contentDescription = getString(if (state == 1) R.string.action_play else R.string.action_pause)
        when (state) {
            0 -> {  //缓冲中
                binding.loading.visible()
                binding.ibPlayPause.visible()
                binding.ibPlayPause.setImageDrawable(null)
            }

            1 -> {  //暂停中
                binding.loading.gone()
                binding.ibPlayPause.visible()
                binding.ibPlayPause.setImageResource(R.drawable.ic_bar_play)
            }

            2 -> {  //播放中
                binding.loading.gone()
                binding.ibPlayPause.visible()
                binding.ibPlayPause.setImageResource(R.drawable.ic_bar_pause)
            }
        }
    }

    override fun applySafeInsets(content: FrameLayout, insets: Insets) {
        binding.playerControls.setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    private fun initBar() {
        binding.ibBack.setOnClickListener { backPressed() }
        binding.ibRight.setOnClickListener {
            it.showDynamicPopup(
                listOf(
                    "睡眠定时器" to {
                        SleepTimerSheet().show(supportFragmentManager, SleepTimerSheet.TAG)
                    }
                )
            )
        }
    }

    internal fun showLyrics() = fragmentSwitcher.switchTo(LyricFragment::class)

    internal fun showPlayer() = fragmentSwitcher.switchTo(PlayerFragment::class)

    override fun backPressed() {
        if (fragmentSwitcher.isCurrent(LyricFragment::class)) {
            showPlayer()
            return
        }
        super.backPressed()
    }
}