package com.example.geoquiz.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.data.prefs.AppPreferences
import com.example.geoquiz.domain.model.Role
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.ui.common.totalUnread
import com.example.geoquiz.ui.navigation.AppNavHost
import com.example.geoquiz.ui.theme.GeoQuizTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val prefs: AppPreferences,
    messageRepository: MessageRepository,
    riderRepository: RiderRepository,
) : ViewModel() {

    /** The role saved when the app started; decides the first screen. */
    val initialRole: Role? = prefs.role.value

    val role: StateFlow<Role?> = prefs.role

    /** Unread messages across all chats, for the Chats tab badge. */
    val unreadCount: StateFlow<Int> = combine(
        riderRepository.getAllRiders(),
        messageRepository.getAllMessages(),
        prefs.lastRead,
    ) { riders, messages, lastRead ->
        totalUnread(riders, messages, lastRead, prefs.unreadBaseline)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun chooseRole(role: Role) = prefs.setRole(role)
}

/** The app's only activity: everything else is a Compose screen. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            GeoQuizTheme {
                val role by viewModel.role.collectAsStateWithLifecycle()
                val unread by viewModel.unreadCount.collectAsStateWithLifecycle()
                AppNavHost(
                    initialRole = viewModel.initialRole,
                    role = role,
                    unreadCount = unread,
                    onRoleChosen = viewModel::chooseRole,
                )
            }
        }
    }
}
