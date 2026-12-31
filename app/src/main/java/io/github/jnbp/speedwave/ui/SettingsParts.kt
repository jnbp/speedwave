package io.github.jnbp.speedwave.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.shared.Store

/** The head of a page: the way back and what it is about. */
@Composable
fun PageHead(title: String, ink: Color = MaterialTheme.colorScheme.onSurface, onBack: () -> Unit) {
    Row(Modifier.padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = ink) }
        Text(title, color = ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
    }
}

@Composable
fun Heading(text: Int) = Text(
    stringResource(text), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(start = 4.dp, top = 20.dp).semantics { heading() },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(all: List<T>, chosen: (T) -> Boolean, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { item ->
            FilterChip(
                selected = chosen(item),
                onClick = { onPick(item) },
                label = { Text(label(item), fontSize = 16.sp) },
                modifier = Modifier.height(48.dp).padding(vertical = 2.dp),
                shape = RoundedCornerShape(if (chosen(item)) 22.dp else 14.dp),
            )
        }
    }
}

@Composable
fun Toggle(title: Int, text: Int?, on: Boolean, color: Color = MaterialTheme.colorScheme.surfaceContainer, onChange: (Boolean) -> Unit) {
    Surface(color = color, shape = RoundedCornerShape(22.dp)) {
        Row(
            Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                if (text != null) Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.75f))
            }
            Switch(checked = on, onCheckedChange = null)
        }
    }
}

@Composable
fun Toggle(title: Int, text: Int?, on: Boolean, key: String) = Toggle(title, text, on) { Store.change(key, if (it) "1" else "0") }

/** One line of a list: what it is about, and what is chosen now. With [on] it is a switch, and [text] explains it. */
class SettingRow(val icon: Int, val title: Int, val value: String? = null, val on: Boolean? = null, val text: Int? = null, val onClick: () -> Unit)

/** Lines that belong together, under one heading. */
@Composable
fun RowGroup(title: Int, rows: List<SettingRow>) {
    Text(
        stringResource(title), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp).semantics { heading() },
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { i, row ->
            val top = if (i == 0) 24.dp else 6.dp
            val bottom = if (i == rows.lastIndex) 24.dp else 6.dp
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(top, top, bottom, bottom)) {
                val press = if (row.on != null) Modifier.toggleable(row.on, role = Role.Switch) { row.onClick() } else Modifier.clickable(role = Role.Button, onClick = row.onClick)
                Row(
                    Modifier.fillMaxWidth().then(press).heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(painterResource(row.icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(row.title), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        if (row.text != null) Text(stringResource(row.text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (row.on != null) Switch(checked = row.on, onCheckedChange = null)
                    if (row.value != null) {
                        Text(row.value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 150.dp))
                    }
                }
            }
        }
    }
}

/** The choices of one line, coming up from below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoiceSheet(title: Int, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

/** A line that explains, or names what follows. */
@Composable
fun Hint(text: Int, modifier: Modifier = Modifier) = Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(horizontal = 2.dp))

@Composable
fun Label(text: Int) = Text(stringResource(text), fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp, top = 8.dp))

/** A few choices side by side, one of them marked. */
@Composable
fun <T> Segments(all: List<T>, chosen: T, label: @Composable (T) -> String, ground: Color, mark: Color, onMark: Color, ink: Color, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    Row(modifier.background(ground, RoundedCornerShape(28.dp)).padding(4.dp).selectableGroup()) {
        all.forEach { item ->
            val on = item == chosen
            val color by animateColorAsState(if (on) mark else mark.copy(alpha = 0f), label = "segment")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(color).selectable(on, role = Role.RadioButton) { onPick(item) }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(item), color = if (on) onMark else ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 17.sp)
            }
        }
    }
}

/** The big button at the foot of a page. */
@Composable
fun BigButton(text: String, color: Color, ink: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(36.dp),
    colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = ink),
) { Text(text, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
