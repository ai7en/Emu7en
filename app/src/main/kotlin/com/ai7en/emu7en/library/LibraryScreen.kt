package com.ai7en.emu7en.library

import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.Remove
import com.ai7en.emu7en.design.FilledTonalIconButton
import com.ai7en.emu7en.data.IconScales
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.AnimatedVisibility
import com.ai7en.emu7en.data.Duplicates
import com.ai7en.emu7en.design.OutlinedTextField
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import android.view.KeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewCarousel
import com.ai7en.emu7en.design.AlertDialog
import com.ai7en.emu7en.design.Button
import com.ai7en.emu7en.design.DropdownMenu
import com.ai7en.emu7en.design.DropdownMenuItem
import com.ai7en.emu7en.design.FilledTonalButton
import com.ai7en.emu7en.design.FilterChip
import androidx.compose.material3.Icon
import com.ai7en.emu7en.design.IconButton
import androidx.compose.material3.MaterialTheme
import com.ai7en.emu7en.design.Switch
import androidx.compose.material3.Text
import com.ai7en.emu7en.design.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.R
import com.ai7en.emu7en.data.Console
import com.ai7en.emu7en.data.Game
import com.ai7en.emu7en.data.LibraryStyle
import com.ai7en.emu7en.design.GlassBackground
import com.ai7en.emu7en.design.glass
import com.ai7en.emu7en.design.isRelief
import com.ai7en.emu7en.design.reliefSurface
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun LibraryScreen(
    importing: Int?,
    allGames: List<Game>,
    collections: Map<String, Set<Long>>,
    hideDuplicates: Boolean,
    onBulkFavorite: (List<Long>, Boolean) -> Unit,
    onBulkHidden: (List<Long>, Boolean) -> Unit,
    onBulkRemove: (List<Long>) -> Unit,
    onAddToCollection: (String, List<Long>) -> Unit,
    onDeleteCollection: (String) -> Unit,
    style: LibraryStyle,
    plate: com.ai7en.emu7en.data.ListPlate = com.ai7en.emu7en.data.ListPlate.Soft,
    onStyle: (LibraryStyle) -> Unit,
    iconScale: Float,
    onIconScale: (Float) -> Unit,
    autoCovers: Boolean,
    onAutoCovers: (Boolean) -> Unit,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    onDownloadMissing: () -> Unit,
    onSettings: () -> Unit,
    onPlay: (Long) -> Unit,
    onDetails: (Long) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf<Console?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var collapsed by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var barVisible by remember { mutableStateOf(true) }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var noCover by rememberSaveable { mutableStateOf(false) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var collection by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var collectionDialog by remember { mutableStateOf(false) }
    var removeDialog by remember { mutableStateOf(false) }
    val extra = remember(allGames, hideDuplicates) { if (hideDuplicates) Duplicates.extra(allGames) else emptySet() }
    val games = allGames.filter { showHidden || (!it.hidden && it.id !in extra) }
    val tap: (Game) -> Unit = { game ->
        if (selecting) picked = if (game.id in picked) picked - game.id else picked + game.id else onPlay(game.id)
    }
    val hold: (Game) -> Unit = { game ->
        if (selecting) tap(game) else onDetails(game.id)
    }
    var letters by remember { mutableStateOf(false) }
    var listSelected by rememberSaveable { mutableStateOf<Long?>(null) }
    val sorted = remember(games) { games.sortedBy { it.title.lowercase() } }
    val found = sorted.filter { it.title.contains(query.trim(), ignoreCase = true) }
    val visible = found.filter {
        (filter == null || it.console == filter) && (style != LibraryStyle.Grid || ((!favoritesOnly || it.favorite) &&
            (!noCover || it.coverPath == null) &&
            (collection == null || it.id in collections[collection].orEmpty())))
    }
    val searching = query.isNotBlank()
    val recent = games.filter { (filter == null || it.console == filter) && it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }.take(10)
    val favorites = visible.filter { it.favorite }
    val showRecent = !searching && style != LibraryStyle.Carousel && style != LibraryStyle.List && recent.isNotEmpty()
    // Недавние впереди, затем остальные по имени.
    val featured = games.filter { filter == null || it.console == filter }.sortedByDescending { it.lastPlayed }.take(12)
    val full: (LazyGridItemSpanScope) -> GridItemSpan = { GridItemSpan(it.maxLineSpan) }
    val cell = when (style) {
        LibraryStyle.Shelves -> 104.dp
        LibraryStyle.Grid -> 150.dp
        LibraryStyle.Carousel -> 76.dp
        LibraryStyle.List -> 150.dp
    } * iconScale
    // Нижняя панель уезжает при прокрутке вниз и возвращается при прокрутке вверх.
    val hideOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (abs(available.y) > 6f) barVisible = available.y > 0
                return Offset.Zero
            }
        }
    }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current

    GlassBackground {
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(cell),
                state = grid,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(hideOnScroll)
                    .fadeTop(insets.calculateTopPadding()),
                contentPadding = PaddingValues(
                    start = insets.calculateStartPadding(direction) + 16.dp,
                    top = insets.calculateTopPadding() + 8.dp,
                    end = insets.calculateEndPadding(direction) + 16.dp,
                    bottom = insets.calculateBottomPadding() + 96.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "header", span = full) {
                    Header(
                        query = query,
                        onQuery = { query = it },
                        searchOpen = searchOpen,
                        onSearchOpen = { open ->
                            searchOpen = open
                            if (!open) query = ""
                        },
                        style = style,
                        onStyle = onStyle,
                        iconScale = iconScale,
                        onIconScale = onIconScale,
                        selecting = selecting,
                        onSelecting = { selecting = it; if (!it) picked = emptyList() },
                    )
                }
                if (importing != null) {
                    item(key = "importing", span = full) {
                        Row(
                            Modifier.fillMaxWidth().glass().padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                            Text(stringResource(R.string.importing, importing))
                        }
                    }
                }
                if (games.isEmpty()) {
                    item(span = full) {
                        Text(stringResource(R.string.empty_library), Modifier.fillMaxWidth().glass().padding(20.dp))
                    }
                }
                val present = Console.entries.filter { c -> games.any { it.console == c } }
                if (present.size > 1) {
                    item(key = "console-filter", span = full) {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            (listOf<Console?>(null) + present).forEach { console ->
                                FilterChip(
                                    selected = filter == console,
                                    onClick = { filter = console },
                                    label = { Text(console?.label ?: stringResource(R.string.filter_all)) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                    }
                }
                if (showRecent) {
                    item(key = "recent", span = full) { RecentRow(recent, iconScale, onPlay, onDetails) }
                }
                if (style == LibraryStyle.Shelves && favorites.isNotEmpty()) {
                    item(key = "favorites", span = full) {
                        Text(stringResource(R.string.favorites), style = MaterialTheme.typography.titleMedium)
                    }
                    items(favorites, key = { "fav-${it.id}" }) { game ->
                        GameCard(game, false, { tap(game) }, { hold(game) }, game.id in picked)
                    }
                }
                when (style) {
                    LibraryStyle.Shelves -> Console.entries.forEach { console ->
                        val shelf = visible.filter { it.console == console }
                        if (shelf.isNotEmpty()) {
                            val open = searching || console.name !in collapsed
                            item(key = "shelf-${console.name}", span = full) {
                                ShelfHeader(console, shelf.size, open) {
                                    collapsed = if (open) collapsed + console.name else collapsed - console.name
                                }
                            }
                            if (open) {
                                items(shelf, key = { it.id }) { game ->
                                    GameCard(game, false, { tap(game) }, { hold(game) }, game.id in picked)
                                }
                            }
                        }
                    }

                    LibraryStyle.Grid -> {
                        item(key = "consoles", span = full) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = showHidden,
                                    onClick = { showHidden = !showHidden },
                                    label = { Text(stringResource(R.string.show_hidden)) },
                                    shape = RoundedCornerShape(50),
                                )
                                collections.keys.sorted().forEach { name ->
                                    FilterChip(
                                        selected = collection == name,
                                        onClick = { collection = if (collection == name) null else name },
                                        label = { Text(name) },
                                        shape = RoundedCornerShape(50),
                                    )
                                }
                                FilterChip(
                                    selected = noCover,
                                    onClick = { noCover = !noCover },
                                    label = { Text(stringResource(R.string.no_cover)) },
                                    shape = RoundedCornerShape(50),
                                )
                                FilterChip(
                                    selected = favoritesOnly,
                                    onClick = { favoritesOnly = !favoritesOnly },
                                    label = { Text(stringResource(R.string.favorites)) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                        if (noCover && visible.isNotEmpty()) {
                            item(key = "find-covers", span = full) {
                                FilledTonalButton(onClick = onDownloadMissing, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.find_all_covers, visible.size))
                                }
                            }
                        }
                        items(visible, key = { it.id }) { game ->
                            GameCard(game, false, { tap(game) }, { hold(game) }, game.id in picked)
                        }
                    }

                    LibraryStyle.List -> {
                        items(visible, key = { it.id }, span = { full(this) }) { game ->
                            val ratings by Ratings.ratings.collectAsStateWithLifecycle()
                            GameListRow(
                                game = game,
                                selected = listSelected == game.id && !selecting,
                                plate = plate,
                                scale = iconScale,
                                rating = ratings[game.id] ?: 0,
                                marked = game.id in picked,
                                onClick = {
                                    if (selecting) tap(game) else listSelected = if (listSelected == game.id) null else game.id
                                },
                                onLongClick = { hold(game) },
                                onPlay = { onPlay(game.id) },
                                onRate = { Ratings.set(game.id, it) },
                            )
                        }
                    }

                    LibraryStyle.Carousel -> {
                        if (!searching && featured.isNotEmpty()) {
                            item(key = "carousel", span = full) { Carousel(featured, iconScale, onPlay, onDetails) }
                            item(key = "all", span = full) {
                                Text(stringResource(R.string.all_games), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        items(visible, key = { it.id }) { game ->
                            GameCard(game, true, { tap(game) }, { hold(game) }, game.id in picked)
                        }
                    }
                }
            }
            if (style == LibraryStyle.Grid && visible.size > 12) {
                FilledTonalButton(
                    onClick = { letters = true },
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                        .padding(end = 12.dp, bottom = 96.dp),
                ) { Text(stringResource(R.string.letters)) }
            }
            if (letters) {
                // Перед играми в сетке: шапка, недавние (если есть) и фильтры.
                val before = if (showRecent) 3 else 2
                LetterDialog(
                    letters = visible.map { initial(it.title) }.distinct(),
                    onDismiss = { letters = false },
                    onPick = { letter ->
                        letters = false
                        val index = visible.indexOfFirst { initial(it.title) == letter }
                        if (index >= 0) scope.launch { grid.scrollToItem(before + index) }
                    },
                )
            }
            if (selecting) {
                SelectionBar(
                    count = picked.size,
                    onFavorite = { onBulkFavorite(picked, true); selecting = false; picked = emptyList() },
                    onHide = { onBulkHidden(picked, !showHidden); selecting = false; picked = emptyList() },
                    onCollection = { collectionDialog = true },
                    onRemove = { removeDialog = true },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp),
                )
            }
            if (collectionDialog) {
                CollectionDialog(
                    names = collections.keys.sorted(),
                    onDismiss = { collectionDialog = false },
                    onDelete = { onDeleteCollection(it); if (collection == it) collection = null },
                    onPick = { name ->
                        onAddToCollection(name, picked)
                        collectionDialog = false
                        selecting = false
                        picked = emptyList()
                    },
                )
            }
            if (removeDialog) {
                AlertDialog(
                    onDismissRequest = { removeDialog = false },
                    text = { Text(stringResource(R.string.remove_many_confirm, picked.size)) },
                    confirmButton = {
                        Button(onClick = {
                            onBulkRemove(picked)
                            removeDialog = false
                            selecting = false
                            picked = emptyList()
                        }) { Text(stringResource(R.string.remove_game)) }
                    },
                    dismissButton = { TextButton(onClick = { removeDialog = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
            AnimatedVisibility(
                visible = barVisible && !selecting,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp),
                enter = slideInVertically { it * 2 },
                exit = slideOutVertically { it * 2 },
            ) {
                BottomBar(
                    autoCovers = autoCovers,
                    onAutoCovers = onAutoCovers,
                    onGames = { scope.launch { grid.animateScrollToItem(0) } },
                    onAddFiles = onAddFiles,
                    onAddFolder = onAddFolder,
                    onDownloadMissing = onDownloadMissing,
                    onSettings = onSettings,
                )
            }
        }
    }
}

/** Плавное затухание списка под строкой состояния. */
private fun Modifier.fadeTop(height: androidx.compose.ui.unit.Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val end = height.toPx() + 8.dp.toPx()
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.6f to Color.Black.copy(alpha = 0.15f),
                    1f to Color.Black,
                    startY = 0f,
                    endY = end,
                ),
                blendMode = BlendMode.DstIn,
            )
        }

private val LibraryStyle.label: Int
    get() = when (this) {
        LibraryStyle.Shelves -> R.string.style_shelves
        LibraryStyle.Grid -> R.string.style_grid
        LibraryStyle.Carousel -> R.string.style_carousel
        LibraryStyle.List -> R.string.style_list
    }

private val LibraryStyle.icon: ImageVector
    get() = when (this) {
        LibraryStyle.Shelves -> Icons.Rounded.ViewAgenda
        LibraryStyle.Grid -> Icons.Rounded.GridView
        LibraryStyle.Carousel -> Icons.Rounded.ViewCarousel
        LibraryStyle.List -> Icons.AutoMirrored.Rounded.ViewList
    }

/** Одна строка: название, поиск и выбор вида значками. */
@Composable
private fun Header(
    query: String,
    onQuery: (String) -> Unit,
    searchOpen: Boolean,
    onSearchOpen: (Boolean) -> Unit,
    style: LibraryStyle,
    onStyle: (LibraryStyle) -> Unit,
    iconScale: Float,
    onIconScale: (Float) -> Unit,
    selecting: Boolean,
    onSelecting: (Boolean) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        if (searchOpen) {
            TextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.search_games)) },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        } else {
            Text("Emu7en", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, maxLines = 1)
        }
        IconButton(onClick = { onSearchOpen(!searchOpen) }) {
            Icon(
                if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                stringResource(if (searchOpen) R.string.close else R.string.search_games),
            )
        }
        IconButton(onClick = { onSelecting(!selecting) }) {
            Icon(Icons.Rounded.Checklist, stringResource(if (selecting) R.string.cancel else R.string.select))
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(style.icon, stringResource(R.string.view_style)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(20.dp)) {
                LibraryStyle.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(stringResource(option.label)) },
                        leadingIcon = { Icon(option.icon, null) },
                        onClick = { menu = false; onStyle(option) },
                    )
                }
                // Меню не закрывается: размер подбирается несколькими нажатиями.
                Text(
                    stringResource(R.string.icon_size_value, (iconScale * 100).roundToInt()),
                    Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilledTonalIconButton(
                        onClick = { onIconScale(iconScale - 0.2f) },
                        enabled = iconScale > IconScales.start + 0.01f,
                    ) { Icon(Icons.Rounded.Remove, stringResource(R.string.icons_smaller)) }
                    FilledTonalIconButton(
                        onClick = { onIconScale(iconScale + 0.2f) },
                        enabled = iconScale < IconScales.endInclusive - 0.01f,
                    ) { Icon(Icons.Rounded.Add, stringResource(R.string.icons_bigger)) }
                }
            }
        }
    }
}

