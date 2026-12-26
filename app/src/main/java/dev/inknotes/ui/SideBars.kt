package dev.inknotes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.inknotes.data.InkKind
import dev.inknotes.data.tr
import dev.inknotes.editor.EraserMode
import dev.inknotes.editor.Tool
import kotlin.math.roundToInt

/**
 * IDs that are surfaced directly on the left/right rails or the quick-insert popover in the
 * tablet side-bars layout, so the top-right "⋮" menu stays focused on rare actions.
 */
private val RAIL_AND_INSERT_IDS = setOf(
    "pen", "highlighter", "neon", "eraser", "lasso", "area", "spoiler", "laser",
    "undo", "redo", "pages", "search", "page-nav",
    "picture", "table", "stamps", "text", "ruler", "protractor", "compass",
    "math", "formula", "zoom-window", "record", "add-page",
)

/**
 * Minimal top bar for the tablet side-bars layout: Back on the left, passive emoji + title
 * in the middle, and rare actions under "⋮" on the right.
 */
@Composable
internal fun MinimalTopBar(
    c: EditorController,
    allActions: Map<String, BarAction>,
    menu: List<BarAction>,
    hiddenCount: Int,
    placing: Placing,
    onClose: () -> Unit,
    onAllFunctions: () -> Unit,
    onTimer: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(InkIcons.Back, tr("К тетрадям", "To notebooks"), onClose)
        Spacer(Modifier.width(4.dp))
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            c.notebook.coverEmoji?.let { emoji ->
                Text(emoji, fontSize = 18.sp, modifier = Modifier.padding(end = 6.dp))
            }
            Text(
                c.notebook.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val math = c.math.state
            val status = c.status ?: when (math) {
                dev.inknotes.math.MathNotes.State.Downloading -> tr("Загружаю модель формул…", "Downloading the formula model…")
                is dev.inknotes.math.MathNotes.State.Failed -> math.message
                else -> null
            }
            status?.let {
                Spacer(Modifier.width(10.dp))
                Text(
                    it,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StudyTimerChip(onClick = onTimer)
        }
        Box {
            var menuOpen by remember { mutableStateOf(false) }
            IconAction(InkIcons.More, tr("Ещё (редкое)", "More (rare actions)"), { menuOpen = true })
            val rare = remember(menu) { menu.filter { it.id !in RAIL_AND_INSERT_IDS } }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                MenuRow(BarAction("customize", tr("Настроить панели…", "Customise bars…"), "", InkIcons.Tune, placing.customize), null) { menuOpen = false }
                if (hiddenCount > 0) {
                    MenuRow(
                        BarAction("all", tr("Все функции… (скрыто: $hiddenCount)", "All functions… ($hiddenCount hidden)"), "", InkIcons.AllFunctions, onAllFunctions),
                        null,
                    ) { menuOpen = false }
                }
                HorizontalDivider()
                MenuRows(rare.ifEmpty { menu }, placing) { menuOpen = false }
            }
        }
    }
}

