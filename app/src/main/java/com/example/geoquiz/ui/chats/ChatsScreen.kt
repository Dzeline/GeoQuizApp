package com.example.geoquiz.ui.chats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.prefs.AppPreferences
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.ui.common.Conversation
import com.example.geoquiz.ui.common.buildChatRows
import com.example.geoquiz.ui.common.formatListTime
import com.example.geoquiz.ui.components.Avatar
import com.example.geoquiz.ui.components.EmptyState
import com.example.geoquiz.ui.components.TabHeader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ChatsViewModel @Inject constructor(
    riderRepository: RiderRepository,
    messageRepository: MessageRepository,
    prefs: AppPreferences,
) : ViewModel() {

    /** Null until the first load finishes. */
    val conversations: StateFlow<List<Conversation>?> = combine(
        riderRepository.getAllRiders(),
        messageRepository.getAllMessages(),
        prefs.lastRead,
    ) { riders, messages, lastRead ->
        buildChatRows(riders, messages, lastRead, prefs.unreadBaseline)
    }.stateIn<List<Conversation>?>(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Every SMS conversation, newest first (both roles). */
@Composable
fun ChatsScreen(
    onOpenChat: (phone: String) -> Unit,
    viewModel: ChatsViewModel = hiltViewModel(),
) {
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            TabHeader(title = stringResource(R.string.tab_chats), subtitle = stringResource(R.string.chats_subtitle))
        }

        val list = conversations
        when {
            list == null -> Unit
            list.isEmpty() -> item {
                EmptyState(
                    icon = R.drawable.icn_chat,
                    title = stringResource(R.string.no_chats_title),
                    body = stringResource(R.string.no_chats_body),
                )
            }
            else -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Column {
                            list.forEachIndexed { index, conversation ->
                                ChatRow(conversation, onClick = { onOpenChat(conversation.phone) })
                                if (index < list.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.chats_footer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatRow(conversation: Conversation, onClick: () -> Unit) {
    val unread = conversation.unread > 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Avatar(conversation.name, size = 46.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    conversation.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatListTime(conversation.lastTimestamp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                    color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    conversation.preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unread) {
                    Badge(containerColor = MaterialTheme.colorScheme.primary) { Text(conversation.unread.toString()) }
                }
            }
        }
    }
}