@Composable
private fun ShelfHeader(console: Console, count: Int, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = stringResource(if (open) R.string.collapse else R.string.expand), onClick = onToggle)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 6.dp, height = 22.dp).background(console.color, CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(console.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.games_count, count), style = MaterialTheme.typography.labelMedium)
        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Carousel(games: List<Game>, scale: Float, onPlay: (Long) -> Unit, onDetails: (Long) -> Unit) {
    val pager = rememberPagerState { games.size }
    val current = games[pager.currentPage.coerceIn(0, games.lastIndex)]
    Box {
        // Размытая обложка текущей игры; до Android 12 blur не работает, остаётся лёгкая тень цвета.
        BackdropArt(current, Modifier.matchParentSize().clip(RoundedCornerShape(32.dp)).blur(36.dp).alpha(0.35f))
        Column(Modifier.padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(horizontal = 56.dp),
                pageSpacing = 8.dp,
                key = { games[it].id },
            ) { page ->
                val game = games[page]
                GameArt(
                    game,
                    stringResource(R.string.game_art, game.title),
                    Modifier
                        .fillMaxWidth()
                        .height(260.dp * scale.coerceAtMost(1.5f))
                        .graphicsLayer {
                            // Соседние обложки меньше и отвёрнуты: ощущение глубины.
                            val away = (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                            val scale = 1f - 0.16f * abs(away)
                            scaleX = scale
                            scaleY = scale
                            alpha = 1f - 0.4f * abs(away)
                            rotationY = 18f * away
                        }
                        .combinedClickable(onClick = { onPlay(game.id) }, onLongClick = { onDetails(game.id) })
                        .padding(8.dp),
                )
            }
            Text(
                current.title,
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(current.console.label, style = MaterialTheme.typography.labelMedium)
            Button(onClick = { onPlay(current.id) }, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.play))
            }
        }
    }
}

