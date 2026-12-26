package dev.inknotes.ui

import dev.inknotes.data.tr
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.inknotes.data.PaperFormat
import dev.inknotes.data.PageSize
import dev.inknotes.data.Backup
import dev.inknotes.data.Folder
import dev.inknotes.data.FolderTree
import dev.inknotes.data.Notebook
import dev.inknotes.data.NotebookRepository
import dev.inknotes.data.PaperKind
import dev.inknotes.data.PageBackground
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.luminance
import dev.inknotes.search.HandwritingIndex
import dev.inknotes.search.SearchHit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date

@Composable
fun LibraryScreen(
    repo: NotebookRepository,
    handwriting: HandwritingIndex,
    backup: Backup? = null,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    uiStyle: UiStyle = UiStyle.CLASSIC,
    onUiStyleChange: (UiStyle) -> Unit = {},
    message: String?,
    onOpen: (Notebook) -> Unit,
    onOpenHit: (SearchHit) -> Unit,
    onOpenFiles: (List<Uri>, String?) -> Unit,
    onProbe: () -> Unit,
    version: Int = 0,
) {
    // The library is read off the main thread: a big one would freeze the screen.
    val library by repo.library.collectAsState()
    var notebooks by remember { mutableStateOf(library?.notebooks.orEmpty()) }
    var folders by remember { mutableStateOf(library?.folders.orEmpty()) }
    LaunchedEffect(library) {
        library?.let {
            notebooks = it.notebooks
            folders = it.folders
        }
    }
    val scope = rememberCoroutineScope()
    val reload: () -> Unit = { scope.launch { repo.refreshLibrary() } }
    /** Repository work off the main thread, then the library read anew. */
    fun change(block: NotebookRepository.() -> Unit) {
        scope.launch {
            repo.io(block)
            repo.refreshLibrary()
        }
    }
    // On first show, and when notebooks were added from files.
    LaunchedEffect(version) { repo.refreshLibrary() }

    // Kept while a notebook is open (see MainActivity), so closing it comes back here.
    var folderId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val folder = folders.find { it.id == folderId }
    var creating by remember { mutableStateOf(false) }
    var creatingFolder by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<Folder?>(null) }
    var editing by remember { mutableStateOf<Notebook?>(null) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    // A damaged folder list was set aside: say so once.
    LaunchedEffect(library) {
        repo.foldersProblem?.let {
            importStatus = it
            repo.foldersProblem = null
        }
    }
    var settings by remember { mutableStateOf(false) }
    var trashOpen by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    var backupOpen by remember { mutableStateOf(false) }
    var syncOpen by remember { mutableStateOf(false) }
    val premium = uiStyle == UiStyle.PREMIUM
    val context = LocalContext.current
    val prefs = remember { AppServices.get(context).prefs }
    var sort by remember { mutableStateOf(prefs.librarySort) }
    var glass by remember { mutableStateOf(prefs.glassCovers) }
    val dark = MaterialTheme.colorScheme.onBackground.red > 0.5f
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onOpenFiles(uris, folderId)
    }
    // Choosing notebooks and folders to save together in one file.
    var selecting by remember { mutableStateOf(false) }
    var selNotebooks by remember { mutableStateOf(setOf<String>()) }
    var selFolders by remember { mutableStateOf(setOf<String>()) }
    var moving by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<Pair<List<Notebook>, List<Folder>>?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val what = exporting
        exporting = null
        if (uri == null || what == null) return@rememberLauncherForActivityResult
        importStatus = tr("Сохраняю тетради…", "Saving notebooks…")
        repo.exportBundleAsync(what.first, what.second, { context.contentResolver.openOutputStream(uri, "wt") }) { ok ->
            importStatus = if (ok) tr("Сохранено тетрадей: ${what.first.size}", "Notebooks saved: ${what.first.size}") + (if (what.second.isNotEmpty()) tr(", папок: ${what.second.size}", ", folders: ${what.second.size}") else "") else tr("Не удалось сохранить файл", "Could not save the file")
        }
    }
    /** Starts saving: the folders with everything inside them, plus single notebooks. */
    fun export(folderIds: Set<String>, notebookIds: Set<String>, name: String) {
        val inFolders = folderIds.flatMap { FolderTree.subtree(folders, it) }.toSet()
        val fs = folders.filter { it.id in inFolders }
        val nbs = notebooks.filter { it.id in notebookIds || it.folder in inFolders }
        if (nbs.isEmpty() && fs.isEmpty()) return
        exporting = nbs to fs
        exportLauncher.launch(tr("${name.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), "_").trim().take(60).ifEmpty { "Тетради" }}.inknotes", "${name.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), "_").trim().take(60).ifEmpty { "Notebooks" }}.inknotes"))
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importStatus = tr("Импортирую PDF…", "Importing the PDF…")
        val into = folderId
        repo.importPdfAsync(displayName(context, uri), uri, context.contentResolver, outline = { dev.inknotes.data.PdfText.outlineOf(context, it) }) { nb ->
            if (nb == null) {
                importStatus = tr("Не удалось открыть PDF", "Could not open the PDF")
            } else {
                importStatus = null
                onOpen(if (into != null) repo.moveToFolder(nb, into) else nb)
            }
        }
    }
    // Dates as the device's language writes them.
    val dateFormat = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT) }
    // Some systems (Huawei) put the first text field in focus on start: the screen takes the
    // focus itself, so the keyboard comes only when the search field is tapped.
    val screenFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        repeat(3) {
            runCatching { screenFocus.requestFocus() }
            keyboard?.hide()
            delay(250)
        }
    }

    LaunchedEffect(query, handwriting.version, dev.inknotes.speech.Speech.version) {
        delay(250)
        handwriting.search(query) { hits = it }
    }
    BackHandler(enabled = folderId != null || query.isNotEmpty()) {
        if (query.isNotEmpty()) query = "" else folderId = folder?.parent?.takeIf { p -> folders.any { it.id == p } }
    }

    Column(
        Modifier
            .fillMaxSize()
            .focusRequester(screenFocus)
            .focusable()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Breadcrumbs(FolderTree.path(folders, folderId), onOpen = { folderId = it }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            val actions: @Composable () -> Unit = {
                ThemeButton(themeMode, onThemeModeChange)
                IconAction(InkIcons.Settings, tr("Настройки: стиль интерфейса и тема", "Settings: interface style, theme and language"), { settings = true })
                Box {
                    var importMenu by remember { mutableStateOf(false) }
                    IconAction(InkIcons.Import, tr("Импорт: файл тетради или PDF", "Import: a notebook file or a PDF"), { importMenu = true })
                    DropdownMenu(expanded = importMenu, onDismissRequest = { importMenu = false }) {
                        DropdownMenuItem(text = { Text(tr("Файлы тетрадей (.inknote, .inknotes)…", "Notebook files (.inknote, .inknotes)…")) }, onClick = {
                            importMenu = false
                            fileLauncher.launch(arrayOf("*/*"))
                        })
                        DropdownMenuItem(text = { Text("PDF…") }, onClick = {
                            importMenu = false
                            importLauncher.launch(arrayOf("application/pdf"))
                        })
                    }
                }
                IconAction(InkIcons.NewFolder, tr("Новая папка", "New folder"), { creatingFolder = true })
                IconAction(InkIcons.Cloud, tr("Синхронизация (Google Диск, Яндекс Диск)", "Sync (Google Drive, Yandex Disk)"), { syncOpen = true })
                IconAction(InkIcons.Delete, tr("Корзина", "Trash"), { trashOpen = true })
                IconAction(InkIcons.Help, tr("Справка: все инструменты", "Help: all tools"), { helpOpen = true })
                Box {
                    var moreMenu by remember { mutableStateOf(false) }
                    IconAction(InkIcons.More, tr("Ещё", "More"), { moreMenu = true })
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                        DropdownMenuItem(text = { Text(tr("Выбрать несколько (переместить, экспорт)", "Select several (move, export)")) }, onClick = {
                            moreMenu = false
                            selecting = true
                            selNotebooks = emptySet()
                            selFolders = emptySet()
                        })
                        DropdownMenuItem(text = { Text(tr("Экспорт всех тетрадей…", "Export all notebooks…")) }, onClick = {
                            moreMenu = false
                            export(folders.filter { it.parent == null }.map { it.id }.toSet(), notebooks.map { it.id }.toSet(), tr("Все тетради", "All notebooks"))
                        })
                        if (backup != null) {
                            DropdownMenuItem(text = { Text(tr("Автокопия…", "Auto backup…")) }, onClick = {
                                moreMenu = false
                                backupOpen = true
                            })
                        }
                        // A developer tool: only in debug builds.
                        if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                            DropdownMenuItem(text = { Text(tr("Зонд пера", "Pen probe")) }, onClick = {
                                moreMenu = false
                                onProbe()
                            })
                        }
                    }
                }
            }
            if (uiStyle == UiStyle.GLASS) {
                GlassCapsule(dark) { Row(verticalAlignment = Alignment.CenterVertically) { actions() } }
            } else {
                actions()
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { creating = true }) {
                InkIcon(InkIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Тетрадь", "Notebook"))
            }
        }
        if (premium) {
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 0.6.dp, color = Gold.line(MaterialTheme.colorScheme.background.red < 0.3f))
        } else if (uiStyle == UiStyle.MYSTIC) {
            Spacer(Modifier.height(12.dp))
            MysticRule()
            Spacer(Modifier.height(4.dp))
        } else if (uiStyle == UiStyle.NOTEBOOK) {
            Spacer(Modifier.height(6.dp))
            WashiTape()
            Spacer(Modifier.height(10.dp))
        } else if (uiStyle == UiStyle.GLASS) {
            Spacer(Modifier.height(16.dp))
        } else if (uiStyle == UiStyle.MINIMAL) {
            Spacer(Modifier.height(20.dp))
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(8.dp))
        }
        if (selecting) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tr("Выбрано: тетрадей ${selNotebooks.size}, папок ${selFolders.size}", "Selected: notebooks ${selNotebooks.size}, folders ${selFolders.size}"),
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    val folderIds = folders.map(Folder::id).toSet()
                    selNotebooks = selNotebooks + notebooks.filter { it.folder == folderId || (folderId == null && it.folder !in folderIds) }.map { it.id }
                    selFolders = selFolders + folders.filter { it.parent == folderId }.map { it.id }
                }) { Text(tr("Выбрать все здесь", "Select all here")) }
                Button(enabled = selNotebooks.isNotEmpty() || selFolders.isNotEmpty(), onClick = {
                    val name = if (selNotebooks.isEmpty() && selFolders.size == 1) folders.firstOrNull { it.id in selFolders }?.name ?: tr("Тетради", "Notebooks") else tr("Тетради", "Notebooks")
                    export(selFolders, selNotebooks, name)
                    selecting = false
                }) { Text(tr("Экспорт…", "Export…")) }
                Button(enabled = selNotebooks.isNotEmpty() || selFolders.isNotEmpty(), onClick = { moving = true }) { Text(tr("Переместить…", "Move…")) }
                TextButton(onClick = { selecting = false }) { Text(tr("Отмена", "Cancel")) }
            }
        }
        (message ?: importStatus)?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(tr("Поиск по названиям и рукописному тексту", "Search titles and handwriting")) },
            leadingIcon = { InkIcon(InkIcons.Search, contentDescription = null) },
            trailingIcon = { if (query.isNotEmpty()) IconAction(InkIcons.Close, tr("Очистить поиск", "Clear search"), { query = "" }) },
        )
        HandwritingStatus(handwriting)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            Box {
                var sortMenu by remember { mutableStateOf(false) }
                TextButton(onClick = { sortMenu = true }) { Text(tr("Сортировка: ${sort.title}", "Sort: ${sort.title}")) }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    for (option in LibrarySort.entries) {
                        DropdownMenuItem(
                            text = { Text((if (option == sort) "✓ " else "") + option.title.replaceFirstChar { it.uppercase() }) },
                            onClick = {
                                sort = option
                                prefs.librarySort = option
                                sortMenu = false
                            },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))

        if (query.isNotBlank()) {
            SearchResults(hits, emptyText = tr("Ничего не найдено", "Nothing found"), showNotebook = true, onClick = onOpenHit)
            return@Column
        }
        val folderIds = folders.map(Folder::id).toSet()
        val shown = notebooks.filter { it.folder == folderId || (folderId == null && it.folder !in folderIds) }
            .sortedWith(
                compareByDescending<Notebook> { it.favorite }.then(
                    when (sort) {
                        LibrarySort.CHANGED -> compareByDescending { it.updatedAt }
                        LibrarySort.CREATED -> compareByDescending { it.createdAt }
                        LibrarySort.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                    },
                ),
            )
        val subfolders = folders.filter { it.parent == folderId }.sortedBy { it.name.lowercase() }
        if (library == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(tr("Загружаю тетради…", "Loading notebooks…"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (shown.isEmpty() && subfolders.isEmpty()) {
            Text(
                if (folderId != null) tr("В этой папке пока нет тетрадей.", "No notebooks in this folder yet.") else tr("Пока нет ни одной тетради.", "No notebooks yet."),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(180.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(subfolders, key = { "folder-" + it.id }) { f ->
                FolderCard(
                    folder = f,
                    notebooks = notebooks.count { it.folder == f.id },
                    subfolders = folders.count { it.parent == f.id },
                    onClick = { folderId = f.id },
                    onLongClick = { editingFolder = f },
                    selected = if (selecting) f.id in selFolders else null,
                    onToggle = { selFolders = if (f.id in selFolders) selFolders - f.id else selFolders + f.id },
                )
            }
            itemsIndexed(shown, key = { _, it -> it.id }) { i, nb ->
                NotebookCard(
                    number = i + 1,
                    nb = nb,
                    subtitle = tr("${nb.pageIds.size} стр. · ${dateFormat.format(Date(nb.updatedAt))}", "${nb.pageIds.size} p. · ${dateFormat.format(Date(nb.updatedAt))}"),
                    onClick = { if (selecting) selNotebooks = if (nb.id in selNotebooks) selNotebooks - nb.id else selNotebooks + nb.id else onOpen(nb) },
                    onLongClick = { editing = nb },
                    selected = if (selecting) nb.id in selNotebooks else null,
                    glass = glass,
                )
            }
        }
    }

    if (creating) {
        CreateNotebookDialog(
            onDismiss = { creating = false },
            onCreate = { title, background, size, cover, art, plastic, emoji ->
                creating = false
                onOpen(repo.setPlasticKind(repo.create(title, background.kind, cover, folderId, art, background, size, coverEmoji = emoji), plastic))
            },
        )
    }
    if (creatingFolder) {
        NameDialog(
            title = tr("Новая папка", "New folder"),
            initial = "",
            confirm = tr("Создать", "Create"),
            onDismiss = { creatingFolder = false },
            onConfirm = { name ->
                val parent = folderId
                change { createFolder(name, parent) }
                creatingFolder = false
            },
        )
    }
    if (settings) {
        SettingsDialog(
            style = uiStyle,
            themeMode = themeMode,
            dark = MaterialTheme.colorScheme.background.red < 0.3f,
            onStyle = onUiStyleChange,
            onTheme = onThemeModeChange,
            onDismiss = { settings = false },
            glass = glass,
            onGlass = {
                glass = it
                prefs.glassCovers = it
            },
        )
    }
    if (helpOpen) HelpDialog(onDismiss = { helpOpen = false })
    if (trashOpen) {
        TrashDialog(
            repo = repo,
            onRestored = { nb ->
                importStatus = tr("Восстановлена «${nb.title}»", "Restored “${nb.title}”")
                reload()
            },
            onDismiss = { trashOpen = false },
        )
    }
    if (syncOpen) {
        val services = AppServices.get(context)
        SyncDialog(services.cloud, services.prefs, busy = { services.cloud.openNow() }, onDismiss = { syncOpen = false })
    }
    if (backupOpen && backup != null) {
        BackupDialog(backup, AppServices.get(context).prefs, onDismiss = { backupOpen = false })
    }
    if (moving) {
        MoveDialog(
            folders = folders,
            current = folderId,
            exclude = selFolders.flatMap { FolderTree.subtree(folders, it) }.toSet(),
            count = selNotebooks.size + selFolders.size,
            onCreateFolder = { name, parent ->
                // Shown at once; written off the main thread.
                val f = Folder(java.util.UUID.randomUUID().toString(), name, parent)
                folders = folders + f
                change { addFolder(f) }
                f.id
            },
            onDismiss = { moving = false },
            onMove = { into ->
                val chosen = notebooks.filter { it.id in selNotebooks }
                val chosenFolders = selFolders
                moving = false
                selecting = false
                val where = folders.find { it.id == into }?.name?.let { tr("в «$it»", "to “$it”") } ?: tr("на верхний уровень", "to the top level")
                scope.launch {
                    val (moved, movedFolders) = repo.io { moveAll(chosen, chosenFolders, into) }
                    importStatus = tr("Перемещено $where: тетрадей ${moved.size}", "Moved $where: notebooks ${moved.size}") + (if (movedFolders > 0) tr(", папок $movedFolders", ", folders $movedFolders") else "")
                    repo.refreshLibrary()
                }
            },
        )
    }
    editingFolder?.let { f ->
        FolderDialog(
            folder = f,
            folders = folders,
            onDismiss = { editingFolder = null },
            onSave = { name, parent ->
                change {
                    if (name != f.name) renameFolder(f, name)
                    if (parent != f.parent) moveFolder(f, parent)
                }
                editingFolder = null
            },
            onDelete = {
                change { deleteFolder(f) }
                editingFolder = null
            },
            onExport = {
                editingFolder = null
                export(setOf(f.id), emptySet(), f.name)
            },
        )
    }
    editing?.let { nb ->
        EditNotebookDialog(
            nb = nb,
            folders = folders,
            onDismiss = { editing = null },
            onSave = { title, cover, newFolder, favorite, art, plastic, emoji ->
                var updated = nb
                if (plastic.ordinal != nb.plasticKindOrDefault()) updated = repo.setPlasticKind(updated, plastic.ordinal)
                if (art.ordinal != nb.coverArtOrDefault()) updated = repo.setCoverArt(updated, art.ordinal)
                if (emoji != nb.coverEmoji) updated = repo.setCoverEmoji(updated, emoji)
                if (favorite != nb.favorite) updated = repo.setFavorite(updated, favorite)
                if (title != nb.title) updated = repo.rename(updated, title)
                if (cover != nb.coverColor()) updated = repo.setCover(updated, cover)
                if (newFolder != nb.folder) updated = repo.moveToFolder(updated, newFolder)
                notebooks = notebooks.map { if (it.id == nb.id) updated else it }
                editing = null
            },
            onDelete = {
                repo.delete(nb)
                notebooks = notebooks.filter { it.id != nb.id }
                editing = null
                importStatus = tr("«${nb.title}» в корзине: меню «Ещё» → «Корзина…», чтобы вернуть", "“${nb.title}” is in the trash: menu “More” → “Trash…” to bring it back")
            },
        )
    }
}

/** Whether handwriting search is on, being set up, or failed, with the button to turn it on. */
@Composable
fun HandwritingStatus(handwriting: HandwritingIndex) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (val state = handwriting.state) {
        HandwritingIndex.State.Off -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Поиск по рукописному тексту выключен.", "Handwriting search is off."), color = muted, modifier = Modifier.weight(1f, fill = false))
            TextButton(onClick = handwriting::enable) { Text(tr("Включить (загрузит модель ≈ 15 МБ)", "Turn on (downloads a ≈ 15 MB model)")) }
        }
        HandwritingIndex.State.Downloading -> Text(tr("Загружаю модель распознавания почерка…", "Downloading the handwriting recognition model…"), color = muted, modifier = Modifier.padding(vertical = 8.dp))
        is HandwritingIndex.State.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(state.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f, fill = false))
            TextButton(onClick = handwriting::enable) { Text(tr("Повторить", "Retry")) }
        }
        HandwritingIndex.State.Ready -> if (handwriting.pendingPages > 0) {
            Text(tr("Распознаю почерк: осталось страниц ${handwriting.pendingPages}", "Recognising handwriting: pages left ${handwriting.pendingPages}"), color = muted, modifier = Modifier.padding(vertical = 8.dp))
        }
    }
}

