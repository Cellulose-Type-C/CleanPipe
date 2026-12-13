package org.cleanpipe.app.core.navigation

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import org.cleanpipe.app.R
import org.cleanpipe.videopage.PageLayer

/** Activity-scoped navigation. Only visited tabs are created; each keeps its own warm view hierarchy and detail stack. */
internal class RetainedTabNavigator(
    private val activity: FragmentActivity,
    savedInstanceState: Bundle?,
    private val videoPage: PageLayer?,
    private val onSelectionChanged: (AppTab, Boolean) -> Unit
) : AppNavigator {
    private val hostManager = activity.supportFragmentManager
    private val stacks = HashMap<AppTab, FragmentManager>()
    private val stackListeners = HashMap<AppTab, FragmentManager.OnBackStackChangedListener>()
    private var activeTab = AppTab.HOME
    private var changingSelection = false

    init {
        hostManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentCreated(fm: FragmentManager, fragment: Fragment, saved: Bundle?) {
                    val host = fragment as? TabHostFragment ?: return
                    attachStackListener(host.tab, host.childFragmentManager)
                }
            },
            true
        )
        AppTab.entries.forEach { tab ->
            val host = hostManager.findFragmentByTag(tab.tag()) as? TabHostFragment
            if (host != null && !host.isDetached) {
                attachStackListener(host.tab, host.childFragmentManager)
            }
        }
        val existing = AppTab.entries.firstNotNullOfOrNull { tab ->
            (hostManager.findFragmentByTag(tab.tag()) as? TabHostFragment)?.takeUnless { it.isHidden || it.isDetached }
        }
        activeTab = savedInstanceState?.getString(KEY_ACTIVE_TAB)?.let { name ->
            AppTab.entries.firstOrNull { it.name == name }
        } ?: existing?.tab ?: AppTab.HOME
        if (existing == null && hostManager.findFragmentByTag(activeTab.tag()) == null) {
            hostManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
            hostManager.beginTransaction()
                .add(R.id.fragment_holder, TabHostFragment(activeTab), activeTab.tag())
                .commitNow()
        }
        show(activeTab, animate = false)
        activity.onBackPressedDispatcher.addCallback(activity, ContentBackHandler())
    }

    private fun attachStackListener(tab: AppTab, manager: FragmentManager) {
        stacks[tab] = manager
        if (tab in stackListeners) return
        val listener = FragmentManager.OnBackStackChangedListener {
            if (!changingSelection) onSelectionChanged(activeTab, canPop())
        }
        stackListeners[tab] = listener
        manager.addOnBackStackChangedListener(listener)
    }

    override fun selectTab(activity: FragmentActivity, tab: AppTab) {
        require(activity === this.activity)
        selectTab(tab, reselect = false)
    }

    fun selectTab(tab: AppTab) = selectTab(activity, tab)

    fun reselectTab(tab: AppTab) = selectTab(tab, reselect = true)

    private fun selectTab(tab: AppTab, reselect: Boolean) {
        if (reselect) {
            val tabStack = stack(tab)
            if (tabStack.backStackEntryCount > 0) {
                tabStack.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                onSelectionChanged(tab, false)
            } else if (tab == activeTab) {
                (tabStack.findFragmentById(R.id.fragment_holder) as? org.cleanpipe.ui.ComposeScreen)?.onTabReselected()
            }
        }
        if (tab != activeTab) show(tab, animate = true)
    }

    override fun open(activity: FragmentActivity, route: AppRoute) {
        require(activity === this.activity)
        if (hostManager.isStateSaved) return
        val tabStack = stack(activeTab)
        tabStack.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(
                R.animator.detail_enter,
                R.animator.detail_exit,
                R.animator.detail_pop_enter,
                R.animator.detail_pop_exit
            )
            .replace(R.id.fragment_holder, AppScreens.detail(route))
            .addToBackStack(null)
            .commit()
    }

    fun save(outState: Bundle) = outState.putString(KEY_ACTIVE_TAB, activeTab.name)

    fun currentScreen(): Fragment? = stack(activeTab).findFragmentById(R.id.fragment_holder)

    fun canPop(): Boolean = stack(activeTab).backStackEntryCount > 0

    fun handleBack(): Boolean = handleVideoBack() || popContent()

    private fun handleVideoBack(): Boolean = videoPage?.handleBack() == true

    private fun popContent(): Boolean {
        if (canPop()) {
            stack(activeTab).popBackStack()
            return true
        }
        return false
    }

    private fun show(tab: AppTab, animate: Boolean) {
        if (hostManager.isStateSaved) return
        val to = hostManager.findFragmentByTag(tab.tag())
        val isNewTab = to == null
        changingSelection = true
        val tx = hostManager.beginTransaction().setReorderingAllowed(true).apply {
            if (animate) setCustomAnimations(R.animator.tab_fade_in, R.animator.tab_fade_out)
            hostManager.fragments
                .filterIsInstance<TabHostFragment>()
                .filter { it !== to && !it.isHidden }
                .forEach { visible ->
                    hide(visible)
                    setMaxLifecycle(visible, Lifecycle.State.STARTED)
                }
            if (to == null) {
                val created = TabHostFragment(tab)
                add(R.id.fragment_holder, created, tab.tag())
                setMaxLifecycle(created, Lifecycle.State.RESUMED)
            } else {
                if (to.isDetached) attach(to)
                show(to)
                setMaxLifecycle(to, Lifecycle.State.RESUMED)
            }
        }
        if (animate) tx.commit() else tx.commitNow()
        activeTab = tab
        changingSelection = false
        onSelectionChanged(tab, if (isNewTab) false else canPop())
    }

    private fun stack(tab: AppTab): FragmentManager = stacks[tab] ?: run {
        if (!hostManager.isStateSaved) {
            hostManager.executePendingTransactions()
        }
        stacks[tab]?.let { return@run it }
        val host = hostManager.findFragmentByTag(tab.tag()) as? TabHostFragment
            ?: TabHostFragment(tab).also {
                hostManager.beginTransaction()
                    .add(R.id.fragment_holder, it, tab.tag())
                    .hide(it)
                    .setMaxLifecycle(it, Lifecycle.State.STARTED)
                    .commitNow()
            }
        host.childFragmentManager.also { attachStackListener(tab, it) }
    }

    private inner class ContentBackHandler : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            // Video is a shell overlay, so it closes before any content navigation is changed.
            if (handleVideoBack()) return
            if (popContent()) return
            if (activeTab != AppTab.HOME) {
                selectTab(AppTab.HOME)
                return
            }
            isEnabled = false
            activity.onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun AppTab.tag() = "tab:${name.lowercase()}"

    companion object {
        private const val KEY_ACTIVE_TAB = "navigation.active_tab"
    }
}

/** A stable, detachable FragmentManager scope for one tab's root and detail history. */
internal class TabHostFragment : Fragment(R.layout.fragment_tab_host) {
    lateinit var tab: AppTab
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tab = AppTab.valueOf(requireNotNull(requireArguments().getString(ARG_TAB)))
        if (childFragmentManager.findFragmentById(R.id.fragment_holder) == null) {
            childFragmentManager.beginTransaction()
                .replace(R.id.fragment_holder, AppScreens.tabRoot(tab))
                .commitNow()
        }
    }

    companion object {
        private const val ARG_TAB = "tab"

        operator fun invoke(tab: AppTab) = TabHostFragment().apply {
            arguments = Bundle().apply { putString(ARG_TAB, tab.name) }
        }
    }
}