@Composable
private fun BarItem(icon: ImageVector, label: Int, selected: Boolean, onClick: () -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .clip(RoundedCornerShape(24.dp))
            .then(
                if (selected && isRelief()) {
                    Modifier.reliefSurface(RoundedCornerShape(24.dp), pressed = true)
                } else {
                    Modifier.background(if (selected) color.copy(alpha = 0.16f) else Color.Transparent)
                },
            )
            .clickable(role = Role.Button, onClick = onClick)
            .width(92.dp)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color)
        Text(stringResource(label), color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun BottomBar(
    autoCovers: Boolean,
    onAutoCovers: (Boolean) -> Unit,
    onGames: () -> Unit,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    onDownloadMissing: () -> Unit,
    onSettings: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.glass(RoundedCornerShape(32.dp)).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BarItem(Icons.Rounded.SportsEsports, R.string.tab_games, true, onGames)
        Box {
            BarItem(Icons.Rounded.Add, R.string.tab_import, false) { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(20.dp)) {
                listOf(
                    R.string.add_files to onAddFiles,
                    R.string.add_folder to onAddFolder,
                    R.string.refresh_covers to onDownloadMissing,
                ).forEach { (label, action) ->
                    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { menu = false; action() })
                }
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(stringResource(R.string.auto_covers))
                            Text(stringResource(R.string.auto_covers_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    trailingIcon = { Switch(checked = autoCovers, onCheckedChange = null) },
                    onClick = { onAutoCovers(!autoCovers) },
                    modifier = Modifier.semantics { toggleableState = ToggleableState(autoCovers) },
                )
            }
        }
        BarItem(Icons.Rounded.Settings, R.string.settings, false, onSettings)
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    onFavorite: () -> Unit,
    onHide: () -> Unit,
    onCollection: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier.glass(RoundedCornerShape(28.dp)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.selected_count, count), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val on = count > 0
            TextButton(onClick = onFavorite, enabled = on) { Text(stringResource(R.string.favorites)) }
            TextButton(onClick = onCollection, enabled = on) { Text(stringResource(R.string.collection)) }
            TextButton(onClick = onHide, enabled = on) { Text(stringResource(R.string.hide)) }
            TextButton(onClick = onRemove, enabled = on) { Text(stringResource(R.string.remove_short)) }
        }
    }
}

