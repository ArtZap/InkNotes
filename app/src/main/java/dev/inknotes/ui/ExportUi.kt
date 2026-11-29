package dev.inknotes.ui

import dev.inknotes.data.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.inknotes.ui.EditorController.ExportFormat
import dev.inknotes.ui.EditorController.ExportPages

/**
 * Export: PDF or PNG pictures; all pages, this one or a range; sent on (share), saved to a
 * file or printed. The format and the kind of page choice are remembered.
 */
@Composable
fun ExportDialog(
    pageCount: Int,
    currentPage: Int,
    initialFormat: ExportFormat,
    initialPages: String,
    onDismiss: () -> Unit,
    onShare: (ExportFormat, ExportPages) -> Unit,
    onSave: (ExportFormat, ExportPages) -> Unit,
    onPrint: (ExportPages) -> Unit,
    onRemember: (ExportFormat, String) -> Unit,
    darkSheet: Boolean,
    onDarkSheet: (Boolean) -> Unit,
) {
    var format by remember { mutableStateOf(initialFormat) }
    var which by remember { mutableStateOf(if (pageCount <= 1 && initialPages == "range") "all" else initialPages) }
    var from by remember { mutableStateOf("1") }
    var to by remember { mutableStateOf(pageCount.toString()) }
    val fromN = from.toIntOrNull()
    val toN = to.toIntOrNull()
    val rangeOk = fromN != null && toN != null && fromN in 1..pageCount && toN in 1..pageCount
    val pages: ExportPages? = when (which) {
        "page" -> ExportPages.Current
        "range" -> if (rangeOk) ExportPages.Range(fromN!!, toN!!) else null
        else -> ExportPages.All
    }
    val count = when (val p = pages) {
        ExportPages.All -> pageCount
        ExportPages.Current -> 1
        is ExportPages.Range -> kotlin.math.abs(p.to - p.from) + 1
        null -> 0
    }
    fun go(block: (ExportPages) -> Unit) {
        val p = pages ?: return
        onRemember(format, which)
        block(p)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(InkIcons.Export, null) },
        title = { Text(tr("Экспорт", "Export")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Формат", "Format"), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = format == ExportFormat.PDF, onClick = { format = ExportFormat.PDF }, label = { Text("PDF") })
                    FilterChip(selected = format == ExportFormat.PNG, onClick = { format = ExportFormat.PNG }, label = { Text(tr("PNG, картинки", "PNG, pictures")) })
                    FilterChip(selected = format == ExportFormat.MD, onClick = { format = ExportFormat.MD }, label = { Text(tr("Markdown (Obsidian)", "Markdown (Obsidian)")) })
                }
                if (format != ExportFormat.MD) {
                    Text(tr("Лист", "Sheet"), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !darkSheet, onClick = { onDarkSheet(false) }, label = { Text(tr("Светлый", "Light")) })
                        FilterChip(selected = darkSheet, onClick = { onDarkSheet(true) }, label = { Text(tr("Тёмный", "Dark")) })
                    }
                    Text(
                        tr("Базовые цвета ручек встают на свои места в палитре этого листа (белая ручка тёмного листа — чёрная на светлом), добавленные цвета не меняются. Печать — всегда на светлом.", "The starting pen colours take their places in this sheet's palette (the dark sheet's white pen is black on a light one); colours you added stay as they are. Printing is always on a light sheet."),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(tr("Страницы", "Pages"), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = which == "all", onClick = { which = "all" }, label = { Text(tr("Все ($pageCount)", "All ($pageCount)")) })
                    FilterChip(selected = which == "page", onClick = { which = "page" }, label = { Text(tr("Эта (${currentPage + 1})", "This one (${currentPage + 1})")) })
                    if (pageCount > 1) FilterChip(selected = which == "range", onClick = { which = "range" }, label = { Text(tr("Диапазон", "Range")) })
                }
                if (which == "range") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(from, { from = it.filter(Char::isDigit).take(4) }, Modifier.width(96.dp), label = { Text(tr("с", "from")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(to, { to = it.filter(Char::isDigit).take(4) }, Modifier.width(96.dp), label = { Text(tr("по", "to")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    if (!rangeOk) Text(tr("Номера страниц от 1 до $pageCount", "Page numbers from 1 to $pageCount"), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
                Text(
                    when {
                        pages == null -> ""
                        format == ExportFormat.PDF -> tr("Один PDF, страниц: $count.", "One PDF, pages: $count.")
                        format == ExportFormat.MD -> tr("Заметка .md и папка с картинками страниц (страниц: $count): в заметке рукописный текст и формулы в LaTeX с ответами. «Сохранить…» — выберите папку хранилища Obsidian.", "A .md note and a folder of page pictures (pages: $count): the note has the handwriting as text and the formulas in LaTeX with their answers. “Save…” — pick your Obsidian vault folder.")
                        count == 1 -> tr("Одна картинка PNG.", "One PNG picture.")
                        else -> tr("Картинок PNG: $count, по одной на страницу. Сохраняются в выбранную папку.", "PNG pictures: $count, one per page. Saved to the chosen folder.")
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = pages != null && format != ExportFormat.MD, onClick = { go(onPrint) }) {
                        Icon(InkIcons.Print, null)
                        Text(tr("  Печать", "  Print"))
                    }
                    OutlinedButton(enabled = pages != null, onClick = { go { onSave(format, it) } }) {
                        Icon(InkIcons.Save, null)
                        Text(tr("  Сохранить…", "  Save…"))
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = pages != null, onClick = { go { onShare(format, it) } }) {
                Icon(InkIcons.Share, null)
                Text(tr("  Отправить", "  Share"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) } },
    )
}