/** Search hits: title matches and recognized lines, each with its notebook and page. */
@Composable
fun SearchResults(hits: List<SearchHit>, emptyText: String, showNotebook: Boolean, onClick: (SearchHit) -> Unit, modifier: Modifier = Modifier) {
    if (hits.isEmpty()) {
        Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(vertical = 8.dp))
        return
    }
    LazyColumn(modifier) {
        items(hits) { hit ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onClick(hit) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showNotebook) {
                    Box(
                        Modifier
                            .size(width = 22.dp, height = 30.dp)
                            .background(Color(hit.notebook.coverColor()), RoundedCornerShape(3.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    val said = hit.speech
                    val where = when {
                        said != null -> tr("сказано в ${clock(said.atMs)} · стр. ${hit.pageIndex + 1}", "said at ${clock(said.atMs)} · p. ${hit.pageIndex + 1}")
                        hit.line == null -> tr("название тетради", "notebook title")
                        else -> tr("стр. ${hit.pageIndex + 1}", "p. ${hit.pageIndex + 1}")
                    }
                    Text(
                        if (showNotebook) "${hit.notebook.title} · $where" else where,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        said?.let { "🔊 ${it.text}" } ?: hit.line?.text ?: hit.notebook.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontStyle = if (said != null) androidx.compose.ui.text.font.FontStyle.Italic else null,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** "Тетради › Учёба › Математика": every part opens that level. */
@Composable
private fun Breadcrumbs(path: List<Folder>, onOpen: (String?) -> Unit, modifier: Modifier = Modifier) {
    val style = LocalUiStyle.current
    val premium = style.serif
    val minimal = style == UiStyle.MINIMAL
    Column(modifier) {
    if (style != UiStyle.CLASSIC && style != UiStyle.GLASS) Monogram()
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun title(text: String, last: Boolean, id: String?) {
            Text(
                text,
                fontSize = when {
                    style == UiStyle.GLASS -> if (last) 36.sp else 24.sp
                    style == UiStyle.NOTEBOOK -> if (last) 38.sp else 24.sp
                    premium -> if (last) 34.sp else 24.sp
                    minimal -> if (last) 38.sp else 24.sp
                    else -> if (last) 28.sp else 22.sp
                },
                fontWeight = titleWeight(style),
                fontFamily = if (premium) androidx.compose.ui.text.font.FontFamily.Serif else null,
                letterSpacing = when {
                    style == UiStyle.GLASS -> (-0.8).sp
                    style == UiStyle.NOTEBOOK -> (-1.2).sp
                    premium -> 0.8.sp
                    minimal -> (-0.5).sp
                    else -> androidx.compose.ui.unit.TextUnit.Unspecified
                },
                maxLines = 1,
                color = if (last) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                modifier = if (last) Modifier else Modifier.clickable { onOpen(id) },
            )
        }
        title(tr("Тетради", "Notebooks"), path.isEmpty(), null)
        path.forEachIndexed { i, f ->
            Text("  ›  ", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            title(f.name, i == path.lastIndex, f.id)
        }
    }
    }
}

/** Folder tree with a "top level" entry; [exclude] (a folder and its subfolders) can't be chosen. */
@Composable
private fun FolderPicker(folders: List<Folder>, selected: String?, exclude: Set<String> = emptySet(), onSelect: (String?) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .verticalScroll(rememberScrollState())
    ) {
        val row = @Composable { label: String, depth: Int, id: String?, enabled: Boolean ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onSelect(id) }
                    .background(if (selected == id) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .padding(start = (12 + depth * 20).dp, top = 8.dp, bottom = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    (if (id == null) "" else "▸ ") + label,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        row(tr("Верхний уровень (без папки)", "Top level (no folder)"), 0, null, true)
        for ((f, depth) in FolderTree.flatten(folders)) row(f.name, depth + 1, f.id, f.id !in exclude)
    }
}

@Composable
private fun FolderCard(
    folder: Folder,
    notebooks: Int,
    subfolders: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selected: Boolean? = null,
    onToggle: () -> Unit = {},
) {
    val count = notebooks
    Column(Modifier.combinedClickable(onClick = if (selected != null) onToggle else onClick, onLongClick = onLongClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f),
            contentAlignment = Alignment.Center,
        ) {
            if (LocalUiStyle.current == UiStyle.GLASS) {
                GlassFolder(count, MaterialTheme.colorScheme.onBackground.red > 0.5f, Modifier.fillMaxSize().padding(vertical = 10.dp))
            } else if (LocalUiStyle.current == UiStyle.NOTEBOOK) {
                PlasticFolder(count, Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 10.dp))
            } else if (LocalUiStyle.current == UiStyle.MYSTIC) {
                MysticFolder(count, Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 10.dp))
            } else if (LocalUiStyle.current == UiStyle.PREMIUM) {
                PortfolioFolder(count, Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 10.dp))
            } else if (LocalUiStyle.current == UiStyle.MINIMAL) {
                LineFolder(count, Modifier.fillMaxSize())
            } else
            // A folder: tab on top, body below.
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth(0.45f)
                        .height(18.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.1f)
                        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$count", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            if (selected != null) SelectMark(selected, Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(6.dp))
        CardTitle(folder.name)
        Text(
            tr("тетрадей: $notebooks", "notebooks: $notebooks") + if (subfolders > 0) tr(" · папок: $subfolders", " · folders: $subfolders") else "",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NotebookCard(nb: Notebook, subtitle: String, onClick: () -> Unit, onLongClick: () -> Unit, selected: Boolean? = null, number: Int = 0, glass: Boolean = false) {
    val dark = MaterialTheme.colorScheme.background.red < 0.3f
    val see = if (glass) Glass(rememberFirstPage(nb, dark), dark) else null
    val coverOverlay: @Composable () -> Unit = {
        if (selected != null || nb.coverEmoji != null) {
            Box(Modifier.fillMaxSize()) {
                nb.coverEmoji?.let { CoverEmojiBadge(it, Modifier.align(Alignment.TopStart)) }
                if (selected != null) SelectMark(selected, Modifier.align(Alignment.TopEnd))
            }
        }
    }
    Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        if (LocalUiStyle.current == UiStyle.GLASS) {
            GlassCover(nb.coverColor(), nb.title, dark, Modifier.fillMaxWidth().aspectRatio(0.72f), glass = see) {
                coverOverlay()
            }
        } else if (LocalUiStyle.current == UiStyle.NOTEBOOK) {
            PlasticCover(nb.coverColor(), nb.title, nb.pageIds.size, PlasticKind.of(nb.plasticKindOrDefault()), Modifier.fillMaxWidth().aspectRatio(0.72f), glass = see) {
                coverOverlay()
            }
        } else if (LocalUiStyle.current == UiStyle.MYSTIC) {
            MysticCover(nb.coverColor(), nb.title, CoverArt.of(nb.coverArtOrDefault()), Modifier.fillMaxWidth().aspectRatio(0.72f), glass = see) {
                coverOverlay()
            }
        } else if (LocalUiStyle.current == UiStyle.PREMIUM) {
            LeatherCover(nb.coverColor(), nb.title, Modifier.fillMaxWidth().aspectRatio(0.72f), glass = see) {
                coverOverlay()
            }
        } else if (LocalUiStyle.current == UiStyle.MINIMAL) {
            MatteCover(nb.coverColor(), nb.title, number, Modifier.fillMaxWidth().aspectRatio(0.72f), glass = see) {
                coverOverlay()
            }
        } else
        Card(shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp)) {
            val cover = Color(nb.coverColor())
            val light = isLight(glassSeen(cover, see).toArgb())
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f),
            ) {
            if (see != null) GlassPage(see)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (see != null) cover.copy(alpha = GLASS_ALPHA) else cover),
                contentAlignment = Alignment.BottomStart,
            ) {
                nb.coverEmoji?.let { CoverEmojiBadge(it, Modifier.align(Alignment.TopStart)) }
                if (selected != null) SelectMark(selected, Modifier.align(Alignment.TopEnd))
                Text(
                    nb.title,
                    modifier = Modifier.padding(14.dp),
                    style = androidx.compose.ui.text.TextStyle(shadow = glassShadow(see, light = light)),
                    color = if (light) Color(0xFF1A1A1A) else Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            }
        }
        Spacer(Modifier.height(if (LocalUiStyle.current == UiStyle.CLASSIC) 6.dp else 10.dp))
        CardTitle(if (nb.favorite) "★ ${nb.title}" else nb.title)
        Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Name under a card: serif in the premium style. */
@Composable
private fun CardTitle(text: String) {
    val style = LocalUiStyle.current
    val premium = style.serif
    Text(
        text,
        fontWeight = when (style) {
            UiStyle.CLASSIC -> FontWeight.Medium
            UiStyle.PREMIUM, UiStyle.MYSTIC -> FontWeight.Normal
            UiStyle.GLASS -> FontWeight.SemiBold
            UiStyle.NOTEBOOK -> FontWeight.Bold
            UiStyle.MINIMAL -> FontWeight.Normal
        },
        fontFamily = if (premium) androidx.compose.ui.text.font.FontFamily.Serif else null,
        fontSize = if (premium) 17.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
        letterSpacing = if (style == UiStyle.CLASSIC) androidx.compose.ui.unit.TextUnit.Unspecified else 0.4.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun isLight(color: Int): Boolean {
    val r = (color shr 16 and 0xFF) / 255f
    val g = (color shr 8 and 0xFF) / 255f
    val b = (color and 0xFF) / 255f
    return 0.299f * r + 0.587f * g + 0.114f * b > 0.65f
}

/** Cover colours plus the spectrum/palette picker for any other colour. */
@Composable
private fun CoverChoices(selected: Int, onSelect: (Int) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val choices = Notebook.COVERS + listOf(selected).filter { it !in Notebook.COVERS }
        for (c in choices) {
            Box(
                Modifier
                    .size(width = 30.dp, height = 40.dp)
                    .border(
                        if (c == selected) 3.dp else 0.dp,
                        if (c == selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        RoundedCornerShape(5.dp),
                    )
                    .padding(3.dp)
                    .background(Color(c), RoundedCornerShape(3.dp))
                    .clickable { onSelect(c) }
            )
        }
        Box(
            Modifier
                .size(width = 30.dp, height = 40.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(5.dp))
                .clickable { picking = true },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(16.dp).background(androidx.compose.ui.graphics.Brush.sweepGradient((0..6).map { Color.hsv(it * 60f % 360f, 0.85f, 1f) }), CircleShape))
        }
    }
    if (picking) {
        ColorPickerDialog(
            initial = selected,
            onPick = {
                onSelect(it or 0xFF000000.toInt())
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/** Mnemonic emoji badge on a notebook cover (Notion-style quick recognition). */
@Composable
private fun CoverEmojiBadge(emoji: String, modifier: Modifier) {
    Surface(
        modifier = modifier.padding(10.dp),
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.22f),
    ) {
        Text(
            emoji,
            fontSize = 22.sp,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
        )
    }
}

private val COVER_EMOJIS = listOf(
    "📐", "∑", "⚛️", "🧪", "💻", "📚", "📝", "🧠",
    "🎨", "🌍", "📜", "🇬🇧", "🎵", "⚙️", "💡", "⭐",
    "🔥", "🎯", "📅", "🧬", "📊", "✏️",
)

@Composable
private fun EmojiChoices(selected: String?, onSelect: (String?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val noneOn = selected.isNullOrEmpty()
        Surface(
            onClick = { onSelect(null) },
            shape = RoundedCornerShape(8.dp),
            color = if (noneOn) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            border = if (noneOn) androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        ) {
            Text(
                tr("Нет", "None"),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            )
        }
        for (e in COVER_EMOJIS) {
            val on = selected == e
            Surface(
                onClick = { onSelect(e) },
                shape = RoundedCornerShape(8.dp),
                color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = if (on) androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
            ) {
                Text(e, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun CreateNotebookDialog(onDismiss: () -> Unit, onCreate: (String, PageBackground, PageSize, Int, Int, Int, String?) -> Unit) {
    var title by remember { mutableStateOf("") }
    var format by remember { mutableStateOf(PaperFormat.A4) }
    var landscape by remember { mutableStateOf(false) }
    var canvas by remember { mutableStateOf(false) }
    var template by remember { mutableStateOf(PaperKind.LINED) }
    var lines by remember { mutableFloatStateOf(1f) }
    val darkUi = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    var cover by remember { mutableStateOf(Notebook.COVERS.random()) }
    var emoji by remember { mutableStateOf<String?>(null) }
    var art by remember { mutableStateOf(CoverArt.entries.random()) }
    var plastic by remember { mutableStateOf(PlasticKind.entries.random()) }
    var more by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Новая тетрадь", "New notebook")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(tr("Название", "Title")) },
                    singleLine = true,
                )
                Text(tr("Значок (эмодзи)", "Badge (emoji)"))
                EmojiChoices(emoji) { emoji = it }
                Text(tr("Цвет тетради", "Notebook colour"))
                CoverChoices(cover) { cover = it }
                CoverArtChoices(cover, art, plastic, { art = it }, { plastic = it })
                // Paper, format and ruling: most notebooks keep the defaults, so they wait behind a button.
                TextButton(onClick = { more = !more }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
                    Text(if (more) tr("Скрыть дополнительные настройки ▴", "Hide more settings ▴") else tr("Дополнительные настройки ▾", "More settings ▾"))
                }
                if (!more) {
                    Text(
                        (if (canvas) tr("Холст", "Canvas") else tr("${format.title}, ${if (landscape) "альбомная" else "книжная"}", "${format.title}, ${if (landscape) "landscape" else "portrait"}")) + " · ${template.title}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                } else {
                    PaperSizeChoices(format, landscape, onFormat = { format = it }, onLandscape = { landscape = it }, canvas = canvas, onCanvas = { canvas = it })
                    Text(tr("Фон страниц", "Page background"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Photo backgrounds are set from inside the notebook ("Фон").
                        for (t in PaperKind.entries - PaperKind.PHOTO) {
                            PaperPreview(kind = t, dark = darkUi, color = null, photo = null, selected = t == template, lines = lines, aspect = (if (canvas) PageSize.CANVAS else PageSize(format, landscape)).let { it.widthMm / it.heightMm }, onClick = { template = t })
                        }
                    }
                    if (template != PaperKind.BLANK) LinesSlider(lines, onChange = { lines = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(title.trim().ifEmpty { tr("Без названия", "Untitled") }, PageBackground(template, lines = lines), if (canvas) PageSize.CANVAS else PageSize(format, landscape), cover, art.ordinal, plastic.ordinal, emoji) }) { Text(tr("Создать", "Create")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) } },
    )
}

@Composable
private fun EditNotebookDialog(
    nb: Notebook,
    folders: List<Folder>,
    onDismiss: () -> Unit,
    onSave: (title: String, cover: Int, folder: String?, favorite: Boolean, art: CoverArt, plastic: PlasticKind, emoji: String?) -> Unit,
    onDelete: () -> Unit,
) {
    var favorite by remember { mutableStateOf(nb.favorite) }
    var title by remember { mutableStateOf(nb.title) }
    var cover by remember { mutableStateOf(nb.coverColor()) }
    var emoji by remember { mutableStateOf(nb.coverEmoji) }
    var art by remember { mutableStateOf(CoverArt.of(nb.coverArtOrDefault())) }
    var plastic by remember { mutableStateOf(PlasticKind.of(nb.plasticKindOrDefault())) }
    var folder by remember { mutableStateOf(nb.folder?.takeIf { id -> folders.any { it.id == id } }) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (confirmDelete) tr("Удалить «${nb.title}»?", "Delete “${nb.title}”?") else tr("Тетрадь", "Notebook")) },
        text = {
            if (confirmDelete) {
                Text(tr("Тетрадь попадёт в корзину: её можно восстановить в течение 30 дней (кнопка корзины в шапке).", "The notebook goes to the trash: it can be restored within 30 days (trash button in the header)."))
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(tr("Название", "Title")) },
                        singleLine = true,
                    )
                    FilterChip(selected = favorite, onClick = { favorite = !favorite }, label = { Text(if (favorite) tr("★ В избранном", "★ Favourite") else tr("☆ В избранное", "☆ Add to favourites")) })
                    Text(tr("Значок (эмодзи)", "Badge (emoji)"))
                    EmojiChoices(emoji) { emoji = it }
                    Text(tr("Обложка", "Cover"))
                    CoverChoices(cover) { cover = it }
                    CoverArtChoices(cover, art, plastic, { art = it }, { plastic = it })
                    if (folders.isNotEmpty()) {
                        Text(tr("Папка", "Folder"))
                        FolderPicker(folders, folder) { folder = it }
                    }
                }
            }
        },
        confirmButton = {
            if (confirmDelete) {
                Button(onClick = onDelete) { Text(tr("Удалить", "Delete")) }
            } else {
                Button(onClick = { onSave(title.trim().ifEmpty { nb.title }, cover, folder, favorite, art, plastic, emoji) }) { Text(tr("Сохранить", "Save")) }
            }
        },
        dismissButton = {
            Row {
                if (!confirmDelete) TextButton(onClick = { confirmDelete = true }) { Text(tr("Удалить…", "Delete…"), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) }
            }
        },
    )
}

/** The kinds of cover of the current style (mystic designs or plastic notebooks), in the chosen colour. */
@Composable
private fun CoverArtChoices(color: Int, art: CoverArt, plastic: PlasticKind, onArt: (CoverArt) -> Unit, onPlastic: (PlasticKind) -> Unit) {
    val style = LocalUiStyle.current
    if (style != UiStyle.MYSTIC && style != UiStyle.NOTEBOOK) return
    Text(if (style == UiStyle.MYSTIC) tr("Вид обложки (цвета — как у оригинала)", "Cover look (colours as in the original)") else tr("Вид обложки", "Cover look"))
    @Composable
    fun choice(title: String, on: Boolean, onClick: () -> Unit, cover: @Composable (Modifier) -> Unit) {
        Column(Modifier.width(80.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .border(if (on) 2.5.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    .padding(4.dp),
            ) { cover(Modifier.size(width = 62.dp, height = 86.dp)) }
            Text(
                title,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (style == UiStyle.MYSTIC) {
            for (a in CoverArt.entries) choice(a.title, a == art, { onArt(a) }) { MysticCover(color, "", a, it, compact = true) }
        } else {
            for (k in PlasticKind.entries) choice(k.title, k == plastic, { onPlastic(k) }) { PlasticCover(color, "", 0, k, it, compact = true) }
        }
    }
}

@Composable
private fun SelectMark(selected: Boolean, modifier: Modifier) {
    Box(
        modifier
            .padding(10.dp)
            .size(28.dp)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Text("✓", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FolderDialog(
    folder: Folder,
    folders: List<Folder>,
    onDismiss: () -> Unit,
    onSave: (String, String?) -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
) {
    var name by remember { mutableStateOf(folder.name) }
    var parent by remember { mutableStateOf(folder.parent) }
    var confirmDelete by remember { mutableStateOf(false) }
    val parentName = folders.find { it.id == folder.parent }?.name
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (confirmDelete) tr("Удалить папку «${folder.name}»?", "Delete the folder “${folder.name}”?") else tr("Папка", "Folder")) },
        text = {
            if (confirmDelete) {
                Text(
                    tr("Тетради и вложенные папки не удалятся, а переместятся ", "Notebooks and subfolders are not deleted but moved ") +
                        (if (parentName != null) tr("в папку «$parentName».", "to the folder “$parentName”.") else tr("на верхний уровень.", "to the top level.")),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("Название", "Title")) }, singleLine = true)
                    Text(tr("Находится в", "Located in"))
                    FolderPicker(folders, parent, exclude = FolderTree.subtree(folders, folder.id)) { parent = it }
                }
            }
        },
        confirmButton = {
            if (confirmDelete) {
                Button(onClick = onDelete) { Text(tr("Удалить папку", "Delete folder")) }
            } else {
                Button(onClick = { onSave(name.trim().ifEmpty { folder.name }, parent) }) { Text(tr("Сохранить", "Save")) }
            }
        },
        dismissButton = {
            Row {
                if (!confirmDelete) TextButton(onClick = { confirmDelete = true }) { Text(tr("Удалить…", "Delete…"), color = MaterialTheme.colorScheme.error) }
                if (!confirmDelete) TextButton(onClick = onExport) { Text(tr("Экспорт…", "Export…")) }
                TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) }
            }
        },
    )
}

/** Where to move the chosen notebooks and folders; a new folder can be made on the way. */
@Composable
private fun MoveDialog(
    folders: List<Folder>,
    current: String?,
    exclude: Set<String>,
    count: Int,
    onCreateFolder: (String, String?) -> String,
    onDismiss: () -> Unit,
    onMove: (String?) -> Unit,
) {
    var target by remember { mutableStateOf(current?.takeIf { it !in exclude }) }
    var naming by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Переместить ($count)", "Move ($count)")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Куда", "Where to"))
                FolderPicker(folders, target, exclude = exclude) { target = it }
                TextButton(onClick = { naming = true }) { Text(tr("Новая папка здесь…", "New folder here…")) }
            }
        },
        confirmButton = { Button(onClick = { onMove(target) }) { Text(tr("Переместить", "Move")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) } },
    )
    if (naming) {
        NameDialog(
            title = tr("Новая папка", "New folder"),
            initial = "",
            confirm = tr("Создать", "Create"),
            onDismiss = { naming = false },
            onConfirm = { name ->
                target = onCreateFolder(name, target)
                naming = false
            },
        )
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("Название", "Title")) }, singleLine = true) },
        confirmButton = { Button(onClick = { onConfirm(name.trim().ifEmpty { tr("Папка", "Folder") }) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) } },
    )
}

/** File name without the .pdf extension, used as the new notebook's title. */
private fun displayName(context: Context, uri: Uri): String {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
    return name?.removeSuffix(".pdf")?.removeSuffix(".PDF")?.takeIf { it.isNotBlank() } ?: "PDF"
}