@Composable
private fun CollectionDialog(names: List<String>, onDismiss: () -> Unit, onDelete: (String) -> Unit, onPick: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.collection)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                names.forEach { existing ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(onClick = { onPick(existing) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(existing)
                        }
                        IconButton(onClick = { onDelete(existing); if (names.size == 1) onDismiss() }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.cheat_delete, existing))
                        }
                    }
                }
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text(stringResource(R.string.new_collection)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
                Button(onClick = { onPick(name) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cheat_add))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

private fun initial(title: String): Char =
    title.firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar() ?: '#'

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LetterDialog(letters: List<Char>, onDismiss: () -> Unit, onPick: (Char) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(32.dp),
        text = {
            FlowRow(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                letters.forEach { letter ->
                    FilledTonalButton(onClick = { onPick(letter) }, modifier = Modifier.size(56.dp), contentPadding = PaddingValues(0.dp)) {
                        Text(letter.toString())
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Недавние игры; первая крупнее — «Продолжить». */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentRow(games: List<Game>, scale: Float, onPlay: (Long) -> Unit, onDetails: (Long) -> Unit) {
    Column {
        Text(stringResource(R.string.recent), style = MaterialTheme.typography.titleMedium)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 10.dp),
        ) {
            itemsIndexed(games, key = { _, game -> game.id }) { index, game ->
                Column(
                    Modifier
                        .width((if (index == 0) 220.dp else 108.dp) * scale.coerceAtMost(1.5f))
                        .clip(RoundedCornerShape(16.dp))
                        .combinedClickable(onClick = { onPlay(game.id) }, onLongClick = { onDetails(game.id) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GameArt(game, game.title, Modifier.fillMaxWidth().height(140.dp * scale.coerceAtMost(1.5f)))
                    Text(
                        if (index == 0) stringResource(R.string.continue_game, game.title) else game.title,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameCard(game: Game, compact: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, selected: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused || selected) 3.dp else 0.dp, if (focused || selected) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(16.dp))
            .onKeyEvent { event ->
                val details = event.nativeKeyEvent.keyCode in listOf(KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_MENU)
                if (details && event.type == KeyEventType.KeyUp) onLongClick()
                details
            }
            .combinedClickable(
                onClick = onClick,
                onLongClickLabel = stringResource(R.string.game_details),
                onLongClick = onLongClick,
            ),
    ) {
        GameArt(
            game,
            if (compact) game.title else stringResource(R.string.game_art, game.title),
            Modifier.fillMaxWidth().aspectRatio(game.console.boxRatio),
            small = compact,
        )
        if (!compact) {
            Text(
                (if (selected) "✓ " else if (game.favorite) "★ " else "") + game.title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
            )
        }
    }
}

