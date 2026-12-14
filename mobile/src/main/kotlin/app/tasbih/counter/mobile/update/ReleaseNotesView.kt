package app.tasbih.counter.mobile.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tasbih.counter.mobile.CardShape
import app.tasbih.counter.mobile.colors
import app.tasbih.counter.shared.R
import app.tasbih.counter.shared.update.NoteBlock
import app.tasbih.counter.shared.update.NoteSpan
import app.tasbih.counter.shared.update.ReleaseInfo
import app.tasbih.counter.shared.update.displayVersion
import app.tasbih.counter.shared.update.parseReleaseNotes

/** The notes of each release, newest first, under its version. Scrolls within [maxHeight]. */
@Composable
fun ReleaseNotesList(releases: List<ReleaseInfo>, maxHeight: Dp, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(rememberScrollState()),
    ) {
        releases.forEach { release ->
            val blocks = remember(release.notes) { parseReleaseNotes(release.notes) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.whats_new_version, displayVersion(release.version)),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (blocks.isEmpty()) {
                    Text(stringResource(R.string.whats_new_no_notes), color = colors.muted, fontSize = 14.sp)
                }
                blocks.forEach { NoteBlockText(it) }
            }
        }
    }
}

@Composable
private fun NoteBlockText(block: NoteBlock) {
    when (block) {
        is NoteBlock.Heading -> Text(
            block.text,
            fontWeight = FontWeight.Medium,
            color = colors.muted,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 6.dp),
        )
        is NoteBlock.Paragraph -> Text(styled(block.spans), fontSize = 14.sp)
        is NoteBlock.Bullet -> Row {
            Text("•", fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp))
            Text(styled(block.spans), fontSize = 14.sp)
        }
    }
}

private fun styled(spans: List<NoteSpan>): AnnotatedString = buildAnnotatedString {
    spans.forEach { span ->
        if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(span.text) } else append(span.text)
    }
}

/** Shown once, on the first launch after an update. */
@Composable
fun WhatsNewDialog(releases: List<ReleaseInfo>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        shape = CardShape,
        title = { Text(stringResource(R.string.whats_new_title), fontSize = 22.sp, fontWeight = FontWeight.SemiBold) },
        text = { ReleaseNotesList(releases, maxHeight = 420.dp) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.whats_new_done)) }
        },
    )
}
