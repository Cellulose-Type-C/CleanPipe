package org.cleanpipe.subscriptions.ui

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.Composable
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.theme.UiTheme

/** Making a group or changing one: its name and which channels are in it. */
class GroupScreen : ComposeScreen() {
    private val viewModel: GroupViewModel by viewModels()

    private val askBeforeLeaving = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (viewModel.requestClose()) leave()
        }
    }

    override val theme: UiTheme
        get() = Subscriptions.host.theme

    override val hidesHeaderOnScroll: Boolean get() = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, askBeforeLeaving)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect { askBeforeLeaving.isEnabled = it.dirty } }
                launch { viewModel.finished.collect { if (it) close() } }
            }
        }
    }

    private fun leave() {
        askBeforeLeaving.isEnabled = false
        goBack()
    }

    @Composable
    override fun Content() {
        GroupTabContent(viewModel, ::leave)
    }

    companion object {
        fun of(groupId: Long?): GroupScreen = GroupScreen().apply {
            arguments = Bundle().apply { if (groupId != null) putLong(GroupViewModel.ARG_GROUP_ID, groupId) }
        }
    }
}
