package run.perry.lz.ui.screen

import run.perry.lz.base.BaseActivity
import run.perry.lz.databinding.ActivitySettingBinding

class SettingActivity : BaseActivity<ActivitySettingBinding>({ ActivitySettingBinding.inflate(it) }) {
    override fun main() {
        initBar()
    }

    private fun initBar() {
        binding.ibBack.setOnClickListener { backPressed() }
    }
}