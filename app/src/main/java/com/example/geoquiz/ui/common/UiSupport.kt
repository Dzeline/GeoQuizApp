package com.example.geoquiz.ui.common

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.geoquiz.util.hasPermission
import kotlinx.coroutines.flow.Flow

/** One-off things a ViewModel asks its screen to do. */
sealed interface UiEvent {
    data class ShowMessage(@StringRes val resId: Int, val args: List<Any> = emptyList()) : UiEvent
    data object ClearInput : UiEvent
    data object Done : UiEvent
}

fun Context.toast(@StringRes resId: Int, vararg args: Any) {
    Toast.makeText(this, getString(resId, *args), Toast.LENGTH_SHORT).show()
}

/**
 * Collects a ViewModel's [events] while the screen is shown: messages become toasts,
 * the rest go to [onEvent].
 */
@Composable
fun CollectEvents(events: Flow<UiEvent>, onEvent: (UiEvent) -> Unit = {}) {
    val context = LocalContext.current
    LaunchedEffect(events) {
        events.collect { event ->
            if (event is UiEvent.ShowMessage) {
                context.toast(event.resId, *event.args.toTypedArray())
            } else {
                onEvent(event)
            }
        }
    }
}

/** Runs actions that need runtime permissions, asking for any that are missing first. */
class PermissionGate internal constructor(
    private val context: Context,
    private val request: (Array<String>, PendingAction) -> Unit,
) {
    /**
     * Runs [action] once [isSatisfied] is true, asking for the missing [permissions] if needed.
     * By default every permission is required; pass [isSatisfied] to accept a subset
     * (for example approximate location instead of precise).
     */
    fun run(
        permissions: Array<String>,
        @StringRes deniedMessage: Int,
        isSatisfied: () -> Boolean = { permissions.all { context.hasPermission(it) } },
        action: () -> Unit,
    ) {
        if (isSatisfied()) {
            action()
            return
        }
        val missing = permissions.filterNot { context.hasPermission(it) }.toTypedArray()
        if (missing.isEmpty()) {
            action()
            return
        }
        request(missing, PendingAction(isSatisfied, deniedMessage, action))
    }
}

class PendingAction internal constructor(
    val isSatisfied: () -> Boolean,
    @StringRes val deniedMessage: Int,
    val action: () -> Unit,
)

@Composable
fun rememberPermissionGate(): PermissionGate {
    val context = LocalContext.current
    val pending = remember { mutableStateOf<PendingAction?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val action = pending.value ?: return@rememberLauncherForActivityResult
        pending.value = null
        if (action.isSatisfied()) action.action() else context.toast(action.deniedMessage)
    }
    return remember(context, launcher) {
        PermissionGate(context) { missing, action ->
            pending.value = action
            launcher.launch(missing)
        }
    }
}
