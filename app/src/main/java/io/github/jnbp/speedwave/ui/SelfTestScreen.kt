package io.github.jnbp.speedwave.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jnbp.speedwave.shared.TestReport
import io.github.jnbp.speedwave.shared.R as S

@Composable
fun SelfTestScreen(report: TestReport, onClose: (kept: Boolean) -> Unit) {
    val bad = report.checks.count { it.ok == false }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text(stringResource(S.string.test_title), style = MaterialTheme.typography.titleMedium)
        Text(
            if (bad == 0) stringResource(S.string.test_all_ok) else stringResource(S.string.test_some_bad, bad, report.checks.size),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold,
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            report.checks.forEach { check ->
                val color = when (check.ok) {
                    true -> MaterialTheme.colorScheme.primary
                    false -> MaterialTheme.colorScheme.error
                    null -> MaterialTheme.colorScheme.outline
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(when (check.ok) { true -> "✓"; false -> "✗"; null -> "–" }, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
                    Text(stringResource(check.title), fontSize = 17.sp, modifier = Modifier.weight(1f))
                    Text(check.detail, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        FilledTonalButton(onClick = { onClose(true) }, modifier = Modifier.fillMaxWidth().height(60.dp)) { Text(stringResource(S.string.test_look), fontSize = 17.sp) }
        Button(onClick = { onClose(false) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(60.dp)) { Text(stringResource(S.string.test_done), fontSize = 17.sp) }
    }
}
