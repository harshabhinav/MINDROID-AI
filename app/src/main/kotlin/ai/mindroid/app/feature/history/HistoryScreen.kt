package ai.mindroid.app.feature.history

import ai.mindroid.app.MindroidApplication
import ai.mindroid.app.R
import ai.mindroid.app.feature.conversation.ConfirmDialog
import ai.mindroid.core.conversation.Conversation
import ai.mindroid.core.conversation.ConversationRepository
import ai.mindroid.designsystem.component.EmptyState
import ai.mindroid.designsystem.component.GlassIconButton
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.component.pressScale
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(private val repository: ConversationRepository) : ViewModel() {

    /** Null until the first read completes, so the empty state never flashes. */
    val conversations: StateFlow<List<Conversation>?> = repository.conversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(id: Long) {
        viewModelScope.launch { repository.deleteConversation(id) }
    }

    fun deleteAll() {
        viewModelScope.launch { repository.deleteAll() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                HistoryViewModel((this[APPLICATION_KEY] as MindroidApplication).container.storage.conversations)
            }
        }
    }
}

@Composable
fun HistoryRoute(
    onBack: () -> Unit,
    onOpenConversation: (Long) -> Unit,
    viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory),
) {
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    HistoryScreen(conversations, onBack, onOpenConversation, viewModel::delete, viewModel::deleteAll)
}

@Composable
fun HistoryScreen(
    conversations: List<Conversation>?,
    onBack: () -> Unit,
    onOpenConversation: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onDeleteAll: () -> Unit,
) {
    val colors = MindroidTheme.colors
    var pendingDelete by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(MindroidIcons.ArrowBack, stringResource(R.string.cd_back), onBack)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.history_title),
                style = MindroidTheme.typography.title,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (!conversations.isNullOrEmpty()) {
                GlassIconButton(MindroidIcons.Trash, stringResource(R.string.history_delete_all), { confirmDeleteAll = true })
            }
        }
        when {
            conversations == null -> Unit
            conversations.isEmpty() -> EmptyState(
                icon = MindroidIcons.Chat,
                title = stringResource(R.string.history_empty_title),
                body = stringResource(R.string.history_empty_body),
                modifier = Modifier.padding(horizontal = MindroidSpacing.screen),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(horizontal = MindroidSpacing.screen, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.navigationBarsPadding(),
            ) {
                items(conversations, key = { it.id }) { conversation ->
                    ConversationRow(
                        conversation = conversation,
                        onClick = { onOpenConversation(conversation.id) },
                        onDelete = { pendingDelete = conversation.id },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    pendingDelete?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.conversation_delete_title),
            body = stringResource(R.string.conversation_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                pendingDelete = null
                onDelete(id)
            },
            onDismiss = { pendingDelete = null },
        )
    }
    if (confirmDeleteAll) {
        ConfirmDialog(
            title = stringResource(R.string.history_delete_all),
            body = stringResource(R.string.history_delete_all_body),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                confirmDeleteAll = false
                onDeleteAll()
            },
            onDismiss = { confirmDeleteAll = false },
        )
    }
}

/** A saved conversation: title, last message and when it was last active. */
@Composable
fun ConversationRow(
    conversation: Conversation,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)
    val updated = remember(conversation.updatedAtMillis) {
        DateUtils.getRelativeTimeSpanString(
            conversation.updatedAtMillis,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
        ).toString()
    }
    GlassPanel(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .clip(shape)
            .clickable(interaction, ripple(color = colors.titanium), role = Role.Button, onClick = onClick),
        shape = shape,
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = conversation.title,
                    style = typography.subtitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                conversation.lastMessage?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = it,
                        style = typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(text = updated, style = typography.labelSmall, color = colors.textTertiary)
            }
            if (onDelete != null) {
                GlassIconButton(
                    icon = MindroidIcons.Trash,
                    contentDescription = stringResource(R.string.conversation_delete_title),
                    onClick = onDelete,
                    size = 38.dp,
                    iconSize = 18.dp,
                )
            }
        }
    }
}