/**
 * Left vertical rail in the left thumb's easy-reach zone: writing & selection tools.
 * Tapping an already-active tool opens its contextual popover (pen type, width, eraser mode)
 * right beside the rail in the thumb's secondary zone.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LeftToolRail(
    c: EditorController,
    tools: List<BarAction>,
    textAction: BarAction?,
    placing: Placing,
    popoverOpen: Boolean,
    onTogglePopover: (Boolean) -> Unit,
    onHatchSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        ) {
            Column(
                Modifier
                    .padding(vertical = 6.dp, horizontal = 4.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (a in tools) {
                    val selected = a.selected == true
                    val hasOptions = a.id in setOf("pen", "highlighter", "neon", "spoiler", "eraser", "area")
                    RailIconButton(
                        action = a,
                        placing = placing,
                        showTuneDot = selected && hasOptions,
                        onClick = {
                            if (selected && hasOptions) {
                                onTogglePopover(!popoverOpen)
                            } else {
                                onTogglePopover(false)
                                a.onClick()
                            }
                        },
                    )
                }
                if (textAction != null && tools.none { it.id == "text" }) {
                    HorizontalDivider(Modifier.width(28.dp).padding(vertical = 2.dp))
                    RailIconButton(
                        action = textAction,
                        placing = placing,
                        showTuneDot = false,
                        onClick = {
                            onTogglePopover(false)
                            textAction.onClick()
                        },
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = popoverOpen && c.selectionCount == 0,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
        ) {
            ToolOptionsPopover(
                c,
                onHatchSettings = onHatchSettings,
                onDismiss = { onTogglePopover(false) },
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailIconButton(
    action: BarAction,
    placing: Placing,
    showTuneDot: Boolean,
    onClick: () -> Unit,
) {
    var placeMenu by remember { mutableStateOf(false) }
    val selected = action.selected == true
    val base = LocalContentColor.current
    val tint = when {
        !action.enabled -> base.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> base
    }
    Box {
        Box(
            Modifier
                .size(46.dp)
                .padding(3.dp)
                .clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .combinedClickable(
                    role = Role.Button,
                    onClick = { if (action.enabled) onClick() },
                    onLongClick = { placeMenu = true },
                )
                .semantics { contentDescription = action.hint },
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides tint) {
                InkIcon(action.icon, contentDescription = null)
            }
            if (showTuneDot) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp)
                        .size(4.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            }
        }
        PlaceMenu(placeMenu, action.id, action.hint, placing, onDismiss = { placeMenu = false })
    }
}

/** Contextual popover beside the left rail: pen kind, size slider, eraser mode or area hatch. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolOptionsPopover(
    c: EditorController,
    onHatchSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.widthIn(min = 220.dp, max = 280.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val title = when (c.tool) {
                    Tool.PEN, Tool.FOUNTAIN -> tr("Перо и толщина", "Pen & width")
                    Tool.HIGHLIGHTER -> tr("Маркер", "Highlighter")
                    Tool.NEON -> tr("Неон", "Neon")
                    Tool.SPOILER -> tr("Маркер подсказок", "Hint highlighter")
                    Tool.ERASER -> tr("Ластик", "Eraser")
                    Tool.AREA -> tr("Штриховка области", "Area hatching")
                    else -> tr("Настройки", "Options")
                }
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconAction(InkIcons.Close, tr("Закрыть", "Close"), onDismiss, Modifier.size(32.dp))
            }
            when (c.tool) {
                Tool.PEN, Tool.FOUNTAIN -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val fountain = c.tool == Tool.FOUNTAIN
                        FilterChip(
                            selected = !fountain && c.penKind == InkKind.PEN,
                            onClick = { c.selectPenKind(InkKind.PEN); c.selectTool(Tool.PEN) },
                            label = { Text(tr("Ручка", "Pen")) },
                        )
                        FilterChip(
                            selected = !fountain && c.penKind == InkKind.PENCIL,
                            onClick = { c.selectPenKind(InkKind.PENCIL); c.selectTool(Tool.PEN) },
                            label = { Text(tr("Карандаш", "Pencil")) },
                        )
                        FilterChip(
                            selected = !fountain && c.penKind == InkKind.DASHED,
                            onClick = { c.selectPenKind(InkKind.DASHED); c.selectTool(Tool.PEN) },
                            label = { Text(tr("Пунктир", "Dashed")) },
                        )
                        FilterChip(
                            selected = fountain,
                            onClick = { c.selectTool(Tool.FOUNTAIN) },
                            label = { Text(tr("Перо", "Nib")) },
                        )
                    }
                    if (c.tool == Tool.PEN && c.penKind == InkKind.DASHED) DashSettingsButton(c)
                    SizeSlider(c)
                }
                Tool.HIGHLIGHTER, Tool.SPOILER -> {
                    SizeSlider(c)
                    FilterChip(
                        selected = c.straightHighlighter,
                        onClick = c::toggleStraightHighlighter,
                        label = { Text(tr("Ровно по тексту", "Along the text")) },
                    )
                }
                Tool.NEON -> SizeSlider(c)
                Tool.ERASER -> {
                    SizeSlider(c)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = c.eraserMode == EraserMode.WHOLE,
                            onClick = { c.selectEraserMode(EraserMode.WHOLE) },
                            label = { Text(tr("Целиком", "Whole")) },
                        )
                        FilterChip(
                            selected = c.eraserMode == EraserMode.PARTIAL,
                            onClick = { c.selectEraserMode(EraserMode.PARTIAL) },
                            label = { Text(tr("Частично", "Partly")) },
                        )
                        FilterChip(
                            selected = c.eraserMode == EraserMode.TRIM,
                            onClick = { c.selectEraserMode(EraserMode.TRIM) },
                            label = { Text(tr("Обрезка", "Trim")) },
                        )
                    }
                    EraserTargetButton(c)
                }
                Tool.AREA -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PatternSwatch(
                            c.fillPattern,
                            c.fillStyle,
                            c.fillColor,
                            selected = true,
                            label = tr("Узор: ${c.fillPattern.title}", "Pattern: ${c.fillPattern.title}"),
                            onClick = { onDismiss(); onHatchSettings() },
                        )
                        TextButton(onClick = { onDismiss(); onHatchSettings() }) { Text(tr("Настроить узор…", "Pattern settings…")) }
                    }
                    if (c.hasPendingArea) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { c.applyFill(); onDismiss() }) { Text(tr("Заштриховать", "Hatch")) }
                            TextButton(onClick = { c.cancelArea(); onDismiss() }) { Text(tr("Отмена", "Cancel")) }
                        }
                    }
                }
                else -> {}
            }
        }
    }
}

/**
 * Right vertical rail in the right thumb's easy-reach zone: Undo, Redo, single Color control
 * (expands palette popover), Pages, Search and Quick-Insert ("+") popover for frequent tools.
 */
