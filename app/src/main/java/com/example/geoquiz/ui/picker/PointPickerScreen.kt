package com.example.geoquiz.ui.picker

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.location.OfflineLocationHelper
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.map.DEFAULT_MAP_CENTER
import com.example.geoquiz.ui.map.OsmMapView
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.PlusCode
import com.example.geoquiz.util.hasLocationPermission
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/** Which point the picker is choosing. */
enum class PickTarget { PICKUP, DROPOFF, PLACE }

/** Where the map should move to; [seq] changes on every request so repeated taps still move it. */
data class MapJump(val point: LatLng?, val seq: Int)

@HiltViewModel
class PointPickerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val locationHelper: OfflineLocationHelper,
) : ViewModel() {

    val target: PickTarget = savedStateHandle.get<String>(ARG_TARGET)
        ?.let { name -> PickTarget.entries.firstOrNull { it.name == name } }
        ?: PickTarget.PICKUP

    private val given: LatLng? = LatLng.parse(savedStateHandle.get<String>(ARG_AT))

    private val _jump = MutableStateFlow(MapJump(given, 0))
    val jump: StateFlow<MapJump> = _jump.asStateFlow()

    /** Moves the map to this phone's location (needs location permission). */
    fun locateMe() {
        viewModelScope.launch {
            val data = locationHelper.fetchOfflineLocation()
            if (data.success) _jump.value = MapJump(LatLng(data.latitude, data.longitude), _jump.value.seq + 1)
        }
    }

    val startsAtGivenPoint: Boolean get() = given != null

    companion object {
        const val ARG_TARGET = "target"
        const val ARG_AT = "at"
    }
}

/**
 * Full-screen map with a fixed pin in the middle: the person drags the map until the pin sits
 * on the right spot, then taps "Use this point".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PointPickerScreen(
    onPicked: (PickTarget, LatLng) -> Unit,
    onBack: () -> Unit,
    viewModel: PointPickerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val permissions = rememberPermissionGate()
    val jump by viewModel.jump.collectAsStateWithLifecycle()
    var center by remember { mutableStateOf(jump.point ?: DEFAULT_MAP_CENTER) }

    val locateMe: () -> Unit = {
        permissions.run(
            permissions = AppPermissions.LOCATION,
            deniedMessage = R.string.permission_location_needed,
            isSatisfied = { context.hasLocationPermission() },
        ) { viewModel.locateMe() }
    }
    LaunchedEffect(Unit) { if (!viewModel.startsAtGivenPoint) locateMe() }
    LaunchedEffect(jump) { jump.point?.let { center = it } }

    val target = viewModel.target

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { AppIcon(R.drawable.icn_back, stringResource(R.string.back)) }
                },
                title = {
                    Text(
                        stringResource(
                            when (target) {
                                PickTarget.PICKUP -> R.string.choose_pickup_point
                                PickTarget.DROPOFF -> R.string.choose_dropoff_point
                                PickTarget.PLACE -> R.string.choose_place_point
                            },
                        ),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.picker_hint), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        PlusCode.encode(center) + String.format(Locale.US, "  ·  %.5f, %.5f", center.latitude, center.longitude),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { onPicked(viewModel.target, center) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(stringResource(R.string.use_this_point))
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OsmMapView(
                pins = emptyList(),
                initialCenter = jump.point ?: DEFAULT_MAP_CENTER,
                initialZoom = 17.0,
                centerOn = jump.point,
                centerKey = jump,
                onCenterChanged = { center = it },
                showCodeGrid = true,
                modifier = Modifier.fillMaxSize(),
            )
            // The fixed pin: its tip marks the map centre.
            Image(
                painter = painterResource(
                    when (target) {
                        PickTarget.PICKUP -> R.drawable.ic_marker_pickup
                        PickTarget.DROPOFF -> R.drawable.ic_marker_dropoff
                        PickTarget.PLACE -> R.drawable.ic_marker_place
                    },
                ),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .offset(y = (-22).dp),
            )
            Surface(
                onClick = locateMe,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AppIcon(R.drawable.icn_target, stringResource(R.string.center_on_me), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
