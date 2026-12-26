package dev.inknotes.ui

import dev.inknotes.data.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** One section of the guide: a title and its entries (a heading and what it does). */
private class Topic(val title: String, val entries: List<Pair<String, String>>)

private val TOPICS = listOf(
    Topic(
        tr("Новое в 0.104", "What's new in 0.104"),
        listOf(
            tr("Боковые панели под планшет (переключатель в Настройках)", "Tablet side toolbars (toggle in Settings)") to tr("Инструменты ввода вынесены на левый край, отмена/повтор, единый контрол цвета с выпадающей палитрой, страницы, поиск и быстрая вставка — на правый край в зону больших пальцев; верхняя панель оставляет только «Назад», название и редкие действия, а меню выделения всплывает прямо рядом с выделенным объектом. В Настройках и «Настроить панели» можно в любой момент переключиться обратно на классические верхние панели.", "Drawing tools move to the left rail; undo/redo, a single colour control with a palette popover, pages, search and quick insert move to the right rail within thumb reach; the top bar keeps only Back, title and rare actions, and the selection bar floats next to the selection. You can switch back to classic top bars any time in Settings or Customise bars."),
            tr("Кнопка «+» для смысловых блоков на листе (переключатель в Настройках)", "Inline “+” semantic blocks on the page (toggle in Settings)") to tr("Прямо в рабочей области появилась кнопка «+» для быстрой вставки оформленных блоков (Заголовок, Термин, Важно, Формула, Пример, Вопрос, Таблица, Фото) в стиле WYSIWYM. Блоки сохраняются как обычные элементы страницы и полностью совместимы с PDF и отменой; кнопку можно отключить в Настройках.", "A floating “+” button right on the canvas lets you quickly insert structured semantic blocks (Heading, Term, Important, Formula, Example, Question, Table, Photo) in a WYSIWYM style. Blocks are native page elements compatible with PDF export and undo, and can be turned off in Settings."),
            tr("Эмодзи на обложках, новые иконки и миниатюры пресетов", "Cover emojis, clearer icons and preset thumbnails") to tr("Для тетрадей можно выбрать мнемонический значок-эмодзи (отображается на обложке в библиотеке и в шапке редактора); перерисованы иконки окна увеличения, формулы, штампа и калькулятора; в диалоге «Какие инструменты показывать?» появились миниатюры-превью; из кебаб-меню библиотеки вынесены на виду синхронизация, корзина и справка.", "Notebooks can carry a mnemonic emoji badge on their cover and in the editor header; Zoom window, Formula, Stamp and Calc icons have been redrawn with clearer metaphors; the toolbar preset picker now shows visual thumbnails; sync, trash and help are promoted out of the library overflow menu."),
        ),
    ),
    Topic(
        tr("Новое в 0.103", "What's new in 0.103"),
        listOf(
            tr("Выделение сохраняется при отмене", "Selection kept on undo") to tr("Кнопка «Отменить» и «Повторить» теперь возвращает выделение объектам (например, после неудачного масштабирования или перемещения копии не нужно выделять и дублировать её заново).", "Undo and Redo now restore the selection to the affected objects (for example, undoing a resize or move of a duplicated copy keeps it selected so you can adjust it right away)."),
            tr("Редактор в цветах выбранной темы", "Editor matches the chosen theme") to tr("Анимация добавления страницы при пролистывании до упора, рамка выделения и её ручки, фон стола вокруг листов, окно увеличения, ответы и графики, транспортир, циркуль, выделение PDF и редактор фото теперь подстраиваются под цвета выбранного стиля (розовый в «Тетрадках», золотой в «Премиум» и «Загадочном» и т. д.).", "The pull-to-add page indicator, selection frame and handles, desk behind pages, zoom window, answers and graphs, protractor, compass, PDF selection and photo editor now match the active style's accent and surface colours (pink in Copybooks, gold in Premium and Mystic, etc.)."),
        ),
    ),
    Topic(
        tr("Новое в 0.102", "What's new in 0.102"),
        listOf(
            tr("Быстрее пролистывание больших тетрадей", "Faster scrolling in large notebooks") to tr("Уехавшие за экран страницы пропускаются при загрузке и рендере, декодирование страниц вынесено с общего дискового потока, а облачная синхронизация работает с фоновым приоритетом.", "Off-screen pages are skipped during loading and rendering, page decoding no longer blocks the shared disk thread, and cloud sync runs at background priority."),
            tr("Надёжность по аудиту", "Reliability fixes from audit") to tr("Исправлено 20 ошибок сохранности данных, многопоточности, синхронизации, PDF, окна увеличения и редактирования фото; добавлены автоматические правила в SafetyRulesTest.", "Fixed 20 bugs across data safety, concurrency, sync, PDF, zoom window and photo editing; added automated rules in SafetyRulesTest."),
        ),
    ),
    Topic(
        tr("Новое в 0.101", "What's new in 0.101"),
        listOf(
            tr("Отмена стирания ответа", "Undo erasing an answer") to tr("Стёртый ластиком ответ, график или красную черту теперь можно вернуть кнопкой «Отменить» (и снова убрать кнопкой «Повторить»).", "An answer, graph or red cross-out erased with the eraser can now be brought back with Undo (and hidden again with Redo)."),
            tr("Быстрее разметка бумаги", "Faster paper ruling") to tr("Точки, сетка, линейка и миллиметровка рисуются пакетно одним вызовом вместо сотен отдельных линий и кругов.", "Dots, grid, ruled and millimetre paper draw in batches instead of hundreds of individual lines and circles."),
        ),
    ),
    Topic(
        tr("Новое в 0.100", "What's new in 0.100"),
        listOf(
            tr("Быстрее рисование и открытие", "Faster drawing and opening") to tr("Страницы рендерятся сразу по полосам (вдвое меньше пиковой памяти), разметка бумаги рисуется только в видимой области, границы штрихов и кисти кешируются, а ластик, лассо и перерисовка при письме работают без лишних выделений памяти.", "Pages render straight into strips (half the peak memory), paper ruling draws only in the visible area, stroke bounds and brushes are cached, and the eraser, lasso and redraws while writing avoid extra allocations."),
            tr("Первый штрих сразу виден", "First stroke shows right away") to tr("Поверхность рисования готовится сразу при открытии тетради, поэтому первый штрих на Android 10 больше не ждёт второго касания.", "The drawing surface is prepared as soon as the notebook opens, so the first stroke on Android 10 no longer waits for a second touch."),
        ),
    ),
    Topic(
        tr("Новое в 0.99", "What's new in 0.99"),
        listOf(
            tr("Проверка выкладки", "Checking the working") to tr("Если в цепочке «… = … = …» или в равенстве чисел (2·3 = 7) стороны не равны, «=» перечёркивается красным. Нажмите на черту — увидите оба значения и сможете поправить прочтение. Округление и отброшенные знаки (0,33 для 1/3) ошибкой не считаются, а если почерк можно прочитать по-разному, черты не будет. Стирается ластиком.", "If the sides of a chain “… = … = …” or of an equality of numbers (2·3 = 7) are not equal, the “=” is crossed out in red. Tap the stroke to see both values and fix the reading. Rounding and cut digits (0.33 for 1/3) are not errors, and if the handwriting can be read more than one way there is no stroke. Erase it with the eraser."),
            tr("Единицы в подстановке", "Units when putting values in") to tr("С включёнными единицами значения с единицами подставляются и считаются: F = 10 Н, m = 2 кг, ниже F/m = даст 5 м/с².", "With units on, values with units are put in and worked out: F = 10 N, m = 2 kg, then F/m = gives 5 m/s²."),
        ),
    ),
    Topic(
        tr("Новое в 0.98", "What's new in 0.98"),
        listOf(
            tr("Перенос выкладки", "Working carried over") to tr("Если строка кончается на «=», а следующая начинается с «=», это одна цепочка: ответ появится только у последнего «=».", "If a line ends with “=” and the next one starts with “=”, it is one chain: the answer appears only at the last “=”."),
            tr("Буквы без значений", "Letters without values") to tr("Известные значения (m = 2 выше на странице) подставляются, остальные буквы остаются: F/m = даст F/2. Если не известно ничего, формула повторяется серым — видно, что она прочитана. Какой переменной не хватает, пишет окно «Как прочитано».", "Known values (m = 2 above on the page) are put in, other letters stay: F/m = gives F/2. If nothing is known, the formula is repeated in grey, so you see it was read. The “How it was read” window says which variable has no value."),
            tr("Стереть ответ", "Erase an answer") to tr("Ответ или график после «=» стирается ластиком и больше не появляется. Чтобы вернуть, перепишите это «=».", "An answer or a graph after “=” can be erased with the eraser and does not come back. To bring it back, write that “=” again."),
        ),
    ),
    Topic(
        tr("Новое в 0.97", "What's new in 0.97"),
        listOf(
            tr("Новая страница потягиванием", "New page by pulling") to tr("В конце последней страницы протяните пальцем вверх дальше упора и держите: внизу появится кружок с плюсом, он заполнится — и добавится новая страница. Отпустите раньше — ничего не произойдёт.", "At the end of the last page, pull up with a finger past the stop and hold: a ring with a plus appears at the bottom and fills, and a new page is added. Let go sooner and nothing happens."),
        ),
    ),
    Topic(
        tr("Новое в 0.96", "What's new in 0.96"),
        listOf(
            tr("Кружки в штампах", "Circles in stamps") to tr("Кружки и точки из штампов (шарнир, маятник, узел, часы и другие) двигаются и меняют размер целиком, как круг из фигуры: без точек-ручек по краю и без прилипания копии.", "Circles and dots from stamps (hinge, pendulum, junction, clock and others) move and resize as a whole, like a circle made from a shape: no handle points along the edge, and a copy does not stick."),
        ),
    ),
    Topic(
        tr("Новое в 0.95", "What's new in 0.95"),
        listOf(
            tr("Почерк остаётся у вас", "Your handwriting stays with you") to tr("«Мой почерк», образцы символов и поправки формул идут только в резервную копию, а не в файл тетрадей, которым делятся. Из резервной копии они берутся только после того, как импорт подтверждён.", "“My handwriting”, symbol samples and formula corrections go only into the backup, not into a notebooks file you share. From a backup they are taken only once the import is confirmed."),
            tr("Синхронизация с WebDAV", "WebDAV sync") to tr("Если папку InkNotes на сервере удалили, тетради на планшете больше не уходят в корзину: они выгружаются в новую папку.", "If the InkNotes folder on the server was deleted, the notebooks on the tablet no longer go to the trash: they go up to a new folder."),
            tr("Без зависаний", "No hangs") to tr("Много незакрытых скобок в формуле не вешает распознавание. Испорченная картинка графика или очень далёкие оси не зависают. Описание графика читается без загрузки всей картинки.", "Many unclosed brackets in a formula no longer hang recognition. A damaged graph picture or far-away axes no longer hang. A graph's description is read without loading the whole picture."),
            tr("Карточки и пароли", "Cards and passwords") to tr("Карточка, которую долго отвечали верно, не начинается заново. Пароль WebDAV, сохранённый без защищённого хранилища, читается правильно.", "A card answered right for a long time no longer starts over. A WebDAV password saved without the secure store is read correctly."),
        ),
    ),
    Topic(
        tr("Новое в 0.94", "What's new in 0.94"),
        listOf(
            tr("Круг и овал", "Circle and ellipse") to tr("Круг и овал из фигуры двигаются и меняют размер целиком: на них больше нет точек-ручек по краю, а копия, положенная рядом, не прилипает к оригиналу. Новый круг записывается меньшим числом точек.", "A circle or ellipse made from a shape moves and resizes as a whole: no more handle points along its edge, and a copy laid next to it no longer sticks to the original. A new circle is stored with fewer points."),
        ),
    ),
    Topic(
        tr("Новое в 0.93", "What's new in 0.93"),
        listOf(
            tr("Лист при экспорте", "Sheet for export") to tr("В окне «Экспорт» — «Лист: светлый / тёмный». Базовые цвета ручек встают на свои места в палитре выбранного листа (белая ручка тёмного листа — чёрная на светлом), добавленные цвета не меняются. Печать — всегда на светлом листе.", "The Export window has “Sheet: light / dark”. The starting pen colours take their places in the chosen sheet's palette (the dark sheet's white pen is black on a light one); colours you added stay as they are. Printing is always on a light sheet."),
            tr("Перо сразу после открытия", "The pen right after opening") to tr("Распознавание формул и поиска ждёт пару секунд после открытия тетради и не работает, пока перо касается экрана; фоновая работа уступает перу.", "Recognition for formulas and search waits a couple of seconds after a notebook opens and pauses while the pen touches the screen; background work gives way to the pen."),
        ),
    ),
    Topic(
        tr("Новое в 0.92", "What's new in 0.92"),
        listOf(
            tr("Сохранность", "Safety of your notes") to tr("Если страница или тетрадь не записалась (нет места), приложение говорит об этом и повторяет запись. Открытая вкладка больше не возвращает старое название, обложку или папку. Запись звука, страница, слой и тетрадь из корзины удаляются только после вопроса. Повреждённый файл расшифровок или повторений карточек откладывается, а не стирается.", "If a page or notebook could not be written (no space), the app says so and tries again. An open tab no longer brings back an old title, cover or folder. A recording, a page, a layer and a notebook in the trash are deleted only after a question. A damaged file of transcripts or card reviews is put aside, not erased."),
            tr("Экспорт из тёмной темы", "Export from the dark theme") to tr("PDF, PNG и печать из тёмной темы — на тёмном листе, как на экране: светлые чернила тёмной палитры больше не пропадают на белом.", "PDF, PNG and print from the dark theme go on the dark paper, as on the screen: the light ink of the dark palette no longer vanishes on white."),
            tr("Синхронизация", "Sync") to tr("Отчёт говорит, какие открытые тетради пропущены. Сбой одной тетради не останавливает остальные, а конфликт больше не плодит копии.", "The report says which open notebooks were skipped. One notebook failing does not stop the others, and a conflict no longer makes copy after copy."),
            tr("Формулы и лекции", "Formulas and lectures") to tr("Суммы и пределы не зависают и не дают ложных ответов (Σ(−1)ᵏ, sin 2πx на бесконечности). «Стоп» расшифровки срабатывает сразу, а «Продолжить» помнит язык.", "Sums and limits no longer hang or give false answers (Σ(−1)ᵏ, sin 2πx at infinity). Transcription “Stop” works at once, and “Continue” keeps the language."),
        ),
    ),
    Topic(
        tr("Новое в 0.91", "What's new in 0.91"),
        listOf(
            tr("Суммы и пределы", "Sums and limits") to tr("В калькуляторе формул (вкладка с интегралами) считаются суммы Σ, произведения Π и пределы lim: Σ k² от 1 до 10 = 385, Σ 1/k² до ∞ ≈ 1,64493, lim sin x / x при x → 0 = 1, односторонние пределы, ∞. Если ряд расходится или предел слева и справа разный, ответа нет — так и сказано.", "The formula calculator (the integrals tab) computes sums Σ, products Π and limits lim: Σ k² from 1 to 10 = 385, Σ 1/k² to ∞ ≈ 1.64493, lim sin x / x as x → 0 = 1, one-sided limits, ∞. When a series diverges or the limits from the two sides differ, there is no answer, and it says so."),
        ),
    ),
    Topic(
        tr("Новое в 0.90", "What's new in 0.90"),
        listOf(
            tr("Поиск по лекциям", "Search in lectures") to tr("Поиск находит слова и в тексте записанных лекций. Результат «🔊» открывает страницу, которую вы писали в тот момент, и включает звук с найденной фразы.", "Search finds words in the text of recorded lectures too. A “🔊” result opens the page you were writing at that moment and plays the sound from the phrase found."),
        ),
    ),
    Topic(
        tr("Новое в 0.89", "What's new in 0.89"),
        listOf(
            tr("Расшифровка лекций", "Lecture transcripts") to tr("«Записи звука… → Расшифровать»: запись превращается в текст на устройстве, без интернета. Модель речи скачивается один раз и только по вашему выбору. Касание фразы включает звук с неё, касание написанного показывает, что тогда говорилось.", "“Sound recordings… → Transcribe”: the recording becomes text on the device, offline. The speech model is downloaded once and only if you choose to. Touching a phrase plays the sound from it; touching your writing shows what was being said then."),
        ),
    ),
    Topic(
        tr("Новое в 0.88", "What's new in 0.88"),
        listOf(
            tr("Лицензии", "Licenses") to tr("В справке появилась тема «Лицензии»: какие открытые библиотеки внутри приложения и на каких условиях.", "Help has a new topic, “Licenses”: which open libraries are inside the app and on what terms."),
        ),
    ),
    Topic(
        tr("Новое в 0.87", "What's new in 0.87"),
        listOf(
            tr("Маленький «=»", "A tiny \"=\"") to tr("«=» из совсем коротких чёрточек (в 3–5 точек, чуть наклонных) теперь находится: значения вроде W = 49,08 после него читаются и используются ниже.", "An \"=\" of very short dashes (3–5 points, a little slanted) is now found: values such as W = 49.08 after it are read and used below."),
        ),
    ),
    Topic(
        tr("Новое в 0.86", "What's new in 0.86"),
        listOf(
            tr("Неравенства", "Inequalities") to tr("Точка, где выражение уходит в бесконечность без смены знака, выкалывается: 1/(x − 1)² > 0 даёт x ∈ (−∞; 1) ∪ (1; +∞), а 1/(x − 1)² > 1 — x ∈ (0; 1) ∪ (1; 2) (раньше — «нет решений»).", "A point where the expression goes to infinity without changing sign is left out: 1/(x − 1)² > 0 gives x ∈ (−∞; 1) ∪ (1; +∞), and 1/(x − 1)² > 1 gives x ∈ (0; 1) ∪ (1; 2) (it was \"no solutions\")."),
            tr("Производные и функции", "Derivatives and functions") to tr("Производная log_x 8 считается (раньше получался 0). sin¹⁰ без аргумента больше не считается как синус 10 радиан — ответа нет, пока запись не закончена; tg 10° и sin B, написанные высоко, читаются как раньше.", "The derivative of log_x 8 is computed (it gave 0). sin¹⁰ with nothing after is no longer taken as the sine of 10 radians: no answer until it is finished; tg 10° and sin B written high are read as before."),
            tr("Ответы с единицами", "Answers with units") to tr("Записанный ответ с единицей сразу после числа (6,24 см, 13,33 кН/см²) читается; запятая перед цифрой с длинным хвостом (215,4) не теряется.", "A written answer with its unit right after the number (6.24 cm, 13.33 kN/cm²) is read; a comma before a digit with a long tail (215.4) is not lost."),
        ),
    ),
    Topic(
        tr("Новое в 0.85", "What's new in 0.85"),
        listOf(
            tr("Надёжность", "Reliability") to tr("Исправлено найденное проверкой кода: синхронизация не удаляет тетрадь, изменённую на другом устройстве; WebDAV не отправляет пароль на чужой адрес; исправления формул не теряются при быстром запуске; при замене тетради её копией сохраняются повторение карточек и поиск по почерку; перо, поднятое вторым пальцем, не оставляет инструмент «висеть».", "Fixed what a code review found: sync no longer deletes a notebook changed on another device; WebDAV never sends the password to another address; formula corrections are not lost at a quick start; replacing a notebook with its copy keeps card reviews and handwriting search; a tool no longer stays \"stuck\" when a second finger lifts."),
            tr("Формулы", "Formulas") to tr("x = 2x − 3 решается как уравнение; 1/(x − 1) = 2 даёт x = 1,5; (−8)^(2/3) = 4. «Итоги» таблицы и «Формула» больше не включают ответы на всех страницах сами — просят включить «Ответы после „=“».", "x = 2x − 3 is solved as an equation; 1/(x − 1) = 2 gives x = 1.5; (−8)^(2/3) = 4. Table \"Totals\" and \"Formula\" no longer turn on answers on every page by themselves: they ask to turn on \"Answers after =\"."),
            tr("Запись звука", "Sound recording") to tr("Если микрофон уже разрешён, запись начинается, даже когда спрашивали только про уведомления.", "With the microphone already allowed, recording starts even when only notifications were asked about."),
        ),
    ),
    Topic(
        tr("Новое в 0.84", "What's new in 0.84"),
        listOf(
            tr("Заставка", "The start") to tr("Переливание по буквам названия вернулось. Движения заставки идут внахлёст с одним плавным замедлением, а тетрадь строится, когда на заставке уже ничего не движется, — рывков нет.", "The gleam over the letters of the name is back. The movements of the start overlap with one smooth slowing, and the notebook is made when nothing on the start moves any more, so nothing jerks."),
        ),
    ),
    Topic(
        tr("Новое в 0.83", "What's new in 0.83"),
        listOf(
            tr("Быстрый запуск", "A quick start") to tr("Заставка короче (около секунды) и плавная: пока поднимается перо, приложение больше ничем не занято. Тетрадь открывается первой: поиск по почерку и синхронизация начинают работу через несколько секунд после запуска, файлы исправлений формул читаются в фоне.", "The start is shorter (about a second) and smooth: while the pen rises the app does nothing else. The notebook opens first: handwriting search and sync start a few seconds after the start, and the formula corrections are read in the background."),
        ),
    ),
    Topic(
        tr("Новое в 0.82", "What's new in 0.82"),
        listOf(
            tr("Скобки в дроби", "Brackets in a fraction") to tr("«(» числителя, чуть заходящая за черту дроби, остаётся в числителе; «(», прочитанная как 1 или потерянная перед числом, возвращается: ∛(6·1,5·(13,5 + 1,5·1,8)/(1·1,3))·10² считается.", "The \"(\" of a numerator reaching a little through the fraction bar stays in the numerator; a \"(\" read as 1 or lost before a number is put back: ∛(6·1.5·(13.5 + 1.5·1.8)/(1·1.3))·10² is computed."),
            tr("Над корнем", "Over a root") to tr("Строка над чертой корня больше не становится его показателем.", "A line over the bar of a root no longer becomes its exponent."),
        ),
    ),
    Topic(
        tr("Новое в 0.81", "What's new in 0.81"),
        listOf(
            tr("Длинные запятые", "Long commas") to tr("Запятая длиной до двух третей строки перед следующей цифрой (2446,59) — запятая, а не индекс.", "A comma up to two thirds of a line long before the next digit (2446.59) is a comma, not an index."),
            tr("Не корень", "Not a root") to tr("«60», написанное одним штрихом с петлями, больше не принимается за знак корня (160,79 / 19,37).", "\"60\" written in one looping stroke is no longer taken for a root sign (160.79 / 19.37)."),
            tr("Скобка у черты", "A bracket at the bar") to tr("Закрывающая скобка числителя, чуть заходящая за черту дроби, остаётся в числителе.", "The closing bracket of a numerator that reaches a little through the fraction bar stays in the numerator."),
        ),
    ),
    Topic(
        tr("Новое в 0.80", "What's new in 0.80"),
        listOf(
            tr("Запятые", "Commas") to tr("Запятая, целиком висящая под цифрой (−31,63), запятая, касающаяся черты дроби сверху (269,15 над чертой), и запятая чуть ниже ног цифр (2446,59 в знаменателе) остаются в своём числе. Если запятая нарисована, а распознавание её пропустило, берётся прочтение с запятой.", "A comma hanging wholly under a digit (−31.63), one touching a fraction bar from above (269.15 over the bar) and one a little below the feet of the digits (2446.59 in a denominator) stay in their number. When a comma is drawn but the reading left it out, the reading with it is taken."),
            tr("Строка над формулой", "The line above a formula") to tr("Цифры и запятая знаменателя строкой выше (160,79 над 2446,59) больше не попадают в формулу ниже.", "The digits and comma of a denominator just above (160.79 over 2446.59) no longer get into the formula below."),
            tr("Буква F", "The letter F") to tr("Две черты F, начатые чуть правее её палочки, больше не принимаются за «=».", "The two bars of an F begun a little right of its stem are no longer taken for \"=\"."),
        ),
    ),
    Topic(
        tr("Новое в 0.79", "What's new in 0.79"),
        listOf(
            tr("Исправление формулы", "Correcting a formula") to tr("После «Готово» в окне «Как прочитано» приложение проверяет, что страница взяла исправление. Если нет — скажет об этом; тогда нажмите на ответ → «Неверно…» → «Сохранить пример»: в пример теперь попадают и набранные формулы.", "After Done in the “How it was read” window the app checks that the page took the correction. If not, it says so; then tap the answer → “Wrong…” → “Save example”: the example now carries the typed formulas too."),
        ),
    ),
    Topic(
        tr("Новое в 0.78", "What's new in 0.78"),
        listOf(
            tr("Скобки", "Brackets") to tr("Высокая скобка, начатая или законченная маленьким крючком, больше не принимается за модуль: −1021,41·(−14,68) считается со скобками.", "A tall bracket begun or ended with a small hook is no longer taken for an absolute value: −1021.41·(−14.68) is computed with brackets."),
            tr("Знаки и запятые в дробях", "Signs and commas in fractions") to tr("Минус перед знаменателем (−0,38 / −3,25), запятая под единицей (22,38 / 1,5) и цифра с запятой, свисающей через черту (160,79), остаются на своих местах.", "A minus before a denominator (−0.38 / −3.25), a comma under a one (22.38 / 1.5) and a digit whose comma hangs through the bar (160.79) stay where they belong."),
            tr("Соседние строки", "Lines close together") to tr("Запятая строки выше, свисающая в следующую строку, и корень строки ниже больше не попадают в формулу. Совсем маленькое «=» находится.", "A comma of the line above hanging into the next line, and a root of the line below, no longer get into a formula. A tiny \"=\" is found."),
            tr("tg 10° и sin", "tg 10° and sin") to tr("tg 10°, написанный мелко после хвоста g, читается как тангенс 10°; «in» в sin, написанное одним штрихом, не теряет точку над i; низко написанное «см» не принимается за минус.", "tg 10° written small after the tail of the g reads as the tangent of 10°; \"in\" of sin written in one stroke keeps the dot of its i; a low, flat \"cm\" is not taken for a minus."),
        ),
    ),
    Topic(
        tr("Новое в 0.77", "What's new in 0.77"),
        listOf(
            tr("Запятые в дробях", "Commas in fractions") to tr("Запятая, свисающая через черту дроби или целиком под цифрой (2446,59 в знаменателе), остаётся запятой в своём числе, а не становится индексом или строкой матрицы.", "A comma hanging across a fraction bar or wholly under a digit (2446,59 in a denominator) stays a comma in its number instead of becoming an index or a row of a matrix."),
            tr("Маленькое «=»", "A small \"=\"") to tr("Совсем короткое «=» (шириной в 3–4 точки) находится, и две записи на строке больше не сливаются в одну.", "A very short \"=\" (3–4 points wide) is found, so two pieces of working on a line no longer merge into one."),
            tr("Единица с запятой", "A one with a comma") to tr("«1» с запятой под ней (11,88) больше не принимается за фигурную скобку.", "A \"1\" with a comma under it (11,88) is no longer taken for a curly brace."),
        ),
    ),
    Topic(
        tr("Новое в 0.76", "What's new in 0.76"),
        listOf(
            tr("Длинная запятая", "A long comma") to tr("Запятая длинной галочкой под цифрой (1021,41; 2446,59) больше не приклеивается к цифре и не поднимает следующие цифры в степень.", "A comma drawn as a long tick under a digit (1021,41; 2446,59) is no longer joined to the digit or raises the digits after it into an exponent."),
            tr("Цепочки вычислений", "Chains of working") to tr("Средняя часть цепочки (F = 118 + 2·40·0,1 = 126) больше не теряется из-за мелких единиц после «=».", "The middle of a chain (F = 118 + 2·40·0,1 = 126) is no longer lost because of small units after the \"=\"."),
        ),
    ),
    Topic(
        tr("Новое в 0.75", "What's new in 0.75"),
        listOf(
            tr("Корни", "Roots") to tr("Длинный плоский знак корня больше не принимается за черту дроби: √(325² + 38²) считается. Показатель, написанный перед корнем без «галочки» (∛), берётся корнем, а не степенью буквы перед ним. Запятые в числах под корнем остаются под корнем.", "A long flat root sign is no longer taken for a fraction bar: √(325² + 38²) is computed. A degree written before a root without a tick (∛) belongs to the root, not as an exponent to the letter before it. Commas in numbers under a root stay under it."),
        ),
    ),
    Topic(
        tr("Новое в 0.74", "What's new in 0.74"),
        listOf(
            tr("Запятая любой формы", "A decimal comma of any shape") to tr("Длинная косая запятая (0,1) и запятая, заходящая под цифру, больше не теряются и не становятся индексом: 2·40·0,1 = 8, а не 80; −0,1169 читается как число.", "A long slanting comma (0,1) or one tucked under the digit is no longer lost or taken for an index: 2·40·0,1 = 8, not 80; −0,1169 reads as a number."),
            tr("Чертёж рядом с формулой", "A drawing beside a formula") to tr("Длинные наклонные линии чертежа рядом с формулой больше не затягивают чертёж в её прочтение.", "Long slanted lines of a drawing beside a formula no longer pull the drawing into its reading."),
        ),
    ),
    Topic(
        tr("Новое в 0.73", "What's new in 0.73"),
        listOf(
            tr("Числа с запятой", "Numbers with a decimal comma") to tr("Цифры после десятичной запятой больше не уходят в степень: 19,63 читается как 19,63, а не 19⁶³. На страницах РГР 7 верно читается заметно больше чисел.", "Digits after a decimal comma no longer go up into an exponent: 19,63 reads as 19,63, not 19⁶³. Many more numbers on the RGR 7 pages read right."),
        ),
    ),
    Topic(
        tr("Новое в 0.72", "What's new in 0.72"),
        listOf(
            tr("Выделенное двигается сразу", "A selection moves at once") to tr("Выделенное пером снова сразу берётся пальцем: правило о ладони больше не отбрасывает такое касание. Ладонью считается только касание мимо выделения и линейки в первые 0,5 с после пера.", "What the pen has selected is taken by a finger at once again: the palm rule no longer drops that touch. Only a touch away from the selection and the ruler within 0.5 s after the pen counts as the palm."),
            tr("Десятичная запятая в дроби", "A decimal comma in a fraction") to tr("Запятая в числителе или знаменателе (327,2 / 24,54) больше не принимается за нижний индекс.", "A comma in a numerator or denominator (327,2 / 24,54) is no longer taken for an index."),
            tr("Меньше лишних ответов", "Fewer stray answers") to tr("Перекладины буквы F больше не принимаются за «=», стрелка оси — за знак «>», строки значений друг под другом — за систему. Неравенство, после которого уже написано «= …», не решается: результат у вас есть.", "The bars of an F are no longer taken for \"=\", the arrowhead of an axis for \">\", or lines of values under each other for a system. An inequality already followed by \"= …\" is not solved: you have the result."),
        ),
    ),
    Topic(
        tr("Новое в 0.71", "What's new in 0.71"),
        listOf(
            tr("Ладонь при письме", "A palm while writing") to tr("Если положить руку на экран во время письма, линия больше не дёргается и не превращается в прямую, прилипшую к соседней линии. Касание сразу после того, как перо поднято (до 0,5 с), мимо выделения и линейки считается ладонью: страница не сдвигается, ничего не отменяется.", "Laying a hand on the screen while writing no longer jerks the line or turns it into a straight line stuck to a nearby one. A touch right after the pen lifts (within 0.5 s), away from the selection and the ruler, is taken as the palm: the page does not move and nothing is undone."),
            tr("Линейка и транспортир вместе", "Ruler and protractor together") to tr("Их можно положить на лист одновременно; пальцы двигают тот, которого коснулись, перо рисует вдоль ближайшего.", "Both can lie on the page at once; fingers move the one they touch, the pen draws along the nearer one."),
            tr("Угол линейки как на окружности", "The ruler's angle as on the unit circle") to tr("Поворот против часовой стрелки — от 0° до 180°, по часовой — от 0° до −180°.", "Turned counter-clockwise it reads 0° to 180°, clockwise 0° to −180°."),
            tr("Запуск без чёрного экрана", "Start without a black screen") to tr("С первого мгновения запуска — бумага и перо логотипа, а не тёмный экран. Затем перо плавно поднимается, под ним появляется название, и всё растворяется в библиотеке. Касание пропускает заставку.", "From the very first moment of the start: paper and the pen of the logo, not a dark screen. Then the pen rises smoothly, the name comes in under it, and it all fades into the library. A tap skips it."),
        ),
    ),
    Topic(
        tr("Новое в 0.70", "What's new in 0.70"),
        listOf(
            tr("Ластик «Обрезка»", "The “Trim” eraser") to tr("Ластик → «Обрезка»: коснитесь линии — уйдёт её кусок до ближайших мест, где она пересекает или касается других линий и фигур. Свободный конец уходит до первого пересечения, линия ни с чем не пересекающаяся — целиком. Можно провести по нескольким линиям сразу; «Отменить» возвращает всё.", "Eraser → “Trim”: touch a line and its piece up to the nearest places where it crosses or touches other lines and shapes goes. A free end goes up to the first crossing, a line that meets nothing goes whole. Sweep over several lines at once; Undo brings it all back."),
            tr("Калькулятор для систем", "The formula keyboard for systems") to tr("В окне «Как прочитана система» — «Нет нужного — набрать формулу»: калькулятор формул, как для одной формулы, по уравнению за раз (кнопки 1, 2, …). Набранное сохраняется, и при новом открытии окно показывает набранное, а не прочитанное.", "In the “How the system was read” window — “Not there — type the formula”: the formula keyboard, as for one formula, an equation at a time (buttons 1, 2, …). What is typed is kept, and the window opens again on what was typed, not on what was read."),
            tr("Исправить функцию графика", "Correct a graph's function") to tr("В окне графика — «Как прочитано»: то же окно с барабанами и калькулятором для формулы y = …. После «Готово» график пересчитывается; картинка графика в тетради перерисовывается на месте с тем же масштабом.", "In a graph's window, “How it was read”: the same window with wheels and the formula keyboard for its y = … formula. After Done the graph follows; a graph picture in the notebook is redrawn in its place with the same view."),
            tr("Калькулятор везде", "The formula keyboard everywhere") to tr("Если запись не удалось разобрать по символам, окно «Как прочитано» больше не закрывается с извинением, а сразу открывает калькулятор формул: наберите, что написано, и нажмите «Готово».", "When the writing could not be taken apart into symbols, the “How it was read” window no longer closes with an apology: it opens on the formula keyboard straight away. Type what is written and press Done."),
            tr("Страницы с решениями", "Pages of worked solutions") to tr("Цепочки вычислений (F = 8a·6a = 68·51 = 3468) больше не решаются как уравнения — раньше на таких страницах появлялись бессмысленные серые ответы. Десятичная запятая под знаменателем (393378/2446,59) больше не теряется.", "Chains of working (F = 8a·6a = 68·51 = 3468) are no longer solved as equations: such pages used to get nonsense grey answers. A decimal comma under a denominator (393378/2446.59) is no longer lost."),
        ),
    ),
    Topic(
        tr("Новое в 0.69", "What's new in 0.69"),
        listOf(
            tr("Системы с широкой скобкой", "Systems with a wide brace") to tr("Если концы фигурной скобки загибаются над первыми буквами (a/b в первой строке, a во второй), эти буквы больше не теряются: система читается целиком.", "When the ends of the curly brace curl over the first letters (a/b on the first line, a on the second), those letters are no longer lost: the whole system is read."),
            tr("Минус в степени", "A minus in an exponent") to tr("Короткий минус в степени — минус, а не точка умножения, и единица после него — единица, а не штрих: x⁻¹ и 2ᵖ⁻¹ читаются верно.", "A short minus in an exponent is a minus, not a multiplication dot, and the 1 after it is a 1, not a prime: x⁻¹ and 2ᵖ⁻¹ read right."),
        ),
    ),
    Topic(
        tr("Новое в 0.68", "What's new in 0.68"),
        listOf(
            tr("x из двух дуг", "An x of two arcs") to tr("x, написанный двумя дугами «)(», читается как одна буква: раньше половинка могла уйти в индекс или степень.", "An x written as two arcs \")(\" reads as one letter: before, a half could go into an index or an exponent."),
            tr("Знак после дроби", "A sign after a fraction") to tr("Плюс или минус сразу после дроби на уровне её черты — на строке, а не индекс дроби: a/b + 1 больше не читается как a/b₊1.", "A plus or minus right after a fraction, level with its bar, is on the line, not an index of the fraction: a/b + 1 no longer reads as a/b₊1."),
        ),
    ),
    Topic(
        tr("Новое в 0.67", "What's new in 0.67"),
        listOf(
            tr("Итоги таблицы", "Table totals") to tr("Выделите таблицу лассо и нажмите «Итоги»: под каждым столбцом и справа от каждой строки, где хотя бы два числа, появятся сумма (Σ) и среднее. Слова и пустые клетки не считаются. Это обычный текст: его можно сдвинуть, изменить или удалить, «Отменить» убирает всё сразу.", "Select a table with the lasso and press “Totals”: under every column and to the right of every row with at least two numbers, the sum (Σ) and the average appear. Words and empty cells are left out. It is ordinary text: move, edit or delete it; Undo removes it all at once."),
            tr("Карточки по FSRS", "Cards with FSRS") to tr("Когда вернуть карточку, теперь решает FSRS — алгоритм Anki: он учитывает, насколько карточка трудная и сколько прошло времени. Лёгкие карточки уходят надолго, трудные возвращаются чаще. Прежний прогресс сохраняется.", "When a card comes back is now decided by FSRS, Anki's algorithm: it weighs how hard the card is and how much time has passed. Easy cards go away for long, hard ones come back more often. Earlier progress is kept."),
        ),
    ),
    Topic(
        tr("Новое в 0.66", "What's new in 0.66"),
        listOf(
            tr("Уравнения", "Equations") to tr("Если в уравнении прочиталось две неизвестные (9a + 6 = 2 как «ga + 6 = 2») или у него вышло «нет решений», программа пробует другие прочтения — цифру вместо похожей буквы, букву x вместо нуля — и показывает решение серым «под вопросом» с причиной. Нажмите на ответ, чтобы проверить прочтение.", "When an equation reads with two unknowns (9a + 6 = 2 as \"ga + 6 = 2\") or comes out with no solutions, the app tries other readings — a digit for a lookalike letter, x for a zero — and shows the solution grey, \"unsure\", with the reason. Tap the answer to check the reading."),
        ),
    ),
    Topic(
        tr("Новое в 0.65", "What's new in 0.65"),
        listOf(
            tr("Окно «Как прочитано»", "The \"As read\" window") to tr("Окно показывает ровно то прочтение, по которому посчитан ответ на странице, и только те штрихи, что в него вошли (без слова «Ответ:» перед формулой).", "The window shows exactly the reading the page computed its answer from, and only the strokes that went into it (without a word like \"Answer:\" before the formula)."),
            tr("Буква t", "The letter t") to tr("t с крючком внизу больше не принимается за плюс: после t = 7 строка 2t = даёт 14.", "A t with a hook at the bottom is no longer taken for a plus: after t = 7, 2t = gives 14."),
            tr("Перечёркнутая 7 в дроби", "A crossed 7 in a fraction") to tr("Перекладина семёрки над дробной чертой больше не принимается за «=»: 7/9 + 4/3 = считается целиком.", "The bar of a crossed 7 over a fraction bar is no longer taken for \"=\": 7/9 + 4/3 = is computed whole."),
            tr("Подпись перед формулой", "A label before a formula") to tr("Слово с двоеточием перед формулой («Ответ: 2 + 3 =») не входит в неё, даже если написано вплотную.", "A word with a colon before a formula (\"Answer: 2 + 3 =\") is not part of it, even written close."),
            tr("Меньше неверных ответов", "Fewer wrong answers") to tr("Если начало формулы перед «=» не прочиталось, программа больше не считает один её хвост (из 7/9 + 4/3 = не выйдет 4/3). Вместо неверного ответа — метка «?», нажмите, чтобы исправить.", "When the start of a formula before \"=\" does not read, the app no longer computes just its tail (7/9 + 4/3 = will not give 4/3). Instead of a wrong answer there is a \"?\" mark: tap it to correct."),
        ),
    ),
    Topic(
        tr("Новое в 0.64", "What's new in 0.64"),
        listOf(
            tr("Индексы", "Indices") to tr("Цифра сразу после буквы — её индекс, даже если опущена не очень низко: x1 читается как x₁, а не x·1. Если нужно умножение, пишите 2x или x·2.", "Digits right after a letter are its index even when not written very low: x1 reads as x₁, not x·1. For a product, write 2x or x·2."),
            tr("Скобки со степенями", "Brackets with exponents") to tr("Скобка, внутри которой есть степень, больше не принимается за матрицу: (x³ − x² − x) и n(n² + 2) читаются как скобки.", "A bracket with an exponent inside is no longer taken for a matrix: (x³ − x² − x) and n(n² + 2) read as brackets."),
            tr("Длинная дробная черта", "A long fraction bar") to tr("Под длинной чертой знаменатель может стоять дальше от неё.", "Under a long bar the denominator may stand farther from it."),
        ),
    ),
    Topic(
        tr("Новое в 0.63", "What's new in 0.63"),
        listOf(
            tr("Меньше неверных ответов", "Fewer wrong answers") to tr("Одиночная палочка, которую программа читала как букву l или I, теперь сначала считается единицей — так бывает почти всегда. Если буква l уже есть на странице (например, длина l = 2 м), она остаётся буквой. Из вариантов прочтения реже выбираются странные буквы: 5π, а не 5T; x, а не æ.", "A lone upright the app read as the letter l or I is now taken as a 1 first — it almost always is. If the page already has the letter l (say, a length l = 2 m), it stays a letter. Of the ways to read a formula, odd letters are chosen less often: 5π, not 5T; x, not æ."),
        ),
    ),
    Topic(
        tr("Новое в 0.62", "What's new in 0.62"),
        listOf(
            tr("Формулы читаются внимательнее", "Formulas are read more carefully") to tr("Если программа слепила два символа в один или разрезала один на два, она читает их ещё и по одному. Выученные из исправлений замены и ваши образцы почерка теперь работают и в таких местах. Штрих и градус наверху справа могут оказаться степенью 1 или 0, если иначе формула не считается.", "When the app runs two symbols together or cuts one in two, it also reads them one by one. Replacements learned from your corrections and your own handwriting samples now work there too. A prime or a degree sign at the top right may turn out to be an exponent 1 or 0 when the formula does not compute otherwise."),
            tr("Поверхности z = f(x, y)", "Surfaces z = f(x, y)") to tr("Из вариантов прочтения выбирается тот, где есть и x, и y: z = x + y, а не z = x + 4.", "Of the ways to read it, the one with both x and y is taken: z = x + y, not z = x + 4."),
        ),
    ),
    Topic(
        tr("Новое в 0.61", "What's new in 0.61"),
        listOf(
            tr("Масштаб осей отдельно", "Each axis on its own") to tr("В окне графика двумя пальцами: разведите их по горизонтали — растягивается ось x, по вертикали — ось y, наискосок — обе. Кнопка «1:1» внизу окна делает единицу по x равной единице по y — клетки становятся квадратными, и масштаб меняется сразу по обеим осям. Так и сохраняется в тетради. «Вписать» теперь называется «Исходный вид».", "In the graph's window, with two fingers: spread them sideways to stretch x, up and down to stretch y, slantwise for both. “1:1” at the bottom of the window makes a unit on x as long as one on y — square cells — and zoom then works on both axes alike. It is kept so in the notebook. “Fit” is now called “First view”."),
        ),
    ),
    Topic(
        tr("Новое в 0.60", "What's new in 0.60"),
        listOf(
            tr("Поверхности тоже", "Surfaces too") to tr("Окно графика открывается и у поверхностей z = f(x, y): коснитесь окна, затем одним пальцем вращайте и наклоняйте поверхность, двумя — приближайте и отдаляйте. «В тетрадь» кладёт её на страницу картинкой в том повороте, как в окне; повторное касание выделенной картинки снова открывает окно.", "The graph's window opens for surfaces z = f(x, y) too: tap the window, then turn and tilt the surface with one finger, zoom with two. “To the page” puts it on the page as a picture turned as in the window; tapping the selected picture again opens the window."),
            tr("Удаление точек", "Removing points") to tr("В режиме управления внизу окна: «Ставить точки», «Удалить точку» (сначала коснитесь точки — она обведётся) и «Убрать все». Долгое касание по точке тоже её убирает.", "While working the graph, at the bottom of the window: “Put points”, “Remove point” (tap a point first — it gets a ring) and “Remove all”. A long press on a point removes it too."),
        ),
    ),
    Topic(
        tr("Новое в 0.59", "What's new in 0.59"),
        listOf(
            tr("Окно графика", "The graph's window") to tr("Коснитесь графика на странице — он откроется в отдельном окне поверх страницы. Окно двигается за заголовок, размер меняется за правый нижний угол. На графике отмечены и подписаны точки пересечения кривых и места, где кривые пересекают оси, слева вверху — какая кривая какая. «Исходный вид» возвращает вид, с которым окно открылось, «✕» закрывает без изменений.", "Tap a graph on the page — it opens in a window of its own over the page. Move the window by its title, size it by its bottom-right corner. Where the curves cross each other and the axes is marked and signed, with which curve is which at the top left. “First view” goes back to the view the window opened with, “✕” closes without changes."),
            tr("Управление графиком", "Working the graph") to tr("Коснитесь графика в окне — рамка станет цветной, и пальцы управляют графиком, а страница стоит: один палец двигает, два — меняют масштаб. Касание показывает значение кривой в этом месте (касание отметки — точное пересечение). Долгое касание ставит точку; с включённой «Точкой» касание ставит точку, касание точки — убирает. Точка рядом с кривой ставится на кривую. «Готово» выключает управление.", "Tap the graph in the window — the frame turns colour, and your fingers work the graph while the page stays still: one finger moves it, two zoom. A tap shows the curve's value there (a tap on a mark — the exact crossing). A long press puts a point; with “Point” on, a tap puts a point and a tap on a point takes it away. A point near a curve goes onto the curve. “Done” turns this off."),
            tr("График в тетради", "The graph in the notebook") to tr("«В тетрадь» кладёт то, что видно в окне, — масштаб, сдвиг, точки, подписи — на страницу картинкой, на место маленького графика. Это обычная картинка: касание выделяет её, её можно двигать и растягивать за ручки, копировать, удалять. Коснитесь выделенного графика ещё раз — снова откроется окно; «Сохранить» обновит картинку. Всё о графике хранится в самом файле картинки, поэтому он открывается и после синхронизации и восстановления из копии.", "“To the page” puts what the window shows — zoom, shift, points, labels — on the page as a picture, in place of the small graph. It is an ordinary picture: a tap selects it, it moves and stretches by its handles, copies, deletes. Tap the selected graph again and its window opens; “Save” updates the picture. Everything about the graph is kept in the picture's own file, so it opens again after syncing and restoring from a backup."),
        ),
    ),
    Topic(
        tr("Новое в 0.57", "What's new in 0.57"),
        listOf(
            tr("Цвета не подменяются", "Colours are never swapped") to tr("Раньше белый на светлой бумаге показывался чёрным, а чёрный на тёмной — светлым. Теперь цвет всегда тот, что вы выбрали. У светлой и тёмной бумаги свои палитры со своими добавленными цветами; при смене темы ручка переходит на тот же номер в другой палитре. Записи, сделанные чёрным на светлой бумаге, на тёмной остаются чёрными.", "White on light paper used to show black, and black on dark paper light. Now a colour is always the one you chose. Light and dark paper have palettes of their own, each with its own added colours; when the theme changes the pen moves to the same place in the other palette. Notes written in black on light paper stay black on dark paper."),
            tr("Ручки со всех сторон", "Handles on every side") to tr("У выделения — фигуры, картинки, текста — ручки на всех четырёх углах (в пропорции) и на всех четырёх сторонах (в одну сторону). Противоположный угол или сторона остаётся на месте.", "A selection — a shape, a picture, text — has handles on all four corners (in proportion) and on all four sides (one way). The opposite corner or side stays put."),
        ),
    ),
    Topic(
        tr("Новое в 0.56", "What's new in 0.56"),
        listOf(
            tr("Привязка линий — по кнопке", "Binding lines — on a button") to tr("Раньше любые прямые и стрелки, касающиеся фигуры, тянулись за ней — и дублированный чертёж связывался с оригиналом. Теперь линии сами не привязываются. Где линия должна следовать за фигурой, выделите её и нажмите «Привязать»; «Отвязать» снимает. Привязанные линии в выделении отмечены кружками на концах.", "Any lines and arrows touching a shape used to follow it — and a duplicated drawing got tied to its original. Now lines are not bound by themselves. Where a line should follow a shape, select it and tap “Bind”; “Unbind” undoes it. Bound lines show rings on their ends when selected."),
            tr("Обрезка картинки", "Cropping a picture") to tr("Рамка сначала стоит по краям картинки; тяните её углы или стороны внутрь.", "The frame starts on the picture's edges; drag its corners or sides in."),
        ),
    ),
    Topic(
        tr("Новое в 0.54", "What's new in 0.54"),
        listOf(
            tr("Надёжнее", "More reliable") to tr("Исправления формул, выученный почерк и «мой почерк для ответов» записываются так, что обрыв записи их не портит, и теперь входят в резервную копию: на новом планшете они вернутся вместе с тетрадями (только туда, где ещё ничего не выучено).", "Formula corrections, the learned handwriting and “my handwriting for answers” are written so that a cut-off write cannot spoil them, and they are now in the backup: on a new tablet they come back with the notebooks (only where nothing was learned yet)."),
            tr("WebDAV только по https", "WebDAV over https only") to tr("Адрес без https:// не принимается: пароль ушёл бы открытым текстом. Исключение — сервер в домашней сети (192.168.…, 10.…, .local).", "An address without https:// is refused: the password would go in the open. A server on your home network (192.168.…, 10.…, .local) is the exception."),
            tr("Markdown и «Выровнять»", "Markdown and “Straighten”") to tr("Повторный экспорт в ту же папку получает новое имя и свои картинки. «Выровнять» больше не опускает показатели степени на строку.", "Exporting again into the same folder takes a new name with its own pictures. “Straighten” no longer drops exponents onto the line."),
        ),
    ),
    Topic(
        tr("Новое в 0.53", "What's new in 0.53"),
        listOf(
            tr("Ответы вашим почерком", "Answers in your handwriting") to tr("Настройки в библиотеке → «Формулы» → «Записать мой почерк…». Напишите по одному цифры 0–9, запятую, точку, минус, плюс, дробную черту, скобки, «=», x, √, π, °, ∞, e и знак умножения — высотой между двумя линиями. Каждый знак можно написать до трёх раз, ответы берут их по очереди, чтобы две одинаковые цифры не были копиями. После «Готово» ответы после «=» рисуются вашими штрихами. Ответ, в котором есть незаписанный знак, и сообщения об ошибках остаются печатными. Выключить — переключатель «Ответы моим почерком». Хранится только на устройстве.", "Settings in the library → “Formulas” → “Write my handwriting…”. Write the digits 0–9, comma, point, minus, plus, slash, brackets, “=”, x, √, π, °, ∞, e and the times dot one at a time, as tall as the space between the two lines. Each can be written up to three times; answers take them in turn so two equal digits are not copies. After “Done”, answers after “=” are drawn with your strokes. An answer with a sign you did not write, and error messages, stay in print. Turn it off with “Answers in my handwriting”. Kept on the device only."),
        ),
    ),
    Topic(
        tr("Новое в 0.52", "What's new in 0.52"),
        listOf(
            tr("Проверка орфографии", "Spell check") to tr("Меню → «Орфография»: строки текущей страницы распознаются, а слова проверяет служба проверки правописания Android — та, что у вашей клавиатуры. У большинства клавиатур она работает на устройстве, но некоторые проверяют слова на своём сервере: тогда распознанные слова уходят разработчику клавиатуры. Сама InkNotes никуда их не отправляет. Слова, похожие на ошибку, подчёркиваются красной волной. Коснитесь слова пальцем — появятся варианты; «Это верно» больше не будет подчёркивать это слово. Формулы, сокращения заглавными (МФТИ) и имена функций (sin, lim) не проверяются. Подчёркивание пропадает, как только на странице что-то изменится.", "Menu → “Spelling”: the lines of the current page are recognised and the words are checked by Android's spell checker service — your keyboard's. Most keyboards check on the device, but some check words on their server: then the recognised words go to the keyboard's maker. InkNotes itself sends them nowhere. Words that look misspelt get a red wavy line. Tap one with a finger to see suggestions; “It is right” stops marking that word. Formulas, abbreviations in capitals and function names (sin, lim) are not checked. The lines go away as soon as anything on the page changes."),
            tr("Если не работает", "If it does not work") to tr("Нужно включённое распознавание почерка (поиск по почерку в библиотеке) и проверка правописания в системе: Настройки Android → Язык и ввод → Проверка правописания. Подчёркнутое слово может быть и ошибкой распознавания, а не вашей.", "Handwriting recognition must be on (handwriting search in the library), and so must the system's spell checker: Android settings → Language & input → Spell checker. An underlined word may also be misread rather than misspelt."),
        ),
    ),
    Topic(
        tr("Новое в 0.51", "What's new in 0.51"),
        listOf(
            tr("Кисть под пером", "The brush under the pen") to tr("Держите перо над страницей, не касаясь: под ним видно, чем оно будет рисовать — точку размером и цветом кисти, у маркера — плоский кончик, у ластика — пунктирный круг. Работает, если перо и планшет сообщают о наведении (M-Pencil на MatePad — да).", "Hold the pen above the page without touching: under it you see what it will draw with — a dot of the brush's size and colour, the marker's flat tip, a dashed ring for the eraser. Works when the pen and tablet report hovering (M-Pencil on a MatePad does)."),
            tr("Тактильный отклик", "Haptic feedback") to tr("Лёгкий щелчок, когда фигура выпрямилась, стёрт целый штрих, линейка встала на 0°, 45° или 90°, лассо что-то выделило, отменено двумя или повторено тремя пальцами. Если щелчков нет — проверьте, включена ли вибрация при касании в настройках Android.", "A light tick when a shape snaps, a whole stroke is erased, the ruler meets 0°, 45° or 90°, the lasso selects something, two fingers undo or three redo. No ticks? Check that touch vibration is on in Android's settings."),
            tr("Где выключить", "Where to turn them off") to tr("Настройки в библиотеке → «Тактильный отклик» и «Кисть под пером».", "Settings in the library → “Haptic feedback” and “Brush under the pen”."),
        ),
    ),
    Topic(
        tr("Новое в 0.50", "What's new in 0.50"),
        listOf(
            tr("Шкала у числа", "A scale for a number") to tr("Напишите, например, «a = 3», а ниже формулы и графики с a. Коснитесь пальцем числа 3 — под страницей появится линейка. Тяните её или нажимайте − и +: ответы и графики, где есть a, пересчитываются сразу. Шаг — последняя написанная цифра (у 2,5 — 0,1), кнопки ×10 и ÷10 его меняют. «Готово» оставляет новое значение: поверх написанного числа будет плашка с ним. Чтобы вернуть написанное, коснитесь плашки и нажмите «Как написано».", "Write, say, “a = 3”, with formulas and graphs using a below it. Tap the 3 with a finger: a ruler appears under the page. Drag it or tap − and +: the answers and graphs with a change at once. The step is the last written digit (0.1 for 2.5); ×10 and ÷10 change it. “Done” keeps the new value: a chip with it covers the written number. To go back, tap the chip and press “As written”."),
        ),
    ),
    Topic(
        tr("Новое в 0.49", "What's new in 0.49"),
        listOf(
            tr("Выровнять почерк", "Straighten handwriting") to tr("Обведите строки лассо и нажмите «Выровнять» на панели выделения. Наклонная строка становится ровной, слова встают на одну линию, слово намного мельче или крупнее остальных подтягивается к ним, промежутки между словами становятся ровнее. Сами буквы не меняются — это ваш почерк. Черты дробей, подчёркивания и рисунки остаются на месте. «Отменить» возвращает как было.", "Circle lines with the lasso and tap “Straighten” on the selection bar. A sloping line is made level, words are set on one line, a word much smaller or larger than the others is brought closer to their size, and the gaps between words become more even. The letters themselves do not change — it is your handwriting. Fraction bars, underlines and drawings stay where they are. “Undo” brings everything back."),
        ),
    ),
    Topic(
        tr("Новое в 0.48", "What's new in 0.48"),
        listOf(
            tr("Несколько функций на одном графике", "Several functions on one graph") to tr("Напишите функции с разными именами одну под другой — f(x) = x², а строкой ниже g(x) = 2x + 1: они рисуются на одном графике, каждая своим цветом, а в углу графика — какая где. До четырёх функций; строки должны идти подряд и начинаться примерно на одной высоте слева. Строки y = … подряд и функции, написанные далеко друг от друга, по-прежнему получают каждая свой график.", "Write functions with different names one under another — f(x) = x², and on the next line g(x) = 2x + 1: they are drawn on one graph, each in its own colour, with which is which in the graph's corner. Up to four functions; the lines must follow one another and start about level on the left. Lines of y = … in a row, and functions written far apart, still get a graph each."),
        ),
    ),
    Topic(
        tr("Новое в 0.47", "What's new in 0.47"),
        listOf(
            tr("Экспорт в Markdown для Obsidian", "Export to Markdown for Obsidian") to tr("Экспорт → «Markdown (Obsidian)» → «Сохранить…» и выберите папку хранилища Obsidian. Появится заметка .md с заголовком, датой и тегом inknotes и папка с картинками страниц. В заметке под каждой страницей — рукописный текст, распознанный поиском по почерку (если он включён), и формулы страницы в LaTeX с ответами.", "Export → “Markdown (Obsidian)” → “Save…” and pick your Obsidian vault folder. A .md note appears with a title, date and the inknotes tag, and a folder of page pictures. Under each page the note has the handwriting read by handwriting search (if it is on) and the page's formulas in LaTeX with their answers."),
        ),
    ),
    Topic(
        tr("Новое в 0.46", "What's new in 0.46"),
        listOf(
            tr("Яндекс Диск, Nextcloud — WebDAV", "Yandex Disk, Nextcloud — WebDAV") to tr("«Ещё → Синхронизация…» в библиотеке: вверху выберите «Яндекс Диск, Nextcloud (WebDAV)», впишите адрес сервера, логин и пароль приложения и нажмите «Подключить». Для Яндекс Диска адрес https://webdav.yandex.ru, пароль приложения создаётся на id.yandex.ru → Безопасность → Пароли приложений. Дальше всё как с Google Диском: тетради лежат файлами в папке InkNotes, изменения идут в обе стороны, изменённая в двух местах тетрадь сохраняется дважды, удалённая уходит в корзину. Пароль хранится на планшете зашифрованным.", "“More → Sync…” in the library: at the top choose “Yandex Disk, Nextcloud (WebDAV)”, enter the server address, login and app password, and press “Connect”. For Yandex Disk the address is https://webdav.yandex.ru, and an app password is made at id.yandex.ru → Security → App passwords. From then on it is as with Google Drive: notebooks are files in the InkNotes folder, changes go both ways, a notebook changed in two places is kept twice, a deleted one goes to the trash. The password is kept encrypted on the tablet."),
        ),
    ),
    Topic(
        tr("Новое в 0.45", "What's new in 0.45"),
        listOf(
            tr("Как высоко вы пишете степени", "How high you write exponents") to tr("Окно «Как прочитано» запоминает и то, где стоит каждый символ: индекс, на строке или степень. Когда таких примеров накопится достаточно (от восьми, и не только одного вида), а новый символ стоит так же, как пять ваших ближайших примеров одного вида, раскладка следует вашей привычке. Например, двойка, написанная чуть выше строки, станет степенью, если вы так её поправляли.", "The “How it was read” window also keeps where each symbol stands: an index, on the line or an exponent. Once there are enough such examples (eight or more, of more than one kind) and a new symbol stands like your five nearest examples of one kind, the layout follows your habit. A 2 written a little above the line, for instance, becomes an exponent if that is how you corrected it."),
            tr("Ваш почерк — второй голос", "Your handwriting as a second voice") to tr("Каждое «Готово» в окне «Как прочитано» запоминает, как вы пишете каждый символ формулы. Когда новый символ очень похож на ваш запомненный, а распознавание прочитало иначе, ваш вариант идёт следующим (у одиночного символа, если похож почти точно, — первым), а ответ становится «под вопросом», где они расходятся. На барабане ваш вариант стоит вторым. Нужно хотя бы два образца символа; чем больше исправлений, тем лучше. Всё хранится только на устройстве; в настройках видно, сколько символов запомнено, и есть «Забыть мой почерк».", "Every “Done” in the “How it was read” window keeps how you write each symbol of the formula. When a new symbol is very like one of yours and recognition read it otherwise, your reading comes next (for a lone symbol that is almost exactly alike, first), and the answer becomes uncertain where they disagree. On the wheel your symbol comes second. At least two samples of a symbol are needed; the more corrections, the better. Everything stays on the device; the settings show how many symbols are kept, and “Forget my handwriting” clears them."),
        ),
    ),
    Topic(
        tr("Новое в 0.44", "What's new in 0.44"),
        listOf(
            tr("Калькулятор формул", "Formula keyboard") to tr("В окне «Как прочитано» — «Нет нужного — набрать формулу»: вместо барабанов калькулятор, сразу заполненный тем, что прочитано. Шаблоны с пустыми местами □ на десяти вкладках: структура (дроби, степени, индексы, корни, скобки), анализ (интегралы с пределами, производные, пределы, суммы), функции, графики, латиница, греческие буквы, множества и логика, векторы и матрицы, сравнения, единицы. Справа — цифры и знаки, ← → по формуле, «след. □» — к следующему пустому месту.", "In the “How it was read” window — “Not there — type the formula”: a formula keyboard instead of the wheels, filled with what was read. Templates with empty places □ on ten tabs: structure (fractions, powers, indexes, roots, brackets), calculus (integrals with limits, derivatives, limits, sums), functions, graphs, Latin and Greek letters, sets and logic, vectors and matrices, relations, units. On the right, digits and signs, ← → through the formula, “next □” to the next empty place."),
            tr("Поиск и LaTeX", "Search and LaTeX") to tr("Символ можно найти по названию: «интеграл», «не равно», «тета», «ом». Кто знает LaTeX — «Ввести LaTeX».", "A symbol can be found by name: “integral”, “not equal”, “theta”, “ohm”. Those who know LaTeX — “Type LaTeX”."),
            tr("Что не считается", "What does not compute") to tr("Пределы, суммы, множества и подобное приложение пока не считает: так и пишет, а формула всё равно закрепляется как написана.", "Limits, sums, sets and the like are not computed yet: the app says so, and the formula is still kept as written."),
        ),
    ),
    Topic(
        tr("Новое в 0.43", "What's new in 0.43"),
        listOf(
            tr("Как прочитано: исправить формулу", "How it was read: correct a formula") to tr("Касание серого ответа «?» открывает окно: слева ваша запись, справа — как она прочитана и какой выходит ответ. Под ними — барабан для каждого символа: прокрутите его или нажмите вариант. Под барабаном — где стоит символ: индекс, на строке или степень, а ✕ убирает лишнее (точку от i, прочитанную отдельно, случайный штрих). Ответ и график пересчитываются сразу. Символы, в которых распознавание не уверено, выделены жёлтым; длинная формула прокручивается вбок. «Готово» закрепляет исправление за этими штрихами — страница считается по нему, пока вы их не измените.", "Tapping a grey “?” answer opens a window: your writing on the left, how it was read and the answer it gives on the right. Below, a wheel per symbol: turn it or tap a choice. Under a wheel, where the symbol stands: an index, on the line or an exponent; ✕ takes out a stray mark (the dot of an i read on its own, a slip). The answer and graph follow at once. Symbols recognition is not sure of are amber; a long formula scrolls sideways. “Done” pins the correction to these strokes: the page uses it until you change them."),
            tr("Метка «?» вместо пустоты", "A “?” mark instead of nothing") to tr("Если после «=» ничего не появилось или у y = … не построился график, там теперь пунктирная метка «?» («нет графика?»). Касание открывает то же окно. У любого ответа есть «Как прочитано…» в его окне. Системы уравнений тоже: в окне барабаны всех уравнений подряд, под номерами, и ответ системы пересчитывается сразу.", "When nothing appeared after “=” or y = … got no graph, there is now a dashed “?” mark (“no graph?”). Tapping it opens the same window. Any answer has “How it was read…” in its window. Systems of equations too: the window has the wheels of every equation in a row, numbered, and the system’s answer follows at once."),
            tr("Набрать формулу", "Type the formula") to tr("Если нужного символа нет на барабанах — «Нет нужного — набрать формулу»: формулу можно поправить как текст (x^{2}, \\frac{a}{b}, \\sqrt{x}).", "If the symbol needed is not on the wheels — “Not there — type the formula”: the formula can be corrected as text (x^{2}, \\frac{a}{b}, \\sqrt{x})."),
            tr("Учиться почерку", "Learning your handwriting") to tr("С галочкой «Учиться моему почерку» исправления запоминаются: символ, который вы трижды поправили одинаково, дальше читается так сразу, а на барабанах ваш вариант стоит вторым. Всё хранится только на устройстве; в настройках можно выключить и «Забыть мой почерк».", "With “Learn my handwriting” ticked, corrections are kept: a symbol you corrected the same way three times is read so from then on, and your choice comes second on the wheels. Everything stays on the device; in the settings it can be turned off, and “Forget my handwriting” clears it."),
            tr("Всё ли верно?", "Is this right?") to tr("Когда только что написанная формула под вопросом или не посчиталась, внизу появляется вопрос «Правильно прочитана формула?» — без всплывающего окна, писать он не мешает. В настройках: только при сомнении, иногда даже когда уверены, или никогда.", "When a formula just written is uncertain or did not compute, a question “Was the formula read right?” appears at the bottom — no pop-up, it does not get in the way of writing. In the settings: only when unsure, sometimes even when sure, or never."),
        ),
    ),
    Topic(
        tr("Новое в 0.42", "What's new in 0.42"),
        listOf(
            tr("Ответ под вопросом — чаще и честнее", "Answers not certain — more often, more honestly") to tr("Ответ показывается серым со знаком «?», и когда распознаватель почерка сам не уверен, что написано (прочитал по-разному). Касание по ответу покажет другие возможные прочтения. Уравнения тоже: x2 = 4 на границе между «x·2» и «x²» даст серый ответ с обоими вариантами.", "An answer is shown grey with a “?” also when the handwriting reader itself is not sure what is written (it read it in different ways). Tap the answer to see the other possible readings. Equations too: x2 = 4 on the edge between “x·2” and “x²” gives a grey answer with both."),
            tr("Корни и показатели", "Roots and exponents") to tr("√(1 + √2): первая цифра сразу за знаком корня больше не выпадает из-под корня. Показатель в показателе тоже читается: e^(−x²), 2^(m^p).", "√(1 + √2): the first digit right after the root sign no longer falls outside the root. An exponent of an exponent reads too: e^(−x²), 2^(m^p)."),
            tr("Если ответ неверный", "When an answer is wrong") to tr("Нажмите на него и «Неверно…»: такие примеры пополняют проверку, которая теперь гоняет каждую версию на тысячах рукописных формул.", "Tap it and “Wrong…”: such examples join the check that now runs every version on thousands of handwritten formulas."),
        ),
    ),
    Topic(
        tr("Новое в 0.41", "What's new in 0.41"),
        listOf(
            tr("Ответ под вопросом", "Answers not certain") to tr("Если написанное можно прочитать по-разному (показатель это или просто цифра, индекс или нет) и ответы при этом расходятся, ответ показывается серым со знаком «?». Касание по нему покажет другие возможные ответы. Раньше в таких местах мог появиться уверенный неверный ответ.", "When what is written can be read in more than one way (an exponent or just a digit, an index or not) and the answers differ, the answer is shown grey with a “?”. Tap it to see the other possible answers. Before, such places could get a confident wrong answer."),
            tr("Десятичная точка", "Decimal point") to tr("Если язык рукописи английский (настройки), точка внизу между цифрами — десятичная: 8.5 + 1 = 9.5. В русской рукописи точка — умножение, а десятичные пишутся через запятую: 2,5.", "With English handwriting (settings), a dot low between digits is a decimal point: 8.5 + 1 = 9.5. In Russian handwriting a dot is multiplication, and decimals take a comma: 2,5."),
            tr("Корни любой степени", "Roots of any degree") to tr("Маленькая цифра в изгибе знака корня — его степень: ∛8 = 2, ∜16 = 2. Кубический корень из отрицательного числа тоже считается: ∛−8 = −2.", "A small digit in the crook of the root sign is its degree: ∛8 = 2, ∜16 = 2. The cube root of a negative number works too: ∛−8 = −2."),
            tr("Показатели и индексы", "Exponents and indices") to tr("Лучше читаются индексы, написанные рядом с буквой ниже её основания (T₈₅₀, x₁), и показатели вроде 2¹⁰ и 10¹²: единица в них больше не принимается за штрих производной, а ноль — за знак градуса.", "Indices written beside a letter below its foot (T₈₅₀, x₁) read better, and so do exponents like 2¹⁰ and 10¹²: the 1 in them is no longer taken for a prime, nor the 0 for a degree sign."),
        ),
    ),
    Topic(
        tr("Новое в 0.40", "What's new in 0.40"),
        listOf(
            tr("Язык интерфейса", "Interface language") to tr("В настройках (шестерёнка) — «Язык · Language»: как в системе, русский или английский. После выбора приложение перезапускается. «Как в системе» включает русский, если система на русском, и английский — для любого другого языка. Ниже — «Язык рукописи для поиска»: на каком языке вы пишете от руки (по умолчанию как интерфейс). Его можно выбрать отдельно, например английский интерфейс и русские конспекты; после смены страницы перечитываются.", "In the settings (the gear) — “Язык · Language”: system, Russian or English. The app restarts after you choose. “System” gives Russian when the system is in Russian and English for any other language. Below it, “Handwriting language for search”: the language you write by hand (by default the interface’s). It can be set apart, say an English interface with Russian notes; after a change the pages are read again."),
        ),
    ),
    Topic(
        tr("Новое в 0.39", "What's new in 0.39"),
        listOf(
            tr("Две тетради рядом — больше места", "Two notebooks side by side — more room") to tr("Когда тетради открыты рядом, инструменты и их настройки помещаются в одну строку: она листается пальцем вбок или стрелками ‹ › по её краям. Кнопка со стрелкой вверх справа сверху прячет инструменты совсем: панель сворачивается в цветную кнопку со значком инструмента в руке и стрелкой вниз — касание по ней возвращает панель. Слой для нового штриха берётся из той тетради, в которой пишете.", "With notebooks side by side, the tools and their settings fit in one line: swipe it sideways or use the ‹ › arrows at its ends. The up-arrow button at the top right hides the tools altogether: the bar folds into a coloured button with the tool in hand and a down arrow — tap it to bring the bar back. A new stroke goes onto the layer of the notebook you are writing in."),
            tr("Вкладки", "Tabs") to tr("Вкладок может быть до 20 в каждой половине: вкладка в фоне держит в памяти только страницу, на которой вы остановились, остальное подгружается при возврате. Вкладки стали тоньше, а у правой половины теперь свои вкладки (кнопка «+» добавляет туда тетрадь). Удерживайте вкладку и тащите: по полосе вкладок — поменять порядок; к правому краю экрана — тетрадь откроется рядом; на другую половину или в её полосу вкладок — вкладка переедет туда. Пока тащите, в полосе раскрывается место, куда она встанет. «Закрыть все» в конце полосы закрывает вкладки этой половины: первое касание спрашивает «Закрыть N вкладок?», второе в течение трёх секунд закрывает. Последняя вкладка, унесённая из левой половины, оставляет одну половину на весь экран.", "Each half can have up to 20 tabs: a tab in the background keeps only the page you left it on in memory, the rest loads when you return. Tabs are thinner, and the right half now has its own tabs (the “+” button adds a notebook there). Hold a tab and drag it: along the tab strip to change the order; to the right edge of the screen to open the notebook side by side; onto the other half or its tab strip to move the tab there. While you drag, a gap opens in the strip where it will land. “Close all” at the end of the strip closes the tabs of that half: the first tap asks “Close N tabs?”, a second one within three seconds closes them. Carrying the last tab out of the left half leaves one half on the whole screen."),
            tr("Запись лекции в фоне", "Recording lectures in the background") to tr("Запись звука продолжается при выключенном экране и в другом приложении: в шторке висит уведомление «Идёт запись звука» с кнопкой «Остановить». Если приложение всё же закрылось посреди записи, при следующем запуске она вернётся в тетрадь вместе с подчёркнутым написанным.", "Sound recording goes on with the screen off and in another app: the notification shade shows “Recording sound” with a “Stop” button. If the app still closes in the middle of a recording, it comes back into the notebook at the next start, together with the underlined writing."),
            tr("Быстрая заметка на заблокированном экране", "Quick note on the lock screen") to tr("Поверх экрана блокировки открывается только новая чистая страница — прежние заметки не листаются. Написанное само допишется в конец тетради «Быстрые заметки».", "Over the lock screen only a new blank page opens — earlier notes can't be scrolled to. What you write is added to the end of the “Quick notes” notebook by itself."),
            tr("Синхронизация бережнее", "Gentler syncing") to tr("Если на Диске пропала папка InkNotes, тетради здесь не удаляются, а отправляются в новую папку. Если на Диске пропало сразу много тетрадей, приложение спросит, удалить ли их и здесь. Выход из аккаунта и повторный вход больше не создают копии тетрадей. Тетрадь, открытая во время синхронизации, не заменяется под рукой.", "If the InkNotes folder disappears from the Drive, notebooks here are not deleted but sent to a new folder. If many notebooks vanish from the Drive at once, the app asks whether to delete them here too. Signing out and back in no longer makes copies of notebooks. A notebook open during a sync is not replaced under your hand."),
            tr("Повреждённые файлы", "Damaged files") to tr("Тетрадь с испорченным описанием появляется в библиотеке как «Восстановленная тетрадь» со всеми страницами. Слишком сложная страница не сохраняется поверх прежней — приложение скажет, что перенести на другую страницу. Экспорт PDF сообщает о страницах, которые не удалось прочитать.", "A notebook with a damaged description appears in the library as “Recovered notebook” with all its pages. A page that is too complex does not overwrite the previous one — the app tells you what to move to another page. PDF export reports pages that could not be read."),
            tr("Файлы из других приложений", "Files from other apps") to tr("Тетрадь, открытая из мессенджера или файлового менеджера, добавляется только после вопроса «Добавить?», открытые вкладки при этом не закрываются.", "A notebook opened from a messenger or a file manager is added only after the question “Add?”, and open tabs are not closed."),
        ),
    ),
    Topic(
        tr("Новое в 0.38", "What's new in 0.38"),
        listOf(
            tr("Холст", "Canvas") to tr("Страница без формата: при создании тетради «Дополнительные настройки → Холст ∞» или для одной страницы «Размер страницы → Холст ∞». Начинается с листа A3, а когда пишете у правого или нижнего края, сама становится больше (до двух метров по каждой стороне) — масштаб при этом не меняется. Пальцами можно отдалить, чтобы увидеть всё сразу.", "A page without a format: when creating a notebook, “More settings → Canvas ∞”, or for one page “Page size → Canvas ∞”. It starts as an A3 sheet, and when you write near the right or bottom edge it grows by itself (up to two metres each way) — the scale stays the same. Pinch out to see everything at once."),
            tr("Обрезать по написанному", "Crop to the writing") to tr("«Размер страницы» у холста: кнопка «Обрезать по написанному» убирает пустое место справа и снизу (не меньше начального листа).", "“Page size” of a canvas: the “Crop to the writing” button removes empty space on the right and at the bottom (not smaller than the starting sheet)."),
            tr("Холст и другие версии", "Canvas and other versions") to tr("Версии до 0.38 откроют холст как лист A4: написанное за его краем не пропадёт и вернётся в новой версии.", "Versions before 0.38 open a canvas as an A4 sheet: writing beyond its edge is not lost and comes back in the new version."),
        ),
    ),
    Topic(
        tr("Новое в 0.37", "What's new in 0.37"),
        listOf(
            tr("Google Диск", "Google Drive") to tr("«Ещё → Google Диск…» в библиотеке: войдите в аккаунт Google (вход откроется в браузере, сервисы Google на планшете не нужны) — каждая тетрадь ляжет на Диск файлом .inknote в папку InkNotes. На другом планшете или телефоне с тем же аккаунтом появятся те же тетради, изменения идут в обе стороны.", "“More → Google Drive…” in the library: sign in to your Google account (sign-in opens in the browser; Google services are not needed on the tablet) — each notebook goes to the Drive as an .inknote file in the InkNotes folder. Another tablet or phone with the same account gets the same notebooks; changes go both ways."),
            tr("Когда", "When") to tr("Сама — при открытии и сворачивании приложения, не чаще раза в пару минут и по умолчанию только по Wi-Fi; «Синхронизировать» — сразу. Открытые сейчас тетради не заменяются под рукой: их новая версия придёт, когда тетрадь будет закрыта.", "Automatic — when the app is opened and put away, at most every couple of minutes and by default over Wi-Fi only; “Sync now” — at once. Notebooks open right now are not replaced under your hand: their new version arrives when the notebook is closed."),
            tr("Ничего не теряется", "Nothing is lost") to tr("Тетрадь, изменённая в двух местах между синхронизациями, остаётся в обеих версиях (вторая — с пометкой «копия»). Удалённая на одном устройстве уходит в корзину на другом (и в корзину Диска), её можно вернуть. Приложение видит на Диске только свои файлы. Папки библиотеки не синхронизируются.", "A notebook changed in two places between syncs stays in both versions (the second marked “copy”). One deleted on one device goes to the trash on the other (and to the Drive's trash), and can be brought back. The app sees only its own files on the Drive. Library folders are not synced."),
        ),
    ),
    Topic(
        tr("Новое в 0.36", "What's new in 0.36"),
        listOf(
            tr("Рядом", "Side by side") to tr("«⋮ → Открыть рядом…»: вторая тетрадь встаёт справа — например, PDF учебника и конспект. Линию между ними можно двигать пальцем. В каждой половине свои инструменты; клавиатура и кнопка пера действуют там, где было последнее касание. «Поменять местами» — в меню правой половины, «Закрыть рядом» — в меню любой. Открытая рядом тетрадь возвращается после перезапуска вместе с вкладками.", "“⋮ → Open side by side…”: a second notebook goes on the right — a textbook PDF and your notes, for example. The line between them can be moved with a finger. Each half has its own tools; the keyboard and the pen button act where you last touched. “Swap” is in the menu of the right half, “Close side by side” in the menu of either. The notebook opened beside comes back after a restart, together with the tabs."),
            tr("Быстрая заметка", "Quick note") to tr("Плитка «Заметка» в шторке (добавьте её через карандаш в быстрых настройках) и виджет на главный экран открывают тетрадь «Быстрые заметки» на чистой странице — даже поверх экрана блокировки. С экрана блокировки видна только новая страница (с 0.39): остальное откроется после разблокировки.", "The “Note” tile in the notification shade (add it with the pencil in quick settings) and the home-screen widget open the “Quick notes” notebook on a blank page — even over the lock screen. From the lock screen only the new page is visible (since 0.39): everything else opens after unlocking."),
            tr("Виджет", "Widget") to tr("Виджет InkNotes: кнопка быстрой заметки, кнопка приложения и три последние изменённые тетради — касание открывает тетрадь.", "The InkNotes widget: a quick-note button, an app button and the three most recently changed notebooks — a tap opens the notebook."),
        ),
    ),
    Topic(
        tr("Новое в 0.35", "What's new in 0.35"),
        listOf(
            tr("Надёжнее", "More reliable") to tr("Автокопия сначала пишется во временный файл и проверяется; оборванная копия больше не вытесняет хорошие. Замена тетради при импорте не удаляет старую, пока новая не встала на место. Повреждённый список папок откладывается в сторону, а не стирается. Страница, которую не удалось прочитать из-за сбоя памяти или хранилища, открывается только для просмотра, и её файл не перезаписывается.", "Auto backup is first written to a temporary file and checked; a broken copy no longer pushes out good ones. Replacing a notebook on import does not delete the old one until the new one is in place. A damaged folder list is set aside, not erased. A page that could not be read because of a memory or storage fault opens read-only, and its file is not overwritten."),
            tr("Быстрее", "Faster") to tr("Библиотека, корзина и вкладки читаются с диска в фоне, без подвисаний. При письме не переписывается весь notebook.json, а поиск по почерку не открывает заново неизменённые страницы.", "The library, the trash and tabs are read from disk in the background, without freezes. Writing no longer rewrites the whole notebook.json, and handwriting search does not reopen unchanged pages."),
            tr("Вкладки", "Tabs") to tr("Открытые тетради и текущая вкладка возвращаются после перезапуска приложения.", "Open notebooks and the current tab come back after the app restarts."),
            tr("Звук", "Sound") to tr("После записи «слушать касанием» включается само: написанное во время записи подчёркнуто оранжевым, касание пальцем включает звук. Раньше для этого нужно было найти переключатель в «Записях звука».", "After recording, “listen by touch” turns on by itself: writing made during the recording is underlined in orange, and a finger touch plays the sound. Before, you had to find the switch in “Sound recordings”."),
            tr("Мелочи", "Small things") to tr("Экспорт поверх существующего файла не оставляет в конце хвост старого. Картинки удалённых страниц не попадают в экспорт и копии. Кнопке пера нельзя назначить клавишу для набора текста. Даты в формате языка устройства. Приложение меньше: в релизе работает R8.", "Exporting over an existing file leaves no tail of the old one at the end. Pictures of deleted pages don't get into exports and copies. A typing key can't be assigned to the pen button. Dates follow the device's language. The app is smaller: R8 works in the release build."),
        ),
    ),
    Topic(
        tr("Новое в 0.34", "What's new in 0.34"),
        listOf(
            tr("Текст PDF", "PDF text") to tr("«⋮ → Текст PDF»: проведите пером по словам PDF — они выделятся синим. Сверху появится полоса с выделенным текстом: «Копировать» (в буфер, вставить можно куда угодно), «Маркером» (каждая строка выделится ровной полосой текущего цвета маркера) или ✕. Пока кнопка включена, перо выделяет текст, а не пишет; на страницах без PDF и в сканах без текстового слоя перо пишет как обычно.", "“⋮ → PDF text”: run the pen over the words of a PDF — they are selected in blue. A strip with the selected text appears at the top: “Copy” (to the clipboard, paste it anywhere), “Highlight” (each line gets an even band in the current highlighter colour) or ✕. While the button is on, the pen selects text instead of writing; on pages without a PDF and in scans without a text layer the pen writes as usual."),
            tr("Маркер по строкам PDF", "Highlighter along PDF lines") to tr("Если у маркера включено «Ровно по тексту» (в «Маркер ▾»), проход маркером по тексту PDF ложится точно на строку: от первого задетого слова до последнего, по высоте букв.", "If the highlighter has “Along the text” on (in “Highlighter ▾”), a highlighter pass over PDF text lands exactly on the line: from the first word touched to the last, at the height of the letters."),
            tr("Ссылки и оглавление PDF", "PDF links and contents") to tr("Ссылки внутри PDF работают: коснитесь ссылки пальцем — откроется нужная страница, ссылка на сайт откроется в браузере. Оглавление PDF при импорте попадает в оглавление тетради; для тетрадей, импортированных раньше, — «Страница PDF… → Оглавление из PDF».", "Links inside a PDF work: touch a link with a finger — the right page opens, and a web link opens in the browser. The PDF's contents go into the notebook's contents on import; for notebooks imported earlier — “PDF page… → Contents from the PDF”."),
            tr("Страница PDF", "PDF page") to tr("«⋮ → Страница PDF…»: повернуть страницу на 90° или 180°, добавить поля для заметок (справа, снизу, вокруг), этой странице или всем страницам PDF сразу. Написанное поворачивается и сдвигается вместе с PDF. Там же — «Вставить страницы из PDF…»: страницы другого PDF встанут после текущей, их оглавление добавится к оглавлению тетради.", "“⋮ → PDF page…”: rotate a page by 90° or 180°, add margins for notes (right, bottom, all around), for this page or all PDF pages at once. Writing turns and moves with the PDF. Also there — “Insert pages from a PDF…”: the pages of another PDF go after the current one, and its contents are added to the notebook's contents."),
            tr("Тёмный PDF", "Dark PDF") to tr("«⋮ → Тёмный PDF» (или переключатель в «Странице PDF…»): страницы PDF становятся тёмными со светлым текстом, цвета картинок сохраняют оттенок. Удобно ночью. В экспорт и печать PDF идёт как есть, светлым.", "“⋮ → Dark PDF” (or the switch in “PDF page…”): PDF pages turn dark with light text, pictures keep their hues. Handy at night. Export and printing use the PDF as it is, light."),
        ),
    ),
    Topic(
        tr("Новое в 0.33", "What's new in 0.33"),
        listOf(
            tr("Формула печатной", "Typeset formula") to tr("Выделите рукописную формулу лассо → «Формула» (на панели выделения или «⋮ → Формула печатной»). Формула читается и показывается набранной, как в учебнике: дроби, степени, индексы, корни, матрицы, интегралы. Под картинкой — её LaTeX: если буква прочиталась не так, исправьте её там, картинка меняется сразу. «Копировать LaTeX» — для Word, Overleaf, Telegram-ботов; «Копировать картинкой» — вставить в мессенджер; «Заменить почерк» — набранная формула встанет на место рукописной (отмена вернёт почерк); «Вставить под ней». Нужно распознавание формул (то же, что для ответов после «=»), при первом разе оно скачивается.", "Select a handwritten formula with the lasso → “Formula” (on the selection bar or “⋮ → Typeset formula”). The formula is read and shown typeset, as in a textbook: fractions, powers, indices, roots, matrices, integrals. Below the picture is its LaTeX: if a letter was read wrong, fix it there and the picture changes at once. “Copy LaTeX” — for Word, Overleaf, Telegram bots; “Copy as picture” — paste into a messenger; “Replace handwriting” — the typeset formula takes the place of the handwritten one (undo brings the handwriting back); “Insert below it”. Formula recognition is needed (the same as for answers after “=”); the first time it is downloaded."),
            tr("Транспортир", "Protractor") to tr("«⋮ → Транспортир» кладёт на лист полукруг с градусами (снаружи — от 0 справа, внутри — от 0 слева). Пальцем двигайте, двумя пальцами поворачивайте. Перо вдоль нижнего края рисует прямую, вдоль круглого — дугу. Наведите перо над транспортиром — синий луч из центра и угол в градусах. Линейку и транспортир можно положить вместе: пальцы двигают тот, которого коснулись.", "“⋮ → Protractor” lays a half circle with degrees on the page (outside — from 0 on the right, inside — from 0 on the left). Move it with a finger, turn it with two. The pen along the bottom edge draws a straight line, along the round one an arc. Hover the pen over the protractor — a blue ray from the centre and the angle in degrees. The ruler and the protractor can lie on the page together: fingers move the one they touch."),
            tr("Циркуль", "Compass") to tr("«⋮ → Циркуль»: поставьте перо в центр, тяните до нужного радиуса (он показан в миллиметрах) и отпустите — окружность. Если, дотянувшись до радиуса, провести перо по кругу, получится только эта дуга. Линия — текущей ручкой, цветом и толщиной. Выключается той же кнопкой.", "“⋮ → Compass”: put the pen at the centre, drag out to the radius you need (it is shown in millimetres) and let go — a circle. If after reaching the radius you move the pen around, you get only that arc. The line uses the current pen, colour and width. Turn it off with the same button."),
            tr("Таймер учёбы", "Study timer") to tr("«⋮ → Таймер учёбы»: учёба и перерывы по кругу (25/5, 50/10, 90/15 минут или свои), каждый четвёртый перерыв втрое длиннее. В конце части — сигнал и вибрация. Время видно рядом с названием тетради; касание — пауза, пропуск, остановка. Таймер один на все тетради.", "“⋮ → Study timer”: study and breaks in rounds (25/5, 50/10, 90/15 minutes or your own), every fourth break three times as long. Each part ends with a sound and vibration. The time is shown next to the notebook title; tap it to pause, skip or stop. One timer for all notebooks."),
            tr("Клавиатура", "Keyboard") to tr("С клавиатурой: Ctrl+Z — отменить, Ctrl+Shift+Z или Ctrl+Y — повторить, Ctrl+C / Ctrl+X / Ctrl+V — копировать, вырезать, вставить выделенное, Ctrl+D — дублировать, Delete — удалить выделенное, Ctrl+F — поиск, Ctrl+E — экспорт, Ctrl+P — печать, Ctrl+T — таймер, PageUp/PageDown — страницы. Инструменты: P — ручка, H — маркер, E — ластик, L — лассо, N — неон; если клавишу держать, инструмент только пока держите (держите E — стираете, отпустили — снова ручка).", "With a keyboard: Ctrl+Z — undo, Ctrl+Shift+Z or Ctrl+Y — redo, Ctrl+C / Ctrl+X / Ctrl+V — copy, cut, paste the selection, Ctrl+D — duplicate, Delete — delete the selection, Ctrl+F — search, Ctrl+E — export, Ctrl+P — print, Ctrl+T — timer, PageUp/PageDown — pages. Tools: P — pen, H — highlighter, E — eraser, L — lasso, N — neon; if you hold the key, the tool lasts only while you hold it (hold E to erase, let go — back to the pen)."),
        ),
    ),
    Topic(
        tr("Новое в 0.32", "What's new in 0.32"),
        listOf(
            tr("Окно увеличения", "Zoom window") to tr("Кнопка «Окно увеличения» (на верхней панели или в «⋮»). Внизу открывается полоса: пишите в ней крупно — на странице строка ляжет мелко, в синей рамке. Когда письмо доходит до пунктирной черты, окно само сдвигается вправо. Кнопки окна: ◀ ▶ ▲ ▼ — сдвинуть, ↵ — новая строка (к левому краю и ниже, после последней строки — на следующую страницу), − и + — меньше или больше увеличение, ✕ — закрыть. Пальцем окно можно тянуть. В окне пишут ручка, перо, маркер, неон и маркер подсказок; стирайте зачёркиванием или на самой странице.", "The “Zoom window” button (on the top bar or in “⋮”). A strip opens at the bottom: write large in it — the line lands small on the page, in a blue frame. When your writing reaches the dashed line, the window moves right by itself. Window buttons: ◀ ▶ ▲ ▼ — move, ↵ — new line (to the left edge and lower; after the last line — to the next page), − and + — less or more zoom, ✕ — close. The window can be dragged with a finger. The pen, nib, highlighter, neon and hint highlighter write in the window; erase by scribbling or on the page itself."),
            tr("Изменить картинку", "Edit picture") to tr("Выделите картинку лассо → значок «Изменить картинку». Обрезать: рамка сначала стоит по краям картинки — тяните её углы или стороны внутрь. Выпрямить лист: поставьте четыре кружка на углы листа, сфотографированного под углом, — он станет ровным прямоугольником. Перспектива: поверните картинку вокруг горизонтальной и вертикальной осей экрана, как будто она уходит вглубь. Убрать фон: всё, что касается края и похоже по цвету, станет прозрачным (ползунок — насколько похоже). Документ: бумага белая, текст чёткий, в цвете или чёрно-белый. Повернуть на 90°. «↶ Шаг назад» отменяет последний шаг, «Готово» ставит картинку на место старой.", "Select a picture with the lasso → the “Edit picture” icon. Crop: the frame starts on the picture’s edges — drag its corners or sides in. Straighten sheet: put four circles on the corners of a sheet photographed at an angle — it becomes a straight rectangle. Perspective: turn the picture around the horizontal and vertical axes of the screen, as if it goes into depth. Remove background: everything that touches the edge and is similar in colour turns transparent (the slider says how similar). Document: white paper, sharp text, in colour or black and white. Rotate by 90°. “↶ Step back” undoes the last step, “Done” puts the picture in place of the old one."),
            tr("Сканер документов", "Document scanner") to tr("«⋮ → Сканировать документ»: снимите лист камерой, отметьте его углы — лист выпрямится; при желании сделайте «Документ» (белая бумага) и нажмите «Вставить». Работает и без сервисов Google.", "“⋮ → Scan document”: take a photo of a sheet, mark its corners — the sheet is straightened; if you like, make it a “Document” (white paper) and press “Insert”. Works without Google services too."),
            tr("Экспорт: PDF, PNG, печать", "Export: PDF, PNG, print") to tr("«⋮ → Экспорт: PDF, PNG…»: формат (PDF или картинки PNG), страницы (все, эта или диапазон «с … по …») и что сделать: «Отправить» (сразу в мессенджер или почту), «Сохранить…» (PDF — в файл, PNG — одна картинка в файл, несколько — в выбранную папку) или «Печать». Выбор запоминается. «Отправить как PDF» — вся тетрадь в PDF одним нажатием, «Печать…» — сразу диалог печати.", "“⋮ → Export: PDF, PNG…”: the format (PDF or PNG pictures), the pages (all, this one or a range “from … to …”) and what to do: “Share” (straight to a messenger or email), “Save…” (PDF — to a file, PNG — one picture to a file, several to the chosen folder) or “Print”. The choice is remembered. “Share as PDF” — the whole notebook as a PDF in one tap, “Print…” — the print dialog at once."),
            tr("Нажим ручки", "Pen pressure") to tr("«⋮ → Нажим ручки»: выключите, и линия ручки будет одной толщины, как при среднем нажиме, сколько ни дави. Включите снова — толщина опять следует нажиму. Уже написанное не меняется.", "“⋮ → Pen pressure”: turn it off and the pen draws lines of one width, as at medium pressure, however hard you press. Turn it on again — the width follows pressure once more. Existing writing does not change."),
        ),
    ),
    Topic(
        tr("Новое в 0.30", "What's new in 0.30"),
        listOf(
            tr("Свои панели", "Your own bars") to tr("Любую кнопку можно поставить на панель инструментов, на верхнюю панель, убрать в меню «⋮» или скрыть. Быстро: долгое нажатие на кнопку или строку меню → куда её перенести. Целиком: «⋮ → Настроить панели…» — превью обеих панелей, перетаскивание кнопок (удерживайте и тяните) между панелями, меню и «Скрыто», порядок так же. Готовые наборы: «Минимум», «Конспекты», «Математика и физика», «Всё». «Отменить изменения» возвращает, как было при открытии экрана. Раскладка общая для всех тетрадей на этом устройстве.", "Any button can be put on the tool bar, on the top bar, moved to the “⋮” menu or hidden. Quickly: long press a button or a menu line → where to move it. All at once: “⋮ → Customise bars…” — a preview of both bars, drag buttons (hold and pull) between the bars, the menu and “Hidden”; the order works the same way. Ready-made sets: “Minimal”, “Lecture notes”, “Maths and physics”, “Everything”. “Undo changes” brings back what was there when the screen opened. The layout is shared by all notebooks on this device."),
            tr("Где кнопка?", "Where is the button?") to tr("Если функции не видно на панелях — она в меню «⋮», а скрытые — в «⋮ → Все функции…». В справке пути вида «⋮ → …» — для меню по умолчанию; если вы переставили кнопку, ищите её на своей панели. Что не помещается на верхней панели по ширине, само уходит в начало меню. «Отменить» всегда остаётся на панели, «Справка» — хотя бы в меню.", "If a function is not on the bars, it is in the “⋮” menu, and hidden ones are in “⋮ → All functions…”. Paths like “⋮ → …” in this help are for the default menu; if you moved a button, look for it on your bar. Whatever does not fit the width of the top bar moves to the top of the menu by itself. “Undo” always stays on a bar, “Help” at least in the menu."),
            tr("Карточки для повторения", "Review cards") to tr("«⋮ → Повторение: карточки из маркера подсказок». Каждая полоса маркера подсказок становится карточкой: вопрос — строка вокруг неё с закрытой полосой, «Показать» открывает ответ. Оцените: «Не помню» (карточка вернётся в этом же повторении), «Трудно», «Помню», «Легко» — под кнопкой видно, когда она вернётся. Сроки считает FSRS — тот же алгоритм, что в Anki: он помнит, насколько карточка трудная и как давно вы её видели, и возвращает её, когда вы вспомните её с вероятностью около 90 %. Состояние хранится на этом устройстве.", "“⋮ → Review: cards from the hint highlighter”. Each band of the hint highlighter becomes a card: the question is the line around it with the band covered, “Show” reveals the answer. Rate it: “Forgot” (the card comes back in this same review), “Hard”, “Good”, “Easy” — under the button you see when it returns. The dates come from FSRS, the algorithm Anki uses: it keeps how hard the card is and how long ago you saw it, and brings it back when you would recall it about nine times in ten. The state is kept on this device."),
            tr("Оглавление", "Contents") to tr("«⋮ → Оглавление…»: список разделов тетради с номерами страниц, касание — переход. Добавить: выделите заголовок лассо → «Ещё ▾ → В оглавление…» (название подставится из распознанного почерка) или «Добавить эту страницу» в окне оглавления.", "“⋮ → Contents…”: a list of the notebook's sections with page numbers; tap to go there. To add: select a heading with the lasso → “More ▾ → To contents…” (the title is filled in from the recognised handwriting) or “Add this page” in the contents window."),
            tr("Ссылки", "Links") to tr("Выделите слово, формулу или рисунок → «Ещё ▾ → Ссылка на страницу…» и выберите номер страницы или раздел оглавления. Ссылки обведены синим пунктиром; касание пальцем переходит. Там же «Убрать ссылку отсюда».", "Select a word, a formula or a drawing → “More ▾ → Link to a page…” and pick a page number or a contents entry. Links are outlined with a blue dashed line; a finger touch follows them. Also there: “Remove the link from here”."),
            tr("Вставить место", "Insert space") to tr("«⋮ → Вставить место»: проведите пером или пальцем вниз от места, где нужна строка, — всё, что ниже, сдвинется. Проведите вверх — пустое место закроется. Что не поместилось на странице, переходит на новую страницу сразу после неё.", "“⋮ → Insert space”: swipe the pen or a finger down from where you need a line — everything below moves down. Swipe up — the empty space closes. What does not fit on the page goes to a new page right after it."),
            tr("Направляющие", "Guides") to tr("При перетаскивании выделения его края и середина притягиваются к краям и серединам картинок, фигур, штриховок и самой страницы; совпадение показывает розовая пунктирная линия.", "When you drag a selection, its edges and middle snap to the edges and middles of pictures, shapes, hatchings and the page itself; a pink dashed line shows the match."),
            tr("Схемы", "Diagrams") to tr("Нарисуйте фигуры и соедините их стрелками (задержите перо, чтобы стрелка выпрямилась). Выделите стрелки лассо и нажмите «Привязать»: теперь их концы, касающиеся фигур, тянутся за фигурой при перемещении, наконечник поворачивается вслед. Привязанные линии в выделении отмечены кружками на концах. По умолчанию линии не привязаны — чертёж, дублированный или сдвинутый, их не тащит. «Отвязать» снимает привязку.", "Draw shapes and connect them with arrows (hold the pen still so the arrow straightens). Select the arrows with the lasso and tap “Bind”: now their ends that touch shapes follow a moved shape, the arrowhead turning along. Bound lines show small rings on their ends when selected. Lines are not bound unless you bind them — a drawing duplicated or moved does not drag them. “Unbind” sets them free."),
            tr("Печатный текст", "Typed text") to tr("«⋮ → Вставить печатный текст…» — текстовый блок в цвете ручки. Он двигается, растягивается (буквы растут вместе с рамкой) и поворачивается как картинка; «Изменить текст», «А−», «А+» — на панели выделения. Почерк в текст: выделите → «Текст» → «Заменить почерк текстом».", "“⋮ → Insert typed text…” — a text box in the pen colour. It moves, stretches (the letters grow with the frame) and turns like a picture; “Edit text”, “A−”, “A+” are on the selection bar. Handwriting to text: select → “Text” → “Replace handwriting with text”."),
            tr("Слои", "Layers") to tr("«⋮ → Слои…»: новое пишется на отмеченный слой. Слой можно скрыть (его нет на экране, в миниатюрах и в PDF) или закрепить — тогда его не сотрёт ластик и не выделит лассо: удобно размечать поверх чертежа. «Ещё ▾ → На слой…» переносит выделенное. Удалённый слой не стирает записи: они переходят на основной.", "“⋮ → Layers…”: new writing goes onto the marked layer. A layer can be hidden (it is not on the screen, in thumbnails or in a PDF) or locked — then the eraser won't erase it and the lasso won't select it: handy for marking up over a drawing. “More ▾ → To a layer…” moves the selection. Deleting a layer does not erase its writing: it moves to the main layer."),
            tr("Вкладки", "Tabs") to tr("Открытые тетради остаются вкладками над редактором (до пяти): касание — переключение, ✕ — закрыть, «+ Тетрадь» — в библиотеку. Каждая вкладка помнит, где вы были.", "Open notebooks stay as tabs above the editor: tap to switch, ✕ to close, “+ Notebook” — to the library. Each tab remembers where you were."),
            tr("Запись звука", "Sound recording") to tr("«⋮ → Записать звук» (первый раз попросит доступ к микрофону). Пока идёт запись, всё написанное запоминает момент. После остановки записи написанное во время неё подчёркнуто оранжевым: касание пальцем включает звук за две секунды до того, как это писалось. «⋮ → Записи звука…» — список записей и переключатель «Слушать касанием написанного» (в тетради с записями он включён сам). Записи входят в файл тетради.", "“⋮ → Record sound” (the first time it asks for microphone access). While recording, everything you write remembers the moment. After the recording stops, writing made during it is underlined in orange: a finger touch plays the sound from two seconds before it was written. “⋮ → Sound recordings…” — a list of recordings and the “Listen by touching your writing” switch (in a notebook with recordings it is on by itself). Recordings are part of the notebook file."),
            tr("Текст записи", "Recording text") to tr("«Записи звука… → Расшифровать»: запись превращается в текст на самом устройстве. В первый раз скачивается модель речи (русская 45 МБ или английская 40 МБ) — только если вы это выбрали; её можно удалить там же. «Текст» — фразы с временем: касание фразы включает звук с неё. Касание написанного во время записи показывает, что говорилось в тот момент. Поиск в библиотеке и в тетради находит и сказанное: результат «🔊» открывает страницу, которую писали тогда, и включает звук с этой фразы. Текст хранится только на этом устройстве (в файл тетради не входит) и ошибается в терминах и формулах.", "“Sound recordings… → Transcribe”: the recording becomes text on the device itself. The first time, a speech model is downloaded (Russian 45 MB or English 40 MB), only if you choose to; it can be deleted there too. “Text”: phrases with their time; touching a phrase plays the sound from it. Touching writing made during the recording shows what was being said then. Search in the library and in the notebook finds what was said too: a “🔊” result opens the page written then and plays the sound from that phrase. The text is kept on this device only (not in the notebook file) and makes mistakes in terms and formulas."),
            tr("Единицы и константы", "Units and constants") to tr("«⋮ → Единицы и константы в формулах». Единицы пишутся сразу после числа: 9,8 м/с² · 3 с = 29,4 м/с, 60 км/ч · 2 ч = 120 км, 10 Н · 10 м = 100 Дж. Сложить метры и секунды нельзя — будет ошибка. Константы: g, c, G, R, N_A, k_B (если на странице не заданы такие переменные). 2 м — два метра, а 2·m — дважды m.", "“⋮ → Units and constants in formulas”. Units go right after the number: 9.8 m/s² · 3 s = 29.4 m/s, 60 km/h · 2 h = 120 km, 10 N · 10 m = 100 J. Metres and seconds can't be added — that is an error. Constants: g, c, G, R, N_A, k_B (unless such variables are defined on the page). 2 m is two metres, while 2·m is twice m."),
            tr("3D-графики", "3D graphs") to tr("z = x² + y², z = sin x · cos y — рядом появится поверхность. Касание открывает её крупно: поворачивайте пальцем.", "z = x² + y², z = sin x · cos y — a surface appears next to it. A tap opens it large: turn it with a finger."),
            tr("Неверный ответ", "Wrong answer") to tr("Касание ответа → «Неверно…» → впишите верный ответ → «Сохранить пример». Страница сохранится как пример (штрихи, прочтения и верный ответ) — файл можно отправить разработчику: такие примеры становятся автотестами распознавания.", "Tap the answer → “Wrong…” → enter the right answer → “Save example”. The page is saved as an example (strokes, readings and the right answer) — the file can be sent to the developer: such examples become recognition tests."),
        ),
    ),
    Topic(
        tr("Начало работы", "Getting started"),
        listOf(
            tr("Библиотека", "Library") to tr("Главный экран: тетради и папки карточками. Кнопка «Тетрадь» справа вверху создаёт новую тетрадь — в окне название, цвет тетради и вид обложки. Формат и ориентация страниц, фон страниц (чистая, линейка, клетка, клетка пунктиром, точки… — с превью) и яркость его линий спрятаны за кнопкой «Дополнительные настройки»; пока они скрыты, их кратко описывает строка вроде «A4, книжная · Линейка». Касание карточки открывает тетрадь.", "The main screen: notebooks and folders as cards. The “Notebook” button at the top right creates a new notebook — its window has the title, the notebook colour and the cover look. Page format and orientation, page background (blank, lined, grid, dotted grid, dots… — with previews) and the brightness of its lines are behind the “More settings” button; while hidden, a line like “A4, portrait · Lined” sums them up. Tap a card to open the notebook."),
            tr("Карточка тетради", "Notebook card") to tr("Долгое нажатие на тетрадь — окно «Тетрадь»: переименовать, сменить цвет и вид обложки (14 готовых цветов или любой из спектра), переложить в папку, добавить в избранное, удалить.", "Long press a notebook — the “Notebook” window: rename it, change the colour and cover look (14 ready colours or any from the spectrum), move it to a folder, add it to favourites, delete it."),
            tr("Кнопки вверху", "Buttons at the top") to tr("Тема (системная / светлая / тёмная), шестерёнка — настройки и стиль интерфейса, импорт, новая папка и «Ещё» (выбор нескольких, экспорт, корзина, автокопия, эта справка). Название любой кнопки видно при долгом нажатии или наведении пера.", "Theme (system / light / dark), the gear — settings, interface style and language, import, new folder and “More” (select several, export, trash, auto backup, this help). The name of any button shows on a long press or when the pen hovers over it."),
            tr("Сохранение", "Saving") to tr("Сохранять ничего не нужно: тетрадь записывается сама через секунду после изменения и при сворачивании приложения.", "There is nothing to save: a notebook is written by itself a second after a change and when the app is put away."),
        ),
    ),
    Topic(
        tr("Папки, избранное, сортировка", "Folders, favourites, sorting"),
        listOf(
            tr("Папки", "Folders") to tr("«Новая папка» создаёт папку там, где вы сейчас; вкладывать можно сколько угодно. Путь «Тетради › Учёба › Математика» в заголовке — каждая часть кликабельна, кнопка «Назад» поднимает на уровень выше.", "“New folder” creates a folder where you are now; they can be nested as deep as you like. The path “Notebooks › Study › Maths” in the title — every part can be tapped, and the “Back” button goes up one level."),
            tr("Действия с папкой", "Folder actions") to tr("Долгое нажатие на папку: переименовать, переместить (деревом), экспортировать целиком, удалить — содержимое при этом поднимается на уровень выше, а не пропадает.", "Long press a folder: rename it, move it (in a tree), export it whole, delete it — its contents move up a level instead of disappearing."),
            tr("Несколько сразу", "Several at once") to tr("«Ещё → Выбрать несколько»: отметьте тетради и папки, затем «Переместить…» (можно тут же создать новую папку) или «Экспорт…».", "“More → Select several”: mark notebooks and folders, then “Move…” (you can create a new folder right there) or “Export…”."),
            tr("Избранное", "Favourites") to tr("В окне тетради «☆ В избранное» — такие тетради стоят первыми и помечены ★.", "In the notebook window “☆ Add to favourites” — such notebooks come first and are marked ★."),
            tr("Сортировка", "Sorting") to tr("Над списком: по изменению, по созданию или по названию.", "Above the list: by change, by creation or by title."),
        ),
    ),
    Topic(
        tr("Пишущие инструменты", "Writing tools"),
        listOf(
            tr("Ручка", "Pen") to tr("Чувствует нажим; толщина — ползунком. Кнопка «Ручка ▾» рядом переключает вид: ручка, карандаш (зернистый графит) или пунктир (ровные штрихи для чертежей); там же выбирается перо. У пунктира рядом кнопка «Узор»: штрихи, точки, штрих-точка, штрих и две точки, длинный-короткий, два штриха и точка; длина штриха и промежуток — в миллиметрах.", "Responds to pressure; width with the slider. The “Pen ▾” button next to it switches the kind: pen, pencil (grainy graphite) or dashed (even dashes for drawings); the nib is chosen there too. Dashed has a “Pattern” button next to it: dashes, dots, dash-dot, dash and two dots, long-short, two dashes and a dot; dash length and gap are in millimetres."),
            tr("Перьевая ручка", "Fountain pen") to tr("Выбирается в списке кнопки «Ручка ▾» (рядом — ручка, карандаш, пунктир); кнопка после этого показывает значок пера. Плоское перо под 45°: линия толще или тоньше в зависимости от направления, плюс нажим — красивый каллиграфический почерк.", "Chosen in the list of the “Pen ▾” button (next to pen, pencil, dashed); the button then shows a nib icon. A flat nib at 45°: the line gets thicker or thinner depending on direction, plus pressure — beautiful calligraphic writing."),
            tr("Маркер", "Highlighter") to tr("Ложится под текст, буквы остаются чёткими (и на фото, и в PDF). «Ровно по тексту» — проведённая по строке линия выпрямляется в ровную полосу по центру строки; круги и пометки остаются как нарисованы.", "Goes under the text, letters stay sharp (on photos and PDFs too). “Along the text” — a line drawn along a text line straightens into an even band through its middle; circles and marks stay as drawn."),
            tr("Маркер подсказок", "Hint highlighter") to tr("Кнопка с перечёркнутым глазом — вверху, в начале кнопок над панелью инструментов. Проведите по слову или ответу — он скроется под непрозрачной полосой. Касание полосы пальцем открывает текст, повторное — снова прячет. Удобно для карточек и самопроверки. «Ровно по тексту» выравнивает полосу по строке.", "The button with a crossed-out eye — at the top, at the start of the buttons above the tool bar. Run it over a word or an answer — it hides under an opaque band. A finger touch on the band reveals the text, another hides it again. Handy for cards and self-testing. “Along the text” straightens the band along the line."),
            tr("Неон", "Neon") to tr("Светящаяся трубка с почти белой сердцевиной; ползунок меняет толщину трубки, сердцевина и ореол меняются вместе с ней. Белая сердцевина видна уже во время рисования, свечение появляется, когда перо поднято. Пересекающиеся неоновые линии сливаются: свечение новой не ложится поверх старой. Лучше всего смотрится на тёмной бумаге.", "A glowing tube with an almost white core; the slider changes the tube's width, and the core and halo change with it. The white core shows while you draw, the glow appears when the pen is lifted. Crossing neon lines merge: the glow of a new one does not cover the old one. Looks best on dark paper."),
            tr("Указка", "Pointer") to tr("Кнопка вверху, в начале кнопок над панелью инструментов. За пером тянется красный след и гаснет через секунду. В тетрадь ничего не пишется — удобно показывать на экране.", "A button at the top, at the start of the buttons above the tool bar. A red trail follows the pen and fades after a second. Nothing is written into the notebook — handy for pointing at the screen."),
            tr("Ластик", "Eraser") to tr("Размер — ползунком. «Штрих целиком» стирает линию полностью, «Частично» режет линии и штриховку только там, где коснулись. «Стирает: всё ▾» — можно стирать только ручку, только маркер (и маркер подсказок) или только штриховку: например, убрать выделение маркером, не задев текст.", "Size with the slider. “Whole stroke” erases a line completely, “Partly” cuts lines and hatching only where touched. “Erases: everything ▾” — you can erase only the pen, only the highlighter (and hint highlighter) or only hatching: to remove highlighting without touching the text, for example."),
            tr("Стирание зачёркиванием", "Scribble to erase") to tr("Зачеркайте надпись ручкой зигзагом — она сотрётся вместе с зачёркиванием. Зигзаг на пустом месте остаётся штриховкой. Выключается в «Ещё → Стирание зачёркиванием».", "Scribble over writing with the pen in a zigzag — it is erased along with the scribble. A zigzag over empty space stays as drawn. Turn it off in “More → Scribble to erase”."),
            tr("Толщина", "Width") to tr("Запоминается для каждого инструмента отдельно.", "Remembered for each tool separately."),
        ),
    ),
    Topic(
        tr("Цвета и пипетка", "Colours and eyedropper"),
        listOf(
            tr("Палитра", "Palette") to tr("Кружки рядом с инструментом. Радужный кружок открывает «Спектр» (насыщенность, яркость, оттенок) или «Палитру» (15 оттенков × 5 тонов и серые).", "The circles next to the tool. The rainbow circle opens “Spectrum” (saturation, brightness, hue) or “Palette” (15 hues × 5 shades and greys)."),
            tr("Свои цвета", "Your colours") to tr("Выбранные цвета добавляются в конец палитры (до 40), её можно прокручивать. Долгое нажатие на свой цвет убирает его.", "Chosen colours are added to the end of the palette (up to 40), and it scrolls. Long press your colour to remove it."),
            tr("Пипетка", "Eyedropper") to tr("Нажмите пипетку и коснитесь страницы — цвет под точкой (чернила, бумага, фото, PDF) станет цветом инструмента. Пока ведёте — над точкой видна лупа. Повторное нажатие — отмена.", "Press the eyedropper and touch the page — the colour under the point (ink, paper, photo, PDF) becomes the tool's colour. While you move, a magnifier shows above the point. Press again to cancel."),
            tr("Две палитры", "Two palettes") to tr("У светлой и у тёмной бумаги своя палитра: на светлой — чёрный, синий, красный, зелёный; на тёмной — белый и светлые синий, красный, зелёный. Свои цвета добавляются в палитру той бумаги, на которой вы сейчас. При смене темы ручка берёт цвет с того же места другой палитры. Цвета никогда не подменяются: белым на светлой бумаге можно закрашивать, а чёрное, написанное на светлой, на тёмной бумаге останется чёрным.", "Light and dark paper each have their own palette: black, blue, red, green on light; white and light blue, red, green on dark. Your own colours go into the palette of the paper you are on. When the theme changes, the pen takes the colour at the same place in the other palette. Colours are never swapped: white on light paper can paint over, and black written on light paper stays black on dark paper."),
        ),
    ),
    Topic(
        tr("Жесты и перо", "Gestures and pen"),
        listOf(
            tr("Прокрутка и масштаб", "Scrolling and zoom") to tr("Один палец прокручивает, два — прокрутка и увеличение. Пишет только перо, ладонь на экране игнорируется.", "One finger scrolls, two scroll and zoom. Only the pen writes; a palm on the screen is ignored."),
            tr("Отмена и повтор", "Undo and redo") to tr("Кнопки вверху, а также касание двумя пальцами — отменить, тремя — повторить. Отмена общая для всей тетради.", "Buttons at the top, and also a two-finger tap to undo, a three-finger tap to redo. Undo is shared by the whole notebook."),
            tr("Кнопка пера", "Pen button") to tr("Переключает ручку и ластик. Для Huawei M-Pencil назначена сразу; для другого пера — «Ещё → Кнопка пера», затем нажмите кнопку на пере.", "Switches between pen and eraser. Assigned at once for the Huawei M-Pencil; for another pen — “More → Pen button”, then press the button on the pen."),
            tr("Идеальные фигуры", "Perfect shapes") to tr("Нарисуйте фигуру и задержите перо ~0,5 с, не отрывая, — она выровняется (если до угла, кратного 15°, не больше ~4°, фигура ложится ровно: горизонтально, вертикально или под этим углом): прямая, стрелка, ломаная, круг, эллипс, треугольники (равносторонний, равнобедренный, прямоугольный), прямоугольник, квадрат, ромб, параллелограмм, трапеция, многоугольник, звезда, сердечко, дуга. Линия фигуры точно такой толщины, как выбрана у ручки, как бы сильно вы ни нажимали, одинакова по всей длине, углы острые, у стрелки — залитый наконечник.", "Draw a shape and hold the pen still for ~0.5 s without lifting it — it straightens out (if it is within ~4° of a multiple of 15°, it lies exactly: horizontal, vertical or at that angle): line, arrow, polyline, circle, ellipse, triangles (equilateral, isosceles, right), rectangle, square, rhombus, parallelogram, trapezoid, polygon, star, heart, arc. The shape's line is exactly the width chosen for the pen, however hard you press, even along its whole length, with sharp corners; arrows get a filled head."),
            tr("Связь линий", "Connected lines") to tr("Прямые, ломаные, фигуры, таблицы и штампы «примагничиваются»: конец новой линии, перетаскиваемая вершина или сдвигаемое выделение прилипает к концам и углам соседних линий (точкам связи), а если их рядом нет — к самой линии. Место прилипания отмечается кружком.", "Lines, polylines, shapes, tables and stamps “snap”: the end of a new line, a dragged vertex or a moved selection sticks to the ends and corners of nearby lines (connection points), or, if there are none nearby, to the line itself. A circle marks where it snapped."),
            tr("Линейка", "Ruler") to tr("Кнопка с линейкой вверху (на узком экране — в меню «⋮») кладёт на лист прозрачную линейку с миллиметрами. Один палец двигает её, два — поворачивают (прилипает к 0°, 45°, 90°…, угол виден сверху). Проведите пером вдоль края — получится ровная линия по линейке.", "The ruler button at the top (on a narrow screen — in the “⋮” menu) lays a transparent ruler with millimetres on the page. One finger moves it, two turn it (it snaps to 0°, 45°, 90°…, the angle shows at the top). Run the pen along its edge — you get a straight line along the ruler."),
        ),
    ),
    Topic(
        tr("Лассо и выделение", "Lasso and selection"),
        listOf(
            tr("Выделить", "Select") to tr("Инструмент «Лассо»: обведите пером то, что нужно. Выделенное можно перетащить пером или пальцем (в том числе на другую страницу).", "The “Lasso” tool: circle what you need with the pen. The selection can be dragged with the pen or a finger (to another page too)."),
            tr("Выделить пальцем", "Select with a finger") to tr("В любом инструменте коснитесь пальцем линии, заливки или картинки — выделится весь объект, к которому она относится, — всё, что с ней соединено (таблица, штамп, рисунок); слишком большой «слипшийся» кусок текста не в счёт — тогда выделится только сама линия. Второе касание линии из выделенного выделяет одну эту линию или часть (строку таблицы, стрелку), ещё одно касание по ней — снова весь объект. Касание линии вне выделения выделяет её объект целиком. Касание пустого места снимает выделение. Палец, задержанный на месте на полсекунды, рисует лассо.", "With any tool, touch a line, a fill or a picture with a finger — the whole object it belongs to is selected, everything connected to it (a table, a stamp, a drawing); a too large “stuck together” piece of text does not count — then only the line itself is selected. A second touch on a line of the selection selects just that line or part (a table row, an arrow), one more touch selects the whole object again. Touching a line outside the selection selects its whole object. Touching empty space deselects. A finger held still for half a second draws a lasso."),
            tr("Вершины фигур", "Shape vertices") to tr("У выделенной фигуры из прямых (треугольник, прямоугольник, ломаная, линия) на углах появляются квадратики — потяните любой, и фигура изменится; вершина прилипает к соседним линиям, а сторона при перетаскивании слегка прилипает к углам, кратным 15° (горизонталь, вертикаль, 45°…), относительно соседней вершины. У дуги и плавной кривой ручки только на концах и в каждом изгибе: у дуги — два конца и одна точка изгиба: дуга всегда изгибается именно в ней. Посередине — обычная дуга окружности (полукруг остаётся полукругом), сдвинутая к одному концу — резкий изгиб там и длинный пологий хвост к другому, как у галочки; кривая перерисовывается плавно через свои точки.", "A selected shape made of straight lines (triangle, rectangle, polyline, line) gets little squares at its corners — drag any of them and the shape changes; a vertex sticks to nearby lines, and a side being dragged lightly snaps to angles that are multiples of 15° (horizontal, vertical, 45°…) relative to the neighbouring vertex. Arcs and smooth curves have handles only at the ends and at each bend: an arc has two ends and one bend point, and it always bends exactly there. In the middle — an ordinary circular arc (a semicircle stays a semicircle); moved towards one end — a sharp bend there and a long gentle tail towards the other, like a check mark; the curve is redrawn smoothly through its points."),
            tr("Отразить", "Flip") to tr("Кнопки со стрелками на панели выделения отражают выделенное слева направо или сверху вниз — например, момент в другую сторону.", "The arrow buttons on the selection bar flip the selection left to right or top to bottom — a moment the other way round, for example."),
            tr("Размер и поворот", "Size and rotation") to tr("Уголок рамки справа внизу — изменить размер с сохранением пропорций, серединки правой и нижней сторон растягивают только по ширине или только по высоте. Ровные линии (штампы, таблицы, идеальные фигуры) при любом размере сохраняют толщину пера, а у рукописи толщина масштабируется. Ручка над рамкой — повернуть (прилипает к углам, кратным 15°).", "The frame corner at the bottom right — resize keeping proportions; the middles of the right and bottom sides stretch only the width or only the height. Even lines (stamps, tables, perfect shapes) keep the pen width at any size, while handwriting width scales. The handle above the frame — rotate (snaps to multiples of 15°)."),
            tr("Действия", "Actions") to tr("Перекрасить; кнопка «Тип линии ▾» (у одной линии — её тип, например «Неон ▾») — сделать выделенные линии ручкой, ровной линией, карандашом, пунктиром, пером или неоном: цвет сохраняется, толщина берётся та, что сейчас стоит у выбранного типа, маркеры не меняются; «Толщина ▾» — ползунок толщины выделенных линий; «Пунктир…» — узор выделенных пунктирных линий; дублировать, удалить; «Текст» — распознать выделенный почерк и скопировать как текст; кнопка с ползунками — сменить узор у выделенных штриховок; у таблицы — добавить строку снизу или столбец справа и убрать последние.", "Recolour; the “Line type ▾” button (for one line — its type, e.g. “Neon ▾”) — turn the selected lines into pen, even line, pencil, dashed, nib or neon: the colour stays, the width is the one currently set for the chosen type, highlighters don't change; “Width ▾” — a width slider for the selected lines; “Dashes…” — the pattern of selected dashed lines; duplicate, delete; “Text” — recognise the selected handwriting and copy it as text; the slider button — change the pattern of selected hatchings; for a table — add a row below or a column on the right and remove the last ones."),
            tr("Ещё ▾ на панели выделения", "More ▾ on the selection bar") to tr("«В оглавление…» — выделенный заголовок становится разделом оглавления; «Ссылка на страницу…» — касание выделенного пальцем открывает выбранную страницу; «На слой…» — перенести выделенное на другой слой.", "“To contents…” — the selected heading becomes a contents entry; “Link to a page…” — a finger touch on the selection opens the chosen page; “To a layer…” — move the selection to another layer."),
            tr("Направляющие", "Guides") to tr("При перетаскивании края и середина выделения притягиваются к краям и серединам картинок, фигур, штриховок и страницы (розовая пунктирная линия). Привязанные стрелки и прямые (кнопка «Привязать»), касающиеся перемещаемой фигуры, тянутся за ней.", "When dragging, the edges and middle of the selection snap to the edges and middles of pictures, shapes, hatchings and the page (a pink dashed line). Bound arrows and lines (the “Bind” button) touching a moved shape follow it."),
            tr("Точный размер", "Exact size") to tr("Линейка на панели выделения: размер в мм (или см, дюймах, пунктах). Замок закрыт — пропорции сохраняются; открыт — рисунок удлиняется или укорачивается без искажения: линии меняют длину, а стрелки, кружки и штриховка сохраняют форму.", "The ruler on the selection bar: size in mm (or cm, inches, points). Lock closed — proportions kept; open — the drawing gets longer or shorter without distortion: lines change length, while arrows, circles and hatching keep their shape."),
        ),
    ),
    Topic(
        tr("Вставка и штриховка", "Inserting and hatching"),
        listOf(
            tr("Картинка", "Picture") to tr("Иконка с картинкой вверху (на узком экране — в меню «⋮») — из галереи. Ложится под записи, двигается и масштабируется как выделение.", "The picture icon at the top (on a narrow screen — in the “⋮” menu) — from the gallery. It goes under the writing and moves and scales like a selection."),
            tr("Таблица", "Table") to tr("Задайте строки × столбцы — таблица рисуется линиями текущей ручки. Выделите таблицу (касание пальцем по её линии или лассо) — на панели появятся кнопки: добавить строку снизу, столбец справа, убрать последнюю строку или столбец. Работает и с таблицей, нарисованной от руки; записи в ячейках не мешают.", "Set rows × columns — the table is drawn with lines of the current pen. Select the table (touch one of its lines with a finger, or the lasso) — buttons appear on the bar: add a row below, a column on the right, remove the last row or column. Works with a hand-drawn table too; writing in the cells doesn't get in the way."),
            tr("Штампы", "Stamps") to tr("106 готовых рисунков: механика (опоры, силы, моменты по и против часовой, ферма, блок, пружина…), электрика (резисторы, конденсаторы, источники, лампы, диоды, транзисторы, приборы…), геометрия, графики функций, химия (бензольное кольцо, посуда, стрелки реакций) и разное. Линии ровные, у стрелок — залитые треугольники. Вставленное сразу выделено — перетащите на место: сила остриём, момент точкой приложения прилипают к балке.", "106 ready-made drawings: mechanics (supports, forces, moments clockwise and counterclockwise, truss, pulley, spring…), electricity (resistors, capacitors, sources, lamps, diodes, transistors, meters…), geometry, function graphs, chemistry (benzene ring, glassware, reaction arrows) and miscellaneous. Lines are even, arrows have filled triangles. An inserted stamp is selected at once — drag it into place: a force by its tip and a moment by its point of application snap to a beam."),
            tr("Штриховка области", "Hatching an area") to tr("Инструмент «Область»: коснитесь внутри замкнутой фигуры (пером или пальцем) — она сразу заштрихуется целиком, вместе с узкими углами и проходами (например, между кругом и стенками рамки); внутренние фигуры останутся пустыми. Недотянутая линия (зазор у её конца до ~1,5 мм) контур всё равно закрывает. Или обведите форму вручную → «Заштриховать»: замкнутые фигуры внутри обведённого тоже останутся пустыми. Штриховки с одинаковыми узором, настройками и цветом — одна общая на весь лист: линии продолжаются из одной области в другую и не накладываются там, где области перекрываются. Узоры: сплошная, заливка, линии, сетка, точки, волны, зигзаг, кирпич, шахматы. Квадратик с узором слева на панели — выбор узора и настройки: тип линии, толщина, шаг, угол, масштаб, прозрачность с живым превью.", "The “Area” tool: tap inside a closed shape (with the pen or a finger) — it is hatched whole at once, narrow corners and passages included (between a circle and the walls of a frame, for example); shapes inside stay empty. A line that falls short (a gap of up to ~1.5 mm at its end) still closes the outline. Or circle a shape by hand → “Hatch”: closed shapes inside the circled area also stay empty. Hatchings with the same pattern, settings and colour are one for the whole page: lines continue from one area into another and don't overlap where areas overlap. Patterns: solid, fill, lines, grid, dots, waves, zigzag, brick, checkers. The pattern square on the left of the bar — choose the pattern and adjust it: line type, width, spacing, angle, scale, opacity, with a live preview."),
            tr("Печатный текст", "Typed text") to tr("«⋮ → Вставить печатный текст…». Блок двигается, растягивается и поворачивается как картинка; на панели выделения — «Изменить текст», «А−», «А+». Почерк в текст: выделите → «Текст» → «Заменить почерк текстом».", "“⋮ → Insert typed text…”. The box moves, stretches and turns like a picture; on the selection bar — “Edit text”, “A−”, “A+”. Handwriting to text: select → “Text” → “Replace handwriting with text”."),
        ),
    ),
    Topic(
        tr("Страницы и бумага", "Pages and paper"),
        listOf(
            tr("Лента страниц", "Page strip") to tr("Страницы идут одной непрерывной лентой. Стрелки вверху листают, «+» добавляет страницу после текущей. Пальцами страницу можно сдвинуть вбок за край экрана — примерно на половину ширины, — чтобы писать у самого края листа. Прокрутка вверх-вниз при этом не съезжает вбок. Отпущенная с разгона страница едет дальше и плавно останавливается — у края или от нового касания.", "Pages run as one continuous strip. The arrows at the top turn pages, “+” adds a page after the current one. With fingers, a page can be pushed sideways past the screen edge — about half its width — to write right at the edge of the sheet. Scrolling up and down does not drift sideways. A page let go with a fling keeps moving and stops smoothly — at the edge or at a new touch."),
            tr("Панель «Страницы»", "“Pages” panel") to tr("Миниатюры всех страниц: касание — переход; удержать и тянуть — переставить страницу; удержать и отпустить — меню: дублировать, переместить выше/ниже, вставить пустую, размер, удалить. Страница на экране при этом остаётся на месте.", "Thumbnails of all pages: tap to go there; hold and drag to reorder; hold and release — a menu: duplicate, move up/down, insert blank, size, delete. The page on the screen stays where it is."),
            tr("Отступ страницы", "Page margin") to tr("«Ещё → Отступ страницы слева или справа…»: свободное место сбоку от страницы — например, чтобы положить руку. Страница уменьшается и встаёт в оставшуюся часть экрана.", "“More → Page margin on the left or right…”: free space beside the page — to rest your hand, for example. The page shrinks and fits into the rest of the screen."),
            tr("Размер и ориентация", "Size and orientation") to tr("Выбираются уже при создании тетради (в «Дополнительных настройках», миниатюры фона показывают выбранную форму листа), а потом — «Ещё → Размер и ориентация страницы…»: A3, A4, A5, A6, B5, Letter, Legal, квадрат; книжная или альбомная, для одной страницы или для всех. Новая страница берёт размер предыдущей. Записи сохраняют размер в миллиметрах.", "Chosen when creating a notebook (in “More settings”; background thumbnails show the chosen sheet shape), and later — “More → Page size and orientation…”: A3, A4, A5, A6, B5, Letter, Legal, square; portrait or landscape, for one page or all. A new page takes the size of the previous one. Writing keeps its size in millimetres."),
            tr("Фон", "Background") to tr("«Ещё → Фон» — отдельно для светлой и тёмной темы: чистая, линейка, мелкая линейка, клетка, клетка пунктиром, точки, миллиметровка, нотный стан, конспект Корнелла, неделя или своё фото. Цвет листа — любой. Ползунок «Линии фона» делает разлиновку бледнее, вплоть до едва заметной.", "“More → Background” — separately for the light and dark theme: blank, lined, narrow lined, grid, dotted grid, dots, graph paper, music staff, Cornell notes, week, or your own photo. Any paper colour. The “Background lines” slider makes the ruling fainter, down to barely visible."),
            tr("Вставить место", "Insert space") to tr("«⋮ → Вставить место»: штрих вниз от нужного места раздвигает строки, вверх — убирает пустое место. Не поместившееся переходит на новую страницу.", "“⋮ → Insert space”: a stroke down from the right place spreads lines apart, up removes empty space. What does not fit moves to a new page."),
            tr("Оглавление", "Contents") to tr("«⋮ → Оглавление…» — разделы тетради с номерами страниц; касание — переход.", "“⋮ → Contents…” — the notebook's sections with page numbers; tap to go there."),
            tr("Слои", "Layers") to tr("«⋮ → Слои…»: на какой слой пишется новое, какие слои видны и какие закреплены (их не сотрёт ластик и не выделит лассо).", "“⋮ → Layers…”: which layer new writing goes onto, which layers are shown and which are locked (the eraser won't erase them, the lasso won't select them)."),
            tr("Вкладки", "Tabs") to tr("Открытые тетради — вкладками над редактором (до пяти); ✕ закрывает вкладку.", "Open notebooks are tabs above the editor; ✕ closes a tab."),
            tr("Карточки", "Cards") to tr("«⋮ → Повторение: карточки из маркера подсказок» — каждая полоса маркера подсказок становится карточкой с интервальным повторением.", "“⋮ → Review: cards from the hint highlighter” — each band of the hint highlighter becomes a card with spaced repetition."),
            tr("Запись звука", "Sound recording") to tr("«⋮ → Записать звук», пишите, «Стоп»: написанное подчёркнуто оранжевым, касание слова пальцем включает звук с момента, когда оно писалось.", "“⋮ → Record sound”, write, “Stop”: writing made meanwhile is underlined in orange, and touching a word with a finger plays the sound from the moment it was written."),
        ),
    ),
    Topic(
        tr("Распознавание и поиск", "Recognition and search"),
        listOf(
            tr("Включить", "Turn on") to tr("Кнопка «Включить» под строкой поиска в библиотеке один раз загружает модель русского почерка (~15 МБ). Дальше всё распознаётся прямо на планшете, без интернета, в фоне.", "The “Turn on” button under the search line in the library downloads the handwriting model for the interface language once (~15 MB). After that everything is recognised right on the tablet, offline, in the background."),
            tr("Поиск", "Search") to tr("В библиотеке — по названиям и рукописному тексту всех тетрадей. В редакторе кнопка «Поиск» ищет в этой тетради; результат открывает страницу и подсвечивает строку.", "In the library — by titles and the handwriting of all notebooks. In the editor the “Search” button searches this notebook; a result opens the page and lights up the line."),
            tr("Текст страницы", "Page text") to tr("«Ещё → Распознанный текст страницы» — весь текст страницы для копирования.", "“More → Recognised text of the page” — all the text of the page, to copy."),
        ),
    ),
    Topic(
        tr("Математика: ответы после «=»", "Maths: answers after “=”"),
        listOf(
            tr("Как включить", "How to turn on") to tr("Иконка «=✱» вверху редактора (первый раз загружает модель цифр ~15 МБ). Напишите выражение и «=» — через секунду синим появится ответ. Ответ не записывается в тетрадь: исправите числа — пересчитается, сотрёте «=» — пропадёт.", "The “=✱” icon at the top of the editor (the first time it downloads a digit model, ~15 MB). Write an expression and “=” — a second later the answer appears in blue. The answer is not written into the notebook: change the numbers and it is recalculated, erase the “=” and it disappears."),
            tr("Что понимает", "What it understands") to tr("Дроби чертой, степени, индексы (log₂8), корни, |x|, проценты, факториал, градусы и минуты (sin 30°, 2·30°15′), sin, cos, tg, ctg, arcsin…, ln, lg, log, π, e.", "Fractions with a bar, powers, indices (log₂8), roots, |x|, percentages, factorial, degrees and minutes (sin 30°, 2·30°15′), sin, cos, tan, cot (tg, ctg), arcsin…, ln, lg, log, π, e."),
            tr("Переменные и функции", "Variables and functions") to tr("Напишите a = 5 или f(x) = x² + 1 — ниже на странице можно использовать: 2a + 1 =, f(3) =, f'(3) =. Если неизвестные остались — ответ формулой (2x + 3x = → 5x).", "Write a = 5 or f(x) = x² + 1 — further down the page you can use: 2a + 1 =, f(3) =, f'(3) =. If unknowns remain, the answer is a formula (2x + 3x = → 5x)."),
            tr("Анализ", "Calculus") to tr("Производные: (x³)' =, d/dx (…) =, вторая d²/dx². Интегралы: ∫ x² dx = → x³/3 + C, с пределами (и ∞) — числом.", "Derivatives: (x³)' =, d/dx (…) =, second d²/dx². Integrals: ∫ x² dx = → x³/3 + C; with limits (∞ too) — a number."),
            tr("Уравнения и системы", "Equations and systems") to tr("x³ = 6x² − 12x + 11 — решение рядом; если ниже написать x =, ответ встанет туда. Корни точно, когда возможно: 1 ± √2, (−1 + √5)/2. Системы — высокая «{» с уравнениями справа; тригонометрические — общим видом.", "x³ = 6x² − 12x + 11 — the solution appears next to it; if you write x = below, the answer goes there. Roots are exact when possible: 1 ± √2, (−1 + √5)/2. Systems — a tall “{” with equations on the right; trigonometric ones — in general form."),
            tr("Неравенства", "Inequalities") to tr("x² < 4 → x ∈ (−2; 2), 2x − 4 ≥ 0 → x ∈ [2; +∞); решаются методом интервалов.", "x² < 4 → x ∈ (−2; 2), 2x − 4 ≥ 0 → x ∈ [2; +∞); solved by the interval method."),
            tr("Матрицы", "Matrices") to tr("В высоких скобках: сложение, умножение, степень, A⁻¹, Aᵀ; определитель — между вертикальными чертами или det.", "In tall brackets: addition, multiplication, power, A⁻¹, Aᵀ; the determinant — between vertical bars or det."),
            tr("Графики", "Graphs") to tr("y = x² − 3, y = sin x, y = 1/x или функция f(x) = … — рядом появляется график с осями и сеткой; окно подбирается так, чтобы были видны корни, вершины и разрывы.", "y = x² − 3, y = sin x, y = 1/x or a function f(x) = … — a graph with axes and a grid appears next to it; the window is chosen so that roots, vertices and breaks are visible."),
            tr("3D-графики", "3D graphs") to tr("z = x² + y², z = sin x · cos y — поверхность рядом с формулой; касание открывает её крупно, поворот пальцем.", "z = x² + y², z = sin x · cos y — a surface next to the formula; a tap opens it large, turn it with a finger."),
            tr("Единицы измерения", "Units") to tr("«⋮ → Единицы и константы в формулах»: 9,8 м/с² · 3 с = 29,4 м/с, 60 км/ч · 2 ч = 120 км; константы g, c, G, R, N_A, k_B. Сложить метры и секунды нельзя — будет ошибка.", "“⋮ → Units and constants in formulas”: 9.8 m/s² · 3 s = 29.4 m/s, 60 km/h · 2 h = 120 km; constants g, c, G, R, N_A, k_B. Metres and seconds can't be added — that is an error."),
            tr("Неверный ответ", "Wrong answer") to tr("Касание ответа → «Неверно…» → верный ответ → «Сохранить пример»: файл с примером можно отправить разработчику.", "Tap the answer → “Wrong…” → the right answer → “Save example”: the example file can be sent to the developer."),
            tr("Ход решения", "Solution steps") to tr("Нажмите на ответ пальцем — окно с ответом, решением (дискриминант, метод Крамера…) и кнопкой «Копировать». «Ещё → Ответы: обыкновенные / десятичные дроби» переключает вид чисел.", "Tap the answer with a finger — a window with the answer, the solution (discriminant, Cramer's rule…) and a “Copy” button. “More → Answers: fractions / decimals” switches how numbers are shown."),
        ),
    ),
    Topic(
        tr("Обмен, импорт и экспорт", "Sharing, import and export"),
        listOf(
            tr("Файл тетради (.inknote)", "Notebook file (.inknote)") to tr("«Ещё → Поделиться файлом тетради» или «Сохранить файл тетради…». Внутри все страницы, фоны и PDF — у друга это обычная редактируемая тетрадь (нужна та же версия InkNotes или новее).", "“More → Share the notebook file” or “Save the notebook file…”. It holds all pages, backgrounds and PDFs — for a friend it is an ordinary editable notebook (the same version of InkNotes or newer is needed)."),
            tr("Много тетрадей (.inknotes)", "Many notebooks (.inknotes)") to tr("Несколько тетрадей или папки целиком одним файлом: «Выбрать несколько → Экспорт…», «Ещё → Экспорт всех тетрадей…» или «Экспорт…» в окне папки.", "Several notebooks or whole folders in one file: “Select several → Export…”, “More → Export all notebooks…” or “Export…” in a folder's window."),
            tr("Открыть файл", "Open a file") to tr("Импорт → «Файлы тетрадей» (можно сразу несколько), «Открыть с помощью» или «Поделиться» из мессенджера. Если тетрадь уже есть — «Заменить» или «Сохранить копии».", "Import → “Notebook files” (several at once too), “Open with” or “Share” from a messenger. If a notebook is already here — “Replace” or “Keep copies”."),
            "PDF" to tr("Импорт → «PDF…» создаёт тетрадь, где каждая страница PDF — фон, поверх которого можно писать. В редакторе «Ещё → Экспорт в PDF…» сохраняет тетрадь в PDF (линии — вектором, чёткие при любом увеличении).", "Import → “PDF…” creates a notebook where each PDF page is a background to write on. In the editor “More → Export…” saves the notebook as a PDF (lines as vectors, sharp at any zoom)."),
            tr("Версии", "Versions") to tr("Страницы с печатным текстом или слоями, записи звука, оглавление и ссылки открываются только в InkNotes 0.30 и новее: у друга должна быть эта же версия.", "Pages with typed text or layers, sound recordings, contents and links open only in InkNotes 0.30 and newer: a friend needs the same version."),
        ),
    ),
    Topic(
        tr("Корзина и автокопия", "Trash and auto backup"),
        listOf(
            tr("Корзина", "Trash") to tr("Удалённая тетрадь 30 дней лежит в «Ещё → Корзина…»: её можно восстановить (вернётся в свою папку) или удалить насовсем. Старше 30 дней удаляются сами.", "A deleted notebook stays in “More → Trash…” for 30 days: it can be restored (it returns to its folder) or deleted for good. Older than 30 days, they are deleted by themselves."),
            tr("Автокопия", "Auto backup") to tr("«Ещё → Автокопия…»: выберите папку (на устройстве или Google Диск). Раз в день при выходе из приложения, если что-то менялось, все тетради сохраняются туда одним файлом; хранятся 7 последних копий. «Копия сейчас» — сразу. Восстановить — импортом этого файла.", "“More → Auto backup…”: choose a folder (on the device or Google Drive). Once a day when you leave the app, if anything changed, all notebooks are saved there as one file; the last 7 copies are kept. “Back up now” — at once. To restore — import that file."),
        ),
    ),
    Topic(
        tr("Оформление", "Appearance"),
        listOf(
            tr("Стили интерфейса", "Interface styles") to tr("Шестерёнка в библиотеке. «Классический»; «Премиум» — кожаные обложки и золото; «Минимал» — монохром и тонкие линии; «Загадочный» — пергамент, золото и шесть старинных переплётов; «Жидкое стекло» — полупрозрачные стеклянные панели как в iPhone; «Тетрадки» — пастельные пластиковые обложки и washi-скотч. У каждого стиля свой набор иконок.", "The gear in the library. “Classic”; “Premium” — leather covers and gold; “Minimal” — monochrome and thin lines; “Mystic” — parchment, gold and six antique bindings; “Liquid glass” — translucent glass panels like on an iPhone; “Copybooks” — pastel plastic covers and washi tape. Each style has its own icon set. The interface language is chosen there too."),
            tr("Вид обложки", "Cover look") to tr("В стилях «Загадочный» и «Тетрадки» для каждой тетради выбирается свой вид обложки — в окнах «Новая тетрадь» и «Тетрадь».", "In the “Mystic” and “Copybooks” styles each notebook gets its own cover look — in the “New notebook” and “Notebook” windows."),
            tr("Полупрозрачные обложки", "See-through covers") to tr("Переключатель в настройках: обложка становится цветным стеклом или плёнкой, сквозь которую видна первая страница.", "A switch in the settings: the cover becomes coloured glass or film with the first page showing through."),
            tr("Тема", "Theme") to tr("Системная, светлая или тёмная — кнопкой в библиотеке или «Ещё → Тема» в редакторе.", "System, light or dark — with the button in the library or “More → Theme” in the editor."),
        ),
    ),
    Topic(
        tr("Лицензии", "Licenses"),
        listOf(
            "AndroidX, Jetpack Compose, Material 3, Ink, Motion Prediction" to tr("© The Android Open Source Project. Лицензия Apache 2.0.", "© The Android Open Source Project. Apache License 2.0."),
            "Kotlin, kotlinx.coroutines" to tr("© JetBrains s.r.o. и участники. Лицензия Apache 2.0.", "© JetBrains s.r.o. and contributors. Apache License 2.0."),
            "OkHttp, Okio" to tr("© Square, Inc. Лицензия Apache 2.0.", "© Square, Inc. Apache License 2.0."),
            "PdfBox-Android" to tr("© Tom Roush, на основе Apache PDFBox (© The Apache Software Foundation). Лицензия Apache 2.0. Встроенные шрифты Liberation — SIL Open Font License 1.1.", "© Tom Roush, based on Apache PDFBox (© The Apache Software Foundation). Apache License 2.0. The bundled Liberation fonts: SIL Open Font License 1.1."),
            "Bouncy Castle" to tr("© The Legion of the Bouncy Castle Inc. Лицензия MIT (используется внутри PdfBox-Android).", "© The Legion of the Bouncy Castle Inc. MIT License (used inside PdfBox-Android)."),
            "Vosk, Kaldi" to tr("© Alpha Cephei Inc., участники Kaldi. Лицензия Apache 2.0. Модели речи vosk-model-small-ru-0.22 и vosk-model-small-en-us-0.15 (Apache 2.0) не входят в приложение: скачиваются, только если попросить расшифровку записи.", "© Alpha Cephei Inc., the Kaldi contributors. Apache License 2.0. The speech models vosk-model-small-ru-0.22 and vosk-model-small-en-us-0.15 (Apache 2.0) are not in the app: they are downloaded only when you ask for a transcript."),
            "JNA" to tr("© Java Native Access. Лицензия Apache 2.0 (или LGPL 2.1 на выбор).", "© Java Native Access. Apache License 2.0 (or LGPL 2.1, at your choice)."),
            "ML Kit Digital Ink Recognition" to tr("© Google LLC. Используется по условиям ML Kit (developers.google.com/ml-kit/terms). Модели распознавания скачиваются один раз и работают без интернета.", "© Google LLC. Used under the ML Kit terms (developers.google.com/ml-kit/terms). The recognition models are downloaded once and work offline."),
            tr("Текст лицензии Apache 2.0", "The Apache License 2.0 text") to "www.apache.org/licenses/LICENSE-2.0",
        ),
    ),
)