@Composable
internal fun RightActionRail(
    c: EditorController,
    allActions: Map<String, BarAction>,
    placing: Placing,
    colorOpen: Boolean,
    insertOpen: Boolean,
    onToggleColor: (Boolean) -> Unit,
    onToggleInsert: (Boolean) -> Unit,
    onPickColor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColor = when (c.tool) {
        Tool.HIGHLIGHTER -> c.highlighterColor
        Tool.FOUNTAIN -> c.fountainColor
        Tool.NEON -> c.neonColor
        Tool.SPOILER -> c.spoilerColor
        Tool.AREA -> c.fillColor
        else -> c.penColor
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            visible = colorOpen,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
        ) {
            ColorPopover(
                c = c,
                selected = activeColor,
                onPickColor = { onToggleColor(false); onPickColor() },
                onDismiss = { onToggleColor(false) },
                modifier = Modifier.padding(end = 10.dp),
            )
        }
        AnimatedVisibility(
            visible = insertOpen,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
        ) {
            QuickInsertPopover(
                allActions = allActions,
                onDismiss = { onToggleInsert(false) },
                modifier = Modifier.padding(end = 10.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        ) {
            Column(
                Modifier
                    .padding(vertical = 6.dp, horizontal = 4.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                allActions["undo"]?.let { a ->
                    RailIconButton(a, placing, showTuneDot = false, onClick = a.onClick)
                }
                allActions["redo"]?.let { a ->
                    RailIconButton(a, placing, showTuneDot = false, onClick = a.onClick)
                }
                HorizontalDivider(Modifier.width(28.dp).padding(vertical = 2.dp))
                // Single colour swatch control: opens the palette & colour wheel popover.
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable(onClickLabel = tr("Цвет и палитра", "Colour and palette")) {
                            onToggleInsert(false)
                            onToggleColor(!colorOpen)
                        }
                        .semantics { contentDescription = tr("Цвет и палитра", "Colour and palette") },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .border(
                                if (colorOpen) 2.5.dp else 1.5.dp,
                                if (colorOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                CircleShape,
                            )
                            .padding(3.dp)
                            .background(Color(activeColor or 0xFF000000.toInt()), CircleShape),
                    )
                }
                HorizontalDivider(Modifier.width(28.dp).padding(vertical = 2.dp))
                allActions["pages"]?.let { a ->
                    RailIconButton(a, placing, showTuneDot = false, onClick = {
                        onToggleColor(false)
                        onToggleInsert(false)
                        a.onClick()
                    })
                }
                allActions["search"]?.let { a ->
                    RailIconButton(a, placing, showTuneDot = false, onClick = {
                        onToggleColor(false)
                        onToggleInsert(false)
                        a.onClick()
                    })
                }
                allActions["math"]?.let { a ->
                    RailIconButton(a, placing, showTuneDot = false, onClick = a.onClick)
                }
                // Insert / frequent tools popover trigger.
                val insertAction = BarAction(
                    "quick-insert",
                    tr("Вставить и инструменты", "Insert & tools"),
                    tr("Вставить: картинка, таблица, штамп, линейка, формула, звук…", "Insert: picture, table, stamp, ruler, formula, sound…"),
                    InkIcons.Add,
                    onClick = {},
                    selected = insertOpen,
                )
                RailIconButton(
                    action = insertAction,
                    placing = placing,
                    showTuneDot = false,
                    onClick = {
                        onToggleColor(false)
                        onToggleInsert(!insertOpen)
                    },
                )
            }
        }
    }
}

/** Palette popover: preset colours for this sheet's theme, user's custom colours, colour wheel & eyedropper. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPopover(
    c: EditorController,
    selected: Int,
    onPickColor: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val highlighter = c.tool == Tool.HIGHLIGHTER && c.selectionCount == 0
    val custom = c.customChoices()
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.widthIn(min = 210.dp, max = 260.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Цвета", "Colours"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                PickerSwatch(onPickColor)
                Spacer(Modifier.width(4.dp))
                IconAction(
                    InkIcons.Eyedropper,
                    tr("Пипетка: взять цвет со страницы или фото", "Eyedropper: take a colour from the page or a photo"),
                    { c.toggleColorPick(); onDismiss() },
                    selected = c.pickingColor,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (color in c.presetColors() + custom) {
                    val own = color in custom
                    val value = if (highlighter && own) (color and 0x00FFFFFF) or 0x80000000.toInt() else color
                    Swatch(
                        Color(value or 0xFF000000.toInt()),
                        selected = sameRgb(selected, value),
                        onLongClick = if (own) ({ c.removeCustomColor(color) }) else null,
                    ) {
                        c.selectColor(value)
                        onDismiss()
                    }
                }
            }
            if (custom.isNotEmpty()) {
                Text(
                    tr("Долгое нажатие на свой цвет — убрать его", "Long press a custom colour to remove it"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Compact popover of frequent insert & helper tools, keeping the top "⋮" menu uncluttered. */
@Composable
private fun QuickInsertPopover(
    allActions: Map<String, BarAction>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ids = listOf(
        "picture", "table", "stamps", "text",
        "ruler", "protractor", "compass",
        "formula", "zoom-window", "record", "add-page",
    )
    val items = ids.mapNotNull(allActions::get)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.widthIn(min = 210.dp, max = 260.dp).heightIn(max = 420.dp),
    ) {
        Column(Modifier.padding(vertical = 8.dp).verticalScroll(rememberScrollState())) {
            Text(
                tr("Вставить и инструменты", "Insert & tools"),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
            HorizontalDivider()
            for (a in items) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = a.enabled) {
                            onDismiss()
                            a.onClick()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tint = if (a.selected == true) MaterialTheme.colorScheme.primary else LocalContentColor.current
                    CompositionLocalProvider(LocalContentColor provides tint) {
                        InkIcon(a.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(a.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (a.selected == true) Text("✓", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** Passive page indicator at the bottom centre (no buttons, matching the tablet ergonomics sketch). */
@Composable
internal fun BottomPageBadge(c: EditorController, modifier: Modifier = Modifier) {
    val total = c.notebook.pageIds.size
    if (total <= 0) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Text(
            "${c.pageIndex + 1} / $total",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

/**
 * Floating contextual bar anchored right above (or below) the selected object on the canvas,
 * Medium-style: keeps editing controls at the point of focus instead of at the distant top bar.
 */
@Composable
internal fun FloatingSelectionBar(
    c: EditorController,
    onPickColor: () -> Unit,
    onHatchSettings: () -> Unit,
    onSelectionSize: () -> Unit,
) {
    if (c.selectionCount <= 0) return
    val rect = c.selectionViewBox
    val density = LocalDensity.current
    var moreOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val barH = with(density) { 54.dp.toPx() }
        val margin = with(density) { 64.dp.toPx() }
        val gapAbove = with(density) { 36.dp.toPx() }
        val gapBelow = with(density) { 14.dp.toPx() }

        // Place above the selection (clearing the rotation handle) if room allows, else below.
        val targetY = if (rect != null) {
            if (rect.top - barH - gapAbove > 12f) rect.top - barH - gapAbove
            else (rect.bottom + gapBelow).coerceAtMost(maxH - barH - 24f)
        } else {
            with(density) { 12.dp.toPx() }
        }
        val clampedY = targetY.coerceIn(10f, (maxH - barH - 16f).coerceAtLeast(10f))
        val targetCenterX = rect?.centerX() ?: (maxW / 2f)
        val estHalfW = with(density) { 210.dp.toPx() }.coerceAtMost((maxW - margin * 2f) / 2f)
        val clampedX = (targetCenterX - estHalfW).coerceIn(margin, (maxW - margin - estHalfW * 2f).coerceAtLeast(margin))

        Surface(
            modifier = Modifier
                .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                .widthIn(max = (maxWidth - 128.dp).coerceAtLeast(220.dp)),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shadowElevation = 10.dp,
        ) {
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconAction(InkIcons.Close, tr("Снять выделение", "Deselect"), { c.clearSelection() })
                if (c.selectedText != null) {
                    TextButton(onClick = { c.editingText = true }) { Text(tr("Править", "Edit"), color = MaterialTheme.colorScheme.inverseOnSurface) }
                    TextButton(onClick = { c.scaleSelectedText(1f / 1.2f) }) { Text(tr("А−", "A−"), color = MaterialTheme.colorScheme.inverseOnSurface) }
                    TextButton(onClick = { c.scaleSelectedText(1.2f) }) { Text(tr("А+", "A+"), color = MaterialTheme.colorScheme.inverseOnSurface) }
                } else {
                    TextButton(onClick = { c.recognizeSelection() }) { Text(tr("Текст", "Text"), color = MaterialTheme.colorScheme.inverseOnSurface) }
                    if (c.selectionLineKinds.isNotEmpty()) {
                        TextButton(onClick = { c.tidySelection() }) { Text(tr("Выровнять", "Straighten"), color = MaterialTheme.colorScheme.inverseOnSurface) }
                        TextButton(onClick = { c.formulaFromSelection() }) { Text(tr("Формула", "Formula"), color = MaterialTheme.colorScheme.inverseOnSurface) }
                    }
                }
                if (c.selectedPicture != null) {
                    IconAction(InkIcons.PhotoEdit, tr("Изменить картинку", "Edit picture"), c::editSelectedPicture)
                }
                if (c.selectionIsTable) {
                    IconAction(InkIcons.TableAddRow, tr("Добавить строку", "Add row"), { c.addToTable(row = true) })
                    IconAction(InkIcons.TableAddColumn, tr("Добавить столбец", "Add column"), { c.addToTable(row = false) })
                }
                PickerSwatch(onPickColor)
                IconAction(InkIcons.Duplicate, tr("Дублировать", "Duplicate"), { c.duplicateSelection() })
                IconAction(InkIcons.Delete, tr("Удалить", "Delete"), { c.deleteSelection() })
                Box {
                    IconAction(InkIcons.More, tr("Ещё действия", "More actions"), { moreOpen = true })
                    DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                        DropdownMenuItem(text = { Text(tr("Размер в миллиметрах…", "Size in millimetres…")) }, onClick = { moreOpen = false; onSelectionSize() })
                        DropdownMenuItem(text = { Text(tr("Отразить слева направо", "Flip left to right")) }, onClick = { moreOpen = false; c.flipSelection(horizontal = true) })
                        DropdownMenuItem(text = { Text(tr("Отразить сверху вниз", "Flip top to bottom")) }, onClick = { moreOpen = false; c.flipSelection(horizontal = false) })
                        if (c.selectedFills > 0) {
                            DropdownMenuItem(text = { Text(tr("Штриховка выделенного…", "Selection hatching…")) }, onClick = { moreOpen = false; onHatchSettings() })
                        }
                        if (c.selectionCanBind) {
                            DropdownMenuItem(
                                text = { Text(if (c.selectionBound == true) tr("Отвязать линии", "Unbind lines") else tr("Привязать линии", "Bind lines")) },
                                onClick = { moreOpen = false; c.toggleBinding() },
                            )
                        }
                        if (c.selectionIsTable) {
                            DropdownMenuItem(text = { Text(tr("Итоги таблицы", "Table totals")) }, onClick = { moreOpen = false; c.tableTotals() })
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text(tr("В оглавление…", "To contents…")) }, onClick = { moreOpen = false; c.showAddBookmark = true })
                        DropdownMenuItem(text = { Text(tr("Ссылка на страницу…", "Link to a page…")) }, onClick = { moreOpen = false; c.showLinkDialog = true })
                        DropdownMenuItem(text = { Text(tr("На слой…", "To a layer…")) }, onClick = { moreOpen = false; c.showLayersDialog = true })
                    }
                }
            }
        }
    }
}
