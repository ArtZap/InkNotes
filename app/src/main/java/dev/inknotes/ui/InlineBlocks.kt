package dev.inknotes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.inknotes.data.tr

/**
 * Inline "+" button on the canvas (Medium/Notion WYSIWYM style): lets the writer insert
 * structured semantic blocks (Heading, Term, Important, Formula, Example, Question, Table, Photo)
 * directly inside the workspace without reaching for distant toolbars.
 */
@Composable
internal fun InlineBlockFab(
    onPickSemantic: (EditorController.SemanticBlockKind) -> Unit,
    onInsertTable: () -> Unit,
    onInsertPicture: () -> Unit,
    onInsertTypedText: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }

    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        AnimatedVisibility(
            visible = open,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .widthIn(min = 230.dp, max = 270.dp),
            ) {
                Column(Modifier.padding(vertical = 8.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        tr("Тип блока", "Block type"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                    for (kind in EditorController.SemanticBlockKind.entries) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    open = false
                                    onPickSemantic(kind)
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(kind.accentArgb).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    kind.badge,
                                    color = Color(kind.accentArgb),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(kind.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    InlineMediaRow(InkIcons.TextBox, tr("Обычный текст", "Plain text")) {
                        open = false
                        onInsertTypedText()
                    }
                    InlineMediaRow(InkIcons.Table, tr("Таблица", "Table")) {
                        open = false
                        onInsertTable()
                    }
                    InlineMediaRow(InkIcons.Picture, tr("Фото / картинка", "Photo / picture")) {
                        open = false
                        onInsertPicture()
                    }
                }
            }
        }
        Surface(
            onClick = { open = !open },
            shape = CircleShape,
            color = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            contentColor = if (open) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier
                .size(44.dp)
                .semantics { contentDescription = tr("Вставить блок", "Insert block") },
        ) {
            Box(contentAlignment = Alignment.Center) {
                InkIcon(if (open) InkIcons.Close else InkIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun InlineMediaRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InkIcon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Dialog to enter text for a chosen semantic WYSIWYM block. */
@Composable
internal fun SemanticBlockDialog(
    kind: EditorController.SemanticBlockKind,
    onDismiss: () -> Unit,
    onInsert: (String) -> Unit,
) {
    var text by remember(kind) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(kind.accentArgb).copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(kind.badge, color = Color(kind.accentArgb), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text(kind.title)
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(kind.placeholder) },
                    minLines = if (kind == EditorController.SemanticBlockKind.HEADING) 1 else 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    tr("Блок вставится на лист и сразу будет выделен — перетащите его на нужное место.", "The block is placed on the page and selected right away — drag it into place."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onInsert(text) }, enabled = text.isNotBlank()) {
                Text(tr("Вставить", "Insert"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) }
        },
    )
}
