package run.perry.lz.base

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.viewbinding.ViewBinding
import run.perry.lz.R
import run.perry.lz.ui.components.LoadingDialog
import run.perry.lz.utils.ActivityManager

abstract class BaseActivity<VB : ViewBinding>(val block: (LayoutInflater) -> VB) : AppCompatActivity() {

    private var _binding: VB? = null
    protected val binding: VB get() = requireNotNull(_binding) { "The property of binding has been destroyed." }

    protected open val darkSystemBarIcons: Boolean = true
    protected open val statusBarStyle: SystemBarStyle get() = navigationBarStyle

    private val navigationBarStyle: SystemBarStyle
        get() = if (darkSystemBarIcons) {
            SystemBarStyle.light(Color.TRANSPARENT, 0x99000000.toInt())
        } else {
            SystemBarStyle.dark(Color.TRANSPARENT)
        }

    protected abstract fun main()
    protected val loadingDialog by lazy { LoadingDialog(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = statusBarStyle, navigationBarStyle = navigationBarStyle)
        _binding = block(layoutInflater)
        ActivityManager.addActivity(this)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                backPressed()
            }
        })
        val content = FrameLayout(this).apply {
            setBackgroundColor(getColor(R.color.white))
            addView(binding.root, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        ViewCompat.setOnApplyWindowInsetsListener(content) { _, windowInsets ->
            val safeArea = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val imeBottom = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            applySafeInsets(content, Insets.of(safeArea.left, safeArea.top, safeArea.right,
                maxOf(safeArea.bottom, imeBottom)))
            WindowInsetsCompat.CONSUMED
        }
        content.doOnAttach { ViewCompat.requestApplyInsets(it) }
        setContentView(content)
        main()
    }

    protected open fun applySafeInsets(content: FrameLayout, insets: Insets) {
        content.setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    protected open fun backPressed() {
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        _binding = null
        ActivityManager.removeActivity(this)
    }
}