/** The guide to every tool and feature: sections on the left, the chosen one on the right; a filter on top. */
@Composable
fun HelpDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(24.dp).widthIn(max = 1100.dp).fillMaxSize(),
        ) {
            var query by remember { mutableStateOf("") }
            var chosen by remember { mutableIntStateOf(0) }
            Column(Modifier.padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Справка", "Help"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(tr("Закрыть", "Close")) }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(tr("Найти в справке: «маркер», «PDF», «график»…", "Search the help: “highlighter”, “PDF”, “graph”…")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                val q = query.trim()
                if (q.isNotEmpty()) {
                    val found = TOPICS.flatMap { t -> t.entries.filter { (h, b) -> h.contains(q, true) || b.contains(q, true) || t.title.contains(q, true) }.map { t.title to it } }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (found.isEmpty()) Text(tr("Ничего не найдено", "Nothing found"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        for ((section, entry) in found) Entry(entry.first, entry.second, section)
                    }
                    return@Column
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    if (maxWidth < 640.dp) {
                        // Narrow screen: every section one under another.
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            for (t in TOPICS) {
                                Text(t.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 10.dp))
                                for ((h, b) in t.entries) Entry(h, b)
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxSize()) {
                            Column(Modifier.width(260.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                                TOPICS.forEachIndexed { i, t ->
                                    val on = i == chosen
                                    Text(
                                        t.title,
                                        color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (on) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                                            .clickable { chosen = i }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                    )
                                }
                            }
                            VerticalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            val scroll = rememberScrollState()
                            LaunchedEffect(chosen) { scroll.scrollTo(0) }
                            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                val t = TOPICS[chosen]
                                Text(t.title, style = MaterialTheme.typography.titleLarge)
                                for ((h, b) in t.entries) Entry(h, b)
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Entry(heading: String, body: String, section: String? = null) {
    Column {
        if (section != null) Text(section, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(heading, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(3.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}
