package run.perry.lz.utils

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentTransaction
import androidx.lifecycle.Lifecycle
import kotlin.reflect.KClass

class FragmentSwitcher(
    private val activity: FragmentActivity,
    private val containerId: Int
) {
    private var current = activity.supportFragmentManager.fragments.lastOrNull {
        it.id == containerId && !it.isHidden
    }

    fun isCurrent(fragmentClass: KClass<out Fragment>): Boolean = current?.tag == fragmentClass.java.simpleName

    fun switchTo(fragmentClass: KClass<out Fragment>) {
        if (isCurrent(fragmentClass)) return
        val manager = activity.supportFragmentManager
        if (manager.isStateSaved) return
        val tag = fragmentClass.java.simpleName
        val fragment = manager.findFragmentByTag(tag)
            ?: manager.fragmentFactory.instantiate(activity.classLoader, fragmentClass.java.name)

        manager.beginTransaction()
            .setReorderingAllowed(true)
            .setTransition(FragmentTransaction.TRANSIT_FRAGMENT_FADE)
            .apply {
                current?.let {
                    hide(it)
                    setMaxLifecycle(it, Lifecycle.State.STARTED)
                }
                if (fragment.isAdded) show(fragment) else add(containerId, fragment, tag)
                setMaxLifecycle(fragment, Lifecycle.State.RESUMED)
            }
            .commit()
        current = fragment
    }
}
