package org.cleanpipe.app.core.navigation

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import org.cleanpipe.app.R
import org.cleanpipe.videopage.PageLayer

/** Activity-scoped navigation. Only visited tabs are created; each keeps its own detail stack. */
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
            (hostManager.findFragmentByTag(tab.tag()) as? TabHostFragment)?.takeUnless { it.isDetached }
        }
        activeTab = savedInstanceState?.getString(KEY_ACTIVE_TAB)?.let { name ->
            AppTab.entries.firstOrNull { it.name == name }
        } ?: existing?.tab ?: AppTab.HOME
        if (existing == null && activeTab !in stacks) {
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
            stack(tab).popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
            onSelectionChanged(tab, canPop())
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
                R.animator.custom_fade_in,
                R.animator.custom_fade_out,
                R.animator.custom_fade_in,
                R.animator.custom_fade_out
            )
            .replace(R.id.fragment_holder, AppScreens.detail(route))
            .addToBackStack(null)
            .commit()
        tabStack.executePendingTransactions()
        onSelectionChanged(activeTab, canPop())
    }

    fun save(outState: Bundle) = outState.putString(KEY_ACTIVE_TAB, activeTab.name)

    fun currentScreen(): Fragment? = stack(activeTab).findFragmentById(R.id.fragment_holder)

    fun canPop(): Boolean = stack(activeTab).backStackEntryCount > 0

    fun handleBack(): Boolean = handleVideoBack() || popContent()

    private fun handleVideoBack(): Boolean = videoPage?.handleBack() == true

    private fun popContent(): Boolean {
        if (canPop()) {
            stack(activeTab).popBackStackImmediate()
            onSelectionChanged(activeTab, canPop())
            return true
        }
        return false
    }

    private fun show(tab: AppTab, animate: Boolean) {
        val from = hostManager.findFragmentByTag(activeTab.tag())
        val to = hostManager.findFragmentByTag(tab.tag())
        changingSelection = true
        hostManager.beginTransaction().setReorderingAllowed(true).apply {
            if (animate) setCustomAnimations(R.animator.tab_fade_in, R.animator.tab_fade_out)
            if (from != null && !from.isDetached) detach(from)
            if (to == null) {
                add(R.id.fragment_holder, TabHostFragment(tab), tab.tag())
            } else {
                attach(to)
            }
        }.commitNow()
        activeTab = tab
        changingSelection = false
        onSelectionChanged(tab, canPop())
    }

    private fun stack(tab: AppTab): FragmentManager = stacks[tab] ?: run {
        val host = hostManager.findFragmentByTag(tab.tag()) as? TabHostFragment
            ?: TabHostFragment(tab).also {
                hostManager.beginTransaction()
                    .add(R.id.fragment_holder, it, tab.tag())
                    .detach(it)
                    .commitNow()
            }
        host.childFragmentManager.also { attachStackListener(tab, it) }
    }

    private inner class ContentBackHandler : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            // Video is a shell overlay, so it closes before any content navigation is changed.
            if (handleVideoBack()) return
            val screen = currentScreen()
            if (screen is org.cleanpipe.app.fragments.BackPressable && screen.onBackPressed()) return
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
