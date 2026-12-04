package com.ub.bazar.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun UbCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    UbCard(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = valueColor)
    }
}

/** Large (56dp) button, easy to hit with one thumb. */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    icon: ImageVector? = null
) {
    val buttonModifier = modifier.fillMaxWidth().heightIn(min = 56.dp)
    val content: @Composable () -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
    if (primary) {
        Button(onClick = onClick, modifier = buttonModifier, shape = RoundedCornerShape(16.dp)) { content() }
    } else {
        OutlinedButton(onClick = onClick, modifier = buttonModifier, shape = RoundedCornerShape(16.dp)) { content() }
    }
}

// ---------------------------------------------------------------- shared helpers

/** Shows one-off events from a ViewModel in a snackbar. */
@Composable
fun CollectEvents(
    events: kotlinx.coroutines.flow.Flow<UiEvent>,
    host: androidx.compose.material3.SnackbarHostState,
    onUndo: (String) -> Unit = {},
    onTell: (String) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(events) {
        events.collect { e ->
            when (e) {
                is UiEvent.Message -> host.showSnackbar(if (e.arg != null) context.getString(e.res, e.arg) else context.getString(e.res))
                is UiEvent.Undo -> {
                    val r = host.showSnackbar(
                        message = context.getString(com.ub.bazar.R.string.msg_bought, e.name),
                        actionLabel = context.getString(com.ub.bazar.R.string.action_undo),
                        duration = androidx.compose.material3.SnackbarDuration.Short
                    )
                    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) onUndo(e.itemId)
                }
                is UiEvent.TellRequester -> {
                    val r = host.showSnackbar(
                        message = context.getString(com.ub.bazar.R.string.msg_request_bought, e.product),
                        actionLabel = context.getString(com.ub.bazar.R.string.action_tell),
                        duration = androidx.compose.material3.SnackbarDuration.Long
                    )
                    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) onTell(e.requestId)
                }
            }
        }
    }
}

/** Header with a back arrow, used on every screen that is not one of the four tabs. */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        androidx.compose.material3.IconButton(onClick = onBack, modifier = Modifier.size(56.dp)) {
            Icon(
                androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = androidx.compose.ui.res.stringResource(com.ub.bazar.R.string.cd_back)
            )
        }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(top = 12.dp, start = 4.dp)
    )
}

/** A tappable settings row: title, optional value on the right. */
@Composable
fun SettingRow(title: String, value: String? = null, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
