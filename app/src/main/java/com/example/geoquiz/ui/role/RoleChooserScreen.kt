package com.example.geoquiz.ui.role

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.geoquiz.R
import com.example.geoquiz.domain.model.Role
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.SectionLabel
import com.example.geoquiz.ui.theme.BodaAmber
import com.example.geoquiz.ui.theme.BodaGreen

/** First screen: pick passenger or rider. The choice is remembered. */
@Composable
fun RoleChooserScreen(onRoleChosen: (Role) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .background(BodaGreen)
                .statusBarsPadding()
                .padding(start = 28.dp, end = 28.dp, top = 32.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BodaAmber),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(R.drawable.icn_bike, null, tint = Color(0xFF1B1F1A), size = 30.dp)
                }
                Text(stringResource(R.string.brand_name), style = MaterialTheme.typography.titleLarge, color = Color.White)
            }
            Text(
                stringResource(R.string.role_headline),
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
            )
            Text(
                stringResource(R.string.role_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFCFE6D8),
            )
        }

        Column(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionLabel(stringResource(R.string.role_question))
            RoleCard(
                icon = R.drawable.icn_person,
                iconBackground = MaterialTheme.colorScheme.primaryContainer,
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                title = stringResource(R.string.role_passenger_title),
                body = stringResource(R.string.role_passenger_body),
                onClick = { onRoleChosen(Role.USER) },
            )
            RoleCard(
                icon = R.drawable.icn_bike,
                iconBackground = MaterialTheme.colorScheme.secondaryContainer,
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                title = stringResource(R.string.role_rider_title),
                body = stringResource(R.string.role_rider_body),
                onClick = { onRoleChosen(Role.RIDER) },
            )
        }

        Spacer(Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(R.drawable.icn_info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp)
            Text(
                stringResource(R.string.role_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RoleCard(
    @DrawableRes icon: Int,
    iconBackground: Color,
    iconTint: Color,
    title: String,
    body: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(iconBackground),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(icon, null, tint = iconTint, size = 26.dp)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AppIcon(R.drawable.icn_chevron, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 20.dp)
        }
    }
}
