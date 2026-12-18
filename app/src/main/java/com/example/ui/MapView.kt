package com.example.ui

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.CanvasItem
import com.example.data.ConnectionType
import com.example.data.Edge
import com.example.data.EdgeEndpointKind
import com.example.data.Todo
import com.example.data.TodoItem
import com.example.data.TextBox
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Note controls below the node card (fase 4, K6): fixed heights, so the
// gesture loop can hit-test the + button / bubble exactly (see controlsAt)
// and both composables stay in sync. Bubble: 56dp fits 2 lines of
// bodySmall + 8dp vertical padding; longer notes are ellipsized (the full
// text lives in the edit dialog).
private val noteGap = 8.dp
private val noteBubbleHeight = 56.dp
private val noteButtonSize = 36.dp

// Ukuran-ukuran tetap isi kartu todo (R1, K11) — dipakai TodoListContent
// (render) dan todoCardHeightDp (grid/hit-test), supaya keduanya tidak
// pernah drift: padding 10dp × 2 + judul 24dp + pemisah 13dp (6+1+6) +
// baris 36dp × N + jeda 8dp + tombol + 28dp.
private val todoCardPadding = 10.dp
private val todoTitleHeight = 24.dp
private val todoDividerBlockHeight = 13.dp
private val todoRowHeight = 36.dp
private val todoAddRowHeight = 28.dp

// Ukuran kotak text box (langkah 7, X4/X5) — SATU sumber untuk render
// Board (TextBoxCardView di DroidCanvasScreen), demo sidebar, render node
// Map (TextBoxNodeCard di bawah), dan pengukuran geometri Map
// (textBoxSizePx), supaya port/hit-test selalu persis di tepi kotak yang
// digambar: lebar mengikuti teks, maksimum 280dp lalu wrap; padding
// 14dp × 8dp di dalam batas lebar itu.
internal val textBoxMaxWidth = 280.dp
internal val textBoxPaddingH = 14.dp
internal val textBoxPaddingV = 8.dp

// Tinggi thumbnail node gambar (R3): bila gambar utuh (Fit, default),
// kotak menyesuaikan rasio media — lebar tetap 180dp, tinggi =
// 180dp × (tinggi/lebar gambar) — jadi screenshot ponsel yang tinggi
// tampil utuh selebar 180dp, bukan mengecil di kotak 120dp. Bila Crop,
// tetap 120dp seperti dulu. width/height CanvasItem = dimensi asli
// piksel gambar (lihat addImages di ViewModel).
fun mapThumbHeightDp(item: CanvasItem, imageFull: Boolean): Dp =
    if (imageFull && item.width > 0f && item.height > 0f) {
        (180f * item.height / item.width).dp
    } else {
        120.dp
    }

// Tinggi kartu node gambar = thumbnail + baris nama/label (~68dp —
// selisih yang sama seperti konstanta lama cardHeight 188dp untuk
// thumbnail 120dp). Dipakai MapView (grid/hit-test) dan
// ViewModel.fitToContent (Map) supaya ketiganya selalu sama.
fun mapCardHeightDp(item: CanvasItem, imageFull: Boolean): Dp =
    mapThumbHeightDp(item, imageFull) + 68.dp

// Tinggi kartu todo (R1, K11) dari jumlah baris — dipakai MapView
// (grid/hit-test) dan ViewModel.fitToContent (Map). Harus sama dengan
// yang dirender TodoListContent di bawah (lihat ukuran-ukuran di atas).
fun todoCardHeightDp(itemCount: Int): Dp =
    todoCardPadding * 2 + todoTitleHeight + todoDividerBlockHeight +
        todoRowHeight * itemCount + 8.dp + todoAddRowHeight

// Status dialog baris todo (R1, K11): dipakai Board (DroidCanvasScreen)
// dan Map (di sini) — item null = tambah baris baru, berisi = ubah.
data class TodoItemDialogState(val todoId: Int, val item: TodoItem?)

// Map view (fase 3) — second presentation over the same Board data (K1):
// one node card per image of the current board, connected by typed edges.
// The Map is as free as the Board (K8): its own pan/zoom camera (separate
// from the Board camera, persisted per board in the ViewModel) and nodes
// that can be dragged anywhere. The grid from fase 2 is only the initial
// placement for nodes that were never positioned (mapX == 0f && mapY == 0f).
// Todos (T5, K7; R1, K11) are nodes too: the same list card as on the
// Board (TodoListContent — judul + daftar + tombol +), 180dp wide, tinggi
// ikut jumlah baris, with ports at the title center — so a todo can be an
// edge endpoint (dot-to-dot) and can be dragged. Ketuk judul/baris/+
// membuka dialognya masing-masing (dialog hidup di MapView ini);
// centang di tiap baris men-toggle baris itu. Text boxes (X5, K5) are
// nodes too: the same label box as on the Board (width follows the text,
// measured for geometry), ports at the box edges, tap opens the text
// dialog; delete stays on the Board, like todos.
//
// Touch disambiguation (T7) — one awaitEachGesture loop for the whole Map
// area, like the Board background handler, so no two detectors fight over
// the same touch: a touch on a port starts an edge, on a card drags the
// node, on empty space pans/zooms. A tap on an edge line opens the delete
// confirmation. A touch starting on the note controls below a card (+
// button, note bubble) is IGNORED by the loop (fase 4) — the clickable
// controls handle it, so it neither drags the node nor pans the map.
// Edges are drawn UNDER the cards; their geometry is derived from the node
// positions at render time (K5), so lines follow live while a node is
// dragged. Notes (fase 4, K6/O2/O4) live only in Map: a + button under each
// card opens the note dialog; a note shows as a bubble under the card plus
// a small comment icon on the card.
@Composable
fun MapView(
    items: List<CanvasItem>,
    edges: List<Edge>,
    todos: List<Todo>,
    todoItems: List<TodoItem>,
    textBoxes: List<TextBox>,
    viewModel: DroidCanvasViewModel,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    // Gambar node: utuh (Fit) atau terpotong (Crop) — lihat
    // viewModel.mapImageFull (opsi di Settings, default utuh).
    val imageFull = viewModel.mapImageFull
    val alwaysFullRes = viewModel.alwaysFullRes
    val mapHdItemId = viewModel.mapHdItemId
    val cardWidth = 180.dp
    // Tinggi kartu TIDAK lagi satu konstanta (R3): thumbnail gambar ikut
    // rasio media (mapThumbHeightDp) dan kartu todo ikut jumlah baris
    // (todoCardHeightDp) — dihitung per node di buildNodes di bawah.
    // Grid rows are NOT a fixed height: each row is as tall as its tallest
    // node (see gridRowTopYPx), so a noted/tall node never overlaps the
    // row below.
    val cellGap = 16.dp
    val startPadding = 16.dp
    // Port center default dari atas kartu (dipakai bila port node tidak
    // ditemukan di peta — seharusnya tidak terjadi; tiap node menyimpan
    // portYOffsetPx-nya sendiri). Node gambar lama: tengah thumbnail
    // 120dp = 60dp.
    val portCenterYOffset = 60.dp

    val cardWidthPx = with(density) { cardWidth.toPx() }
    val cellWidthPx = with(density) { (cardWidth + cellGap).toPx() }
    val cellGapPx = with(density) { cellGap.toPx() }
    val startXPx = with(density) { startPadding.toPx() }
    val startYPx = with(density) { startPadding.toPx() }
    val portYOffsetPx = with(density) { portCenterYOffset.toPx() }
    // The port visual is 12dp; the touch target is a generous 28dp radius
    // around its center. Same radius for tapping a thin edge line.
    val portTouchRadiusPx = with(density) { 28.dp.toPx() }
    val edgeTouchRadiusPx = with(density) { 28.dp.toPx() }
    // Note controls hit-test sizes (fase 4): same fixed heights as
    // MapNodeCard below, in content px. The + button's touch target is a
    // generous 28dp radius around its center, like the ports.
    val noteGapPx = with(density) { noteGap.toPx() }
    val noteBubbleHeightPx = with(density) { noteBubbleHeight.toPx() }
    val noteButtonSizePx = with(density) { noteButtonSize.toPx() }
    val noteButtonTouchRadiusPx = with(density) { 28.dp.toPx() }

    // Fresh data for the gesture loop: pointerInput(Unit) never restarts,
    // so the loop reads through these instead of the captured params.
    val currentItems by rememberUpdatedState(items)
    val currentEdges by rememberUpdatedState(edges)
    val currentTodos by rememberUpdatedState(todos)
    val currentTodoItems by rememberUpdatedState(todoItems)
    val currentTextBoxes by rememberUpdatedState(textBoxes)

    // Temp edge line while creating an edge (content coords), the pending
    // (from, to) endpoint pair for the type picker, and the edge awaiting delete.
    var tempEdgeStart by remember { mutableStateOf<Offset?>(null) }
    var tempEdgeEnd by remember { mutableStateOf<Offset?>(null) }
    var pendingEdge by remember { mutableStateOf<Pair<MapEndpoint, MapEndpoint>?>(null) }
    var edgeToDelete by remember { mutableStateOf<Edge?>(null) }

    // Note dialog (fase 4, T8): the item being edited and the draft text.
    var noteDialogItem by remember { mutableStateOf<CanvasItem?>(null) }
    var noteDraft by remember { mutableStateOf("") }
    // Pemicu efek pop (ADR-024): (id node, nonce) — nonce naik tiap ketuk
    // supaya ketuk berulang pada node yang sama memicu animasi lagi.
    var popNode by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    // Dialog judul + baris todo (R1, K11): judul dari ketuk judul kartu;
    // baris dari ketuk teks baris / tambah dari tombol + di kartu.
    var todoTitleDialog by remember { mutableStateOf<Todo?>(null) }
    var todoTitleDraft by remember { mutableStateOf("") }
    var todoItemDialog by remember { mutableStateOf<TodoItemDialogState?>(null) }
    var todoItemDraft by remember { mutableStateOf("") }
    var todoItemToDelete by remember { mutableStateOf<TodoItem?>(null) }

    // Dialog ubah teks text box (X5, K6): dari ketuk node text box.
    // Hapus text box hanya dari menu Board, seperti todo.
    var textBoxDialog by remember { mutableStateOf<TextBox?>(null) }
    var textBoxDraft by remember { mutableStateOf("") }

    val textMeasurer = rememberTextMeasurer()
    val labelStyle = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface
    )
    val labelPillBackground = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
    val tempLineColor = MaterialTheme.colorScheme.onSurfaceVariant
    // Gaya teks text box — sama dengan yang dirender TextBoxNodeCard dan
    // kartu Board (bodyMedium), supaya hasil ukur = kotak yang digambar.
    val textBoxStyle = MaterialTheme.typography.bodyMedium

    // Ukuran kotak text box dalam px konten (X5): teks diukur dengan gaya
    // + batas lebar yang sama persis dengan render (lebar maks 280dp
    // termasuk padding), lalu padding ditambahkan. Teks kosong dirender
    // sebagai "Teks kosong", jadi itu yang diukur.
    fun textBoxSizePx(text: String): Pair<Float, Float> {
        val maxTextWidthPx = with(density) { (textBoxMaxWidth - textBoxPaddingH * 2).toPx() }
        val layout = textMeasurer.measure(
            text = text.ifEmpty { "Teks kosong" },
            style = textBoxStyle,
            constraints = Constraints(maxWidth = maxTextWidthPx.roundToInt())
        )
        val widthPx = layout.size.width + with(density) { (textBoxPaddingH * 2).toPx() }
        val heightPx = layout.size.height + with(density) { (textBoxPaddingV * 2).toPx() }
        return widthPx to heightPx
    }

    // Semua node (gambar + todo + text box) dalam SATU daftar terurut —
    // gambar dulu, lalu todo, lalu text box — supaya slot grid awal tidak
    // bertumpuk (T5) dan yang digambar terakhir ada di atas. Dipakai badan
    // MapView dan loop gesture (positionsOf di bawah). Tinggi kartu per
    // node (R1/R3): gambar ikut rasio thumbnail, todo ikut jumlah baris;
    // port gambar di tengah thumbnail, port todo di tengah judul. Text
    // box (X5): lebar+tinggi ikut teks terukur, port di tengah kotak;
    // posisi tersimpan text box adalah TITIK TENGAH (X1), jadi di sini
    // diubah ke kiri-atas seperti node lain — kecuali sentinel (0,0)
    // yang harus tetap (0,0) supaya logika grid mengenalinya.
    fun buildNodes(
        itemList: List<CanvasItem>,
        todoList: List<Todo>,
        itemRows: List<TodoItem>,
        textBoxList: List<TextBox>
    ): List<MapNode> =
        itemList.map { item ->
            val cardH = with(density) { mapCardHeightDp(item, imageFull).toPx() }
            MapNode(
                id = item.id, kind = EdgeEndpointKind.ITEM,
                mapX = item.mapX, mapY = item.mapY,
                widthPx = cardWidthPx,
                heightPx = nodeHeightPx(item, cardH, noteGapPx, noteBubbleHeightPx, noteButtonSizePx),
                cardHeightPx = cardH,
                portYOffsetPx = with(density) { (mapThumbHeightDp(item, imageFull) / 2).toPx() }
            )
        } + todoList.map { todo ->
            val rows = itemRows.count { it.todoId == todo.id }
            // Ukuran dari Layers (S3, ADR-030): seluruh geometri node
            // (lebar/tinggi/port) terkali scale, sama seperti render
            // TodoNodeCard yang diskala layout-nya.
            val cardH = with(density) { todoCardHeightDp(rows).toPx() } * todo.scale
            MapNode(
                id = todo.id, kind = EdgeEndpointKind.TODO,
                mapX = todo.mapX, mapY = todo.mapY,
                widthPx = cardWidthPx * todo.scale,
                heightPx = cardH,
                cardHeightPx = cardH,
                portYOffsetPx = with(density) { (todoCardPadding + todoTitleHeight / 2).toPx() } * todo.scale
            )
        } + textBoxList.map { textBox ->
            val (measuredWidthPx, measuredHeightPx) = textBoxSizePx(textBox.text)
            val boxWidthPx = measuredWidthPx * textBox.scale
            val boxHeightPx = measuredHeightPx * textBox.scale
            val positioned = !(textBox.mapX == 0f && textBox.mapY == 0f)
            MapNode(
                id = textBox.id, kind = EdgeEndpointKind.TEXTBOX,
                mapX = if (positioned) textBox.mapX - boxWidthPx / 2 else 0f,
                mapY = if (positioned) textBox.mapY - boxHeightPx / 2 else 0f,
                widthPx = boxWidthPx,
                heightPx = boxHeightPx,
                cardHeightPx = boxHeightPx,
                portYOffsetPx = boxHeightPx / 2
            )
        }

    // Node top-left positions in Map content coords (stored mapX/mapY, or a
    // deterministic grid slot when never positioned). Row tops come from
    // gridRowTopYPx, so rows grow with their tallest node.
    fun positionsOf(nodes: List<MapNode>, cols: Int): Map<MapEndpoint, Offset> {
        val tops = gridRowTopYPx(nodes, cols, cellGapPx, startYPx)
        return nodes.mapIndexed { index, node ->
            MapEndpoint(node.kind, node.id) to effectiveMapPosition(
                node, index, cols, cellWidthPx, tops, startXPx
            )
        }.toMap()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("map_view")
    ) {
        val columns = ((maxWidth - startPadding * 2 + cellGap) / (cardWidth + cellGap))
            .toInt().coerceAtLeast(1)
        val currentColumns by rememberUpdatedState(columns)

        // Node top-left positions in Map content coords (stored mapX/mapY,
        // or a deterministic grid slot when never positioned). Row tops
        // come from gridRowTopYPx, so rows grow with their tallest node.
        val allNodes = buildNodes(items, todos, todoItems, textBoxes)
        val positions = positionsOf(allNodes, columns)
        val nodeByEndpoint = allNodes.associateBy { MapEndpoint(it.kind, it.id) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downScreen = down.position
                        // The camera is fixed for the whole gesture in
                        // NODE_DRAG / EDGE_CREATE (single finger); PAN
                        // updates it live through the ViewModel, so the
                        // start values are captured for hit tests.
                        val scaleAtDown = viewModel.mapScale
                        val txAtDown = viewModel.mapTranslateX
                        val tyAtDown = viewModel.mapTranslateY
                        fun toContent(screen: Offset) =
                            Offset((screen.x - txAtDown) / scaleAtDown, (screen.y - tyAtDown) / scaleAtDown)
                        fun toScreen(content: Offset) =
                            Offset(content.x * scaleAtDown + txAtDown, content.y * scaleAtDown + tyAtDown)

                        // Topmost first: text boxes are drawn after todos,
                        // todos after items, so later nodes are on top.
                        fun portEndpointAt(screenPos: Offset, nodes: List<MapNode>, posById: Map<MapEndpoint, Offset>): MapEndpoint? {
                            for (node in nodes.asReversed()) {
                                val pos = posById[MapEndpoint(node.kind, node.id)] ?: continue
                                val (left, right) = portCenters(pos, node.widthPx, node.portYOffsetPx)
                                if ((toScreen(left) - screenPos).getDistance() <= portTouchRadiusPx) return MapEndpoint(node.kind, node.id)
                                if ((toScreen(right) - screenPos).getDistance() <= portTouchRadiusPx) return MapEndpoint(node.kind, node.id)
                            }
                            return null
                        }

                        fun nodeEndpointAt(screenPos: Offset, nodes: List<MapNode>, posById: Map<MapEndpoint, Offset>): MapEndpoint? {
                            for (node in nodes.asReversed()) {
                                val pos = posById[MapEndpoint(node.kind, node.id)] ?: continue
                                val topLeft = toScreen(pos)
                                val w = node.widthPx * scaleAtDown
                                val h = node.cardHeightPx * scaleAtDown
                                if (screenPos.x in topLeft.x..(topLeft.x + w) &&
                                    screenPos.y in topLeft.y..(topLeft.y + h)
                                ) return MapEndpoint(node.kind, node.id)
                            }
                            return null
                        }

                        // The note controls below a card (fase 4): the note
                        // bubble (only when the item has a note) and the
                        // circular + button. A touch starting here belongs
                        // to those clickables, so the loop must NOT drag
                        // the node (and must not pan either — see IGNORED).
                        // Hit-tested exactly (bubble rect, button circle),
                        // so the gaps between card/bubble/button still pan.
                        // Checked before nodeAt: the strip is below the
                        // card, so it never overlaps the card itself.
                        fun controlsAt(screenPos: Offset, list: List<CanvasItem>, posById: Map<MapEndpoint, Offset>): CanvasItem? {
                            for (item in list.asReversed()) {
                                val pos = posById[MapEndpoint(EdgeEndpointKind.ITEM, item.id)] ?: continue
                                val topLeft = toScreen(pos)
                                val hasNote = item.note.isNotBlank()
                                // Tinggi kartu per item (R3): thumbnail ikut rasio media.
                                val itemCardHeightPx = with(density) { mapCardHeightDp(item, imageFull).toPx() }
                                val bubbleTop = topLeft.y + (itemCardHeightPx + noteGapPx) * scaleAtDown
                                if (hasNote) {
                                    val bubbleBottom = bubbleTop + noteBubbleHeightPx * scaleAtDown
                                    if (screenPos.x in topLeft.x..(topLeft.x + cardWidthPx * scaleAtDown) &&
                                        screenPos.y in bubbleTop..bubbleBottom
                                    ) return item
                                }
                                val buttonTop = bubbleTop +
                                    (if (hasNote) noteBubbleHeightPx + noteGapPx else 0f) * scaleAtDown
                                val buttonCenter = Offset(
                                    topLeft.x + cardWidthPx * scaleAtDown / 2,
                                    buttonTop + noteButtonSizePx * scaleAtDown / 2
                                )
                                if ((buttonCenter - screenPos).getDistance() <= noteButtonTouchRadiusPx) return item
                            }
                            return null
                        }

                        fun edgeAt(screenPos: Offset, edgeList: List<Edge>, posById: Map<MapEndpoint, Offset>, nodeById: Map<MapEndpoint, MapNode>): Edge? {
                            for (edge in edgeList) {
                                val fromEndpoint = MapEndpoint(edge.fromKind, edge.fromItemId)
                                val toEndpoint = MapEndpoint(edge.toKind, edge.toItemId)
                                val fromPos = posById[fromEndpoint] ?: continue
                                val toPos = posById[toEndpoint] ?: continue
                                val fromNode = nodeById[fromEndpoint]
                                val toNode = nodeById[toEndpoint]
                                val curve = edgeCurve(
                                    fromPos, toPos,
                                    fromNode?.widthPx ?: cardWidthPx,
                                    toNode?.widthPx ?: cardWidthPx,
                                    fromNode?.portYOffsetPx ?: portYOffsetPx,
                                    toNode?.portYOffsetPx ?: portYOffsetPx
                                )
                                var minDist = Float.MAX_VALUE
                                for (i in 0..24) {
                                    val pt = cubicPoint(i / 24f, curve.p0, curve.p1, curve.p2, curve.p3)
                                    minDist = min(minDist, (toScreen(pt) - screenPos).getDistance())
                                }
                                if (minDist <= edgeTouchRadiusPx) return edge
                            }
                            return null
                        }

                        val startList = currentItems
                        val startTodoList = currentTodos
                        val startNodes = buildNodes(startList, startTodoList, currentTodoItems, currentTextBoxes)
                        val startPositions = positionsOf(startNodes, currentColumns)
                        val sourceEndpoint = portEndpointAt(downScreen, startNodes, startPositions)
                        val controlsItem = if (sourceEndpoint == null) controlsAt(downScreen, startList, startPositions) else null
                        val targetEndpoint = if (sourceEndpoint == null && controlsItem == null) nodeEndpointAt(downScreen, startNodes, startPositions) else null
                        val mode = when {
                            sourceEndpoint != null -> MapDragMode.EDGE_CREATE
                            controlsItem != null -> MapDragMode.IGNORED
                            targetEndpoint != null -> MapDragMode.NODE_DRAG
                            else -> MapDragMode.PAN
                        }
                        val dragStartPos = targetEndpoint?.let { startPositions[it] }
                        val sourcePort = sourceEndpoint?.let { endpoint ->
                            val pos = startPositions[endpoint] ?: return@let null
                            val node = startNodes.find { it.kind == endpoint.kind && it.id == endpoint.id } ?: return@let null
                            val (left, right) = portCenters(pos, node.widthPx, node.portYOffsetPx)
                            if ((toScreen(left) - downScreen).getDistance() <=
                                (toScreen(right) - downScreen).getDistance()
                            ) left else right
                        }
                        if (mode == MapDragMode.EDGE_CREATE) {
                            tempEdgeStart = sourcePort
                            tempEdgeEnd = toContent(downScreen)
                        }

                        var pastSlop = false
                        var snapshotTaken = false
                        var dragDeltaPx = Offset.Zero
                        var lastFingerScreen = downScreen
                        var zoom = 1f
                        var pan = Offset.Zero
                        val touchSlop = viewConfiguration.touchSlop

                        do {
                            val event = awaitPointerEvent()
                            val active = event.changes.find { it.id == down.id }
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            zoom *= zoomChange
                            pan += panChange
                            val zoomMotion = abs(1 - zoom) * event.calculateCentroidSize(useCurrent = false)
                            val panMotion = pan.getDistance()
                            if (!pastSlop && (zoomMotion > touchSlop || panMotion > touchSlop)) {
                                pastSlop = true
                            }
                            if (active != null) {
                                lastFingerScreen = active.position
                                when (mode) {
                                    MapDragMode.NODE_DRAG -> {
                                        val delta = active.position - active.previousPosition
                                        dragDeltaPx += delta
                                        if (pastSlop && targetEndpoint != null) {
                                            val newX = dragStartPos!!.x + dragDeltaPx.x / scaleAtDown
                                            val newY = dragStartPos.y + dragDeltaPx.y / scaleAtDown
                                            if (targetEndpoint.kind == EdgeEndpointKind.ITEM) {
                                                val targetItem = currentItems.find { it.id == targetEndpoint.id }
                                                if (targetItem != null) {
                                                    // Undo snapshot once, BEFORE any
                                                    // position override is applied —
                                                    // snapshotting later would capture
                                                    // the already-moved position.
                                                    if (!snapshotTaken) {
                                                        viewModel.saveCurrentStateToUndo()
                                                        snapshotTaken = true
                                                    }
                                                    viewModel.updateMapPositionInMemory(targetItem, newX, newY)
                                                }
                                            } else if (targetEndpoint.kind == EdgeEndpointKind.TODO) {
                                                val targetTodo = currentTodos.find { it.id == targetEndpoint.id }
                                                if (targetTodo != null) {
                                                    // Tanpa snapshot undo: todo
                                                    // belum ikut snapshot (T7).
                                                    viewModel.updateTodoMapPositionInMemory(targetTodo, newX, newY)
                                                }
                                            } else {
                                                // Text box (X5): newX/newY
                                                // kiri-atas; yang disimpan
                                                // titik tengah (X1).
                                                val targetTextBox = currentTextBoxes.find { it.id == targetEndpoint.id }
                                                val targetNode = startNodes.find { it.kind == targetEndpoint.kind && it.id == targetEndpoint.id }
                                                if (targetTextBox != null && targetNode != null) {
                                                    viewModel.updateTextBoxMapPositionInMemory(
                                                        targetTextBox,
                                                        newX + targetNode.widthPx / 2,
                                                        newY + targetNode.cardHeightPx / 2
                                                    )
                                                }
                                            }
                                        }
                                        if (delta != Offset.Zero) active.consume()
                                    }
                                    MapDragMode.EDGE_CREATE -> {
                                        tempEdgeEnd = toContent(active.position)
                                        if (active.position != active.previousPosition) active.consume()
                                    }
                                    MapDragMode.PAN -> {
                                        if (pastSlop) {
                                            val centroid = event.calculateCentroid(useCurrent = true)
                                            val centroidCoord = if (centroid != Offset.Unspecified) centroid else down.position
                                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                                // Batas zoom disamakan dengan Board (0,01–10×):
                                                // Map sebelumnya mentok 0,25–4×.
                                                val zoomRes = CanvasZoomHelper.computeZoom(
                                                    viewModel.mapScale, zoomChange, panChange.x, panChange.y,
                                                    viewModel.mapTranslateX, viewModel.mapTranslateY,
                                                    centroidCoord.x, centroidCoord.y, 0.01f, 10f
                                                )
                                                if (zoomRes != null) {
                                                    viewModel.mapScale = zoomRes.nextScale
                                                    viewModel.mapTranslateX = zoomRes.nextTranslateX
                                                    viewModel.mapTranslateY = zoomRes.nextTranslateY
                                                }
                                            }
                                            event.changes.forEach {
                                                if (it.position != it.previousPosition) it.consume()
                                            }
                                        }
                                    }
                                    MapDragMode.IGNORED -> {
                                        // Touch on a note control (+ button
                                        // or bubble): do nothing and consume
                                        // nothing, so the control's own
                                        // onClick still fires on tap, and a
                                        // drag from here moves neither the
                                        // node nor the map.
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        when (mode) {
                            MapDragMode.NODE_DRAG -> {
                                if (pastSlop && targetEndpoint != null) {
                                    // One DB write for the whole drag.
                                    val newX = dragStartPos!!.x + dragDeltaPx.x / scaleAtDown
                                    val newY = dragStartPos.y + dragDeltaPx.y / scaleAtDown
                                    if (targetEndpoint.kind == EdgeEndpointKind.ITEM) {
                                        if (snapshotTaken) {
                                            val targetItem = currentItems.find { it.id == targetEndpoint.id }
                                            if (targetItem != null) viewModel.commitMapPosition(targetItem, newX, newY)
                                        }
                                    } else if (targetEndpoint.kind == EdgeEndpointKind.TODO) {
                                        val targetTodo = currentTodos.find { it.id == targetEndpoint.id }
                                        if (targetTodo != null) viewModel.commitTodoMapPosition(targetTodo, newX, newY)
                                    } else {
                                        // Text box (X5): simpan titik tengah.
                                        val targetTextBox = currentTextBoxes.find { it.id == targetEndpoint.id }
                                        val targetNode = startNodes.find { it.kind == targetEndpoint.kind && it.id == targetEndpoint.id }
                                        if (targetTextBox != null && targetNode != null) {
                                            viewModel.commitTextBoxMapPosition(
                                                targetTextBox,
                                                newX + targetNode.widthPx / 2,
                                                newY + targetNode.cardHeightPx / 2
                                            )
                                        }
                                    }
                                }
                                // Tap pada node (tanpa geser): node gambar =
                                // single HD seperti Board (ketuk lagi =
                                // thumbnail, ketuk node lain = HD pindah);
                                // node text box = dialog ubah teks (K6).
                                // Todo tidak kena (anak-anaknya yang
                                // menangani ketuk judul/baris/+).
                                else if (!pastSlop && targetEndpoint?.kind == EdgeEndpointKind.ITEM) {
                                    viewModel.toggleMapHd(targetEndpoint.id)
                                    popNode = targetEndpoint.id to ((popNode?.second ?: 0) + 1)
                                } else if (!pastSlop && targetEndpoint?.kind == EdgeEndpointKind.TEXTBOX) {
                                    val tapped = currentTextBoxes.find { it.id == targetEndpoint.id }
                                    if (tapped != null) {
                                        textBoxDialog = tapped
                                        textBoxDraft = tapped.text
                                    }
                                }
                            }
                            MapDragMode.EDGE_CREATE -> {
                                tempEdgeStart = null
                                tempEdgeEnd = null
                                val endList = currentItems
                                val endTodoList = currentTodos
                                val endNodes = buildNodes(endList, endTodoList, currentTodoItems, currentTextBoxes)
                                val endPositions = positionsOf(endNodes, currentColumns)
                                // The release target is the whole visual
                                // node (card + note controls below it), not
                                // just the card — releasing on a note bubble
                                // or the + button still counts as that node.
                                val target = nodeEndpointAt(lastFingerScreen, endNodes, endPositions)
                                    ?: controlsAt(lastFingerScreen, endList, endPositions)?.let { MapEndpoint(EdgeEndpointKind.ITEM, it.id) }
                                if (sourceEndpoint != null && target != null && target != sourceEndpoint) {
                                    pendingEdge = sourceEndpoint to target
                                }
                                // Released on empty space or the same node:
                                // cancelled, nothing saved.
                            }
                            MapDragMode.PAN -> {
                                if (!pastSlop) {
                                    // Tap: hit-test the edge curves.
                                    val endNodes = buildNodes(currentItems, currentTodos, currentTodoItems, currentTextBoxes)
                                    val endPositions = positionsOf(endNodes, currentColumns)
                                    val endNodeById = endNodes.associateBy { MapEndpoint(it.kind, it.id) }
                                    val hit = edgeAt(downScreen, currentEdges, endPositions, endNodeById)
                                    if (hit != null) edgeToDelete = hit
                                    // Tap di ruang kosong (bukan garis): HD
                                    // kembali ke thumbnail.
                                    else viewModel.clearMapHd()
                                }
                            }
                            MapDragMode.IGNORED -> {
                                // Touch on a note control: no-op (the
                                // control's onClick already handled the tap).
                            }
                        }
                    }
                }
        ) {
            // Transformed Map content: edges under the node cards.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = viewModel.mapScale
                        scaleY = viewModel.mapScale
                        translationX = viewModel.mapTranslateX
                        translationY = viewModel.mapTranslateY
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Temp line while creating an edge.
                    val start = tempEdgeStart
                    val end = tempEdgeEnd
                    if (start != null && end != null) {
                        drawLine(
                            color = tempLineColor,
                            start = start,
                            end = end,
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    for (edge in edges) {
                        val fromEndpoint = MapEndpoint(edge.fromKind, edge.fromItemId)
                        val toEndpoint = MapEndpoint(edge.toKind, edge.toItemId)
                        val fromPos = positions[fromEndpoint] ?: continue
                        val toPos = positions[toEndpoint] ?: continue
                        val fromNode = nodeByEndpoint[fromEndpoint]
                        val toNode = nodeByEndpoint[toEndpoint]
                        val curve = edgeCurve(
                            fromPos, toPos,
                            fromNode?.widthPx ?: cardWidthPx,
                            toNode?.widthPx ?: cardWidthPx,
                            fromNode?.portYOffsetPx ?: portYOffsetPx,
                            toNode?.portYOffsetPx ?: portYOffsetPx
                        )
                        val type = ConnectionType.fromName(edge.type)
                        val path = Path().apply {
                            moveTo(curve.p0.x, curve.p0.y)
                            cubicTo(
                                curve.p1.x, curve.p1.y,
                                curve.p2.x, curve.p2.y,
                                curve.p3.x, curve.p3.y
                            )
                        }
                        drawPath(
                            path = path,
                            color = Color(type.colorArgb),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                        // Type label pill at the curve midpoint (K3, K5).
                        val mid = cubicPoint(0.5f, curve.p0, curve.p1, curve.p2, curve.p3)
                        val layout = textMeasurer.measure(text = type.label, style = labelStyle)
                        val padX = 8.dp.toPx()
                        val padY = 4.dp.toPx()
                        val pillW = layout.size.width + padX * 2
                        val pillH = layout.size.height + padY * 2
                        drawRoundRect(
                            color = labelPillBackground,
                            topLeft = Offset(mid.x - pillW / 2, mid.y - pillH / 2),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                        drawText(
                            layout,
                            topLeft = Offset(
                                mid.x - layout.size.width / 2,
                                mid.y - layout.size.height / 2
                            )
                        )
                    }
                }
                items.forEachIndexed { index, item ->
                    val position = positions[MapEndpoint(EdgeEndpointKind.ITEM, item.id)] ?: return@forEachIndexed
                    MapNodeCard(
                        item = item,
                        name = "Image #${index + 1}",
                        imageFull = imageFull,
                        alwaysFullRes = alwaysFullRes,
                        isHd = mapHdItemId == item.id,
                        popNonce = popNode?.takeIf { it.first == item.id }?.second ?: 0,
                        onNoteClick = { clicked ->
                            noteDialogItem = clicked
                            noteDraft = clicked.note
                        },
                        modifier = Modifier.offset {
                            IntOffset(position.x.roundToInt(), position.y.roundToInt())
                        }
                    )
                }
                // Todo nodes (T5; R1, K11): kartu daftar + port, sejajar node gambar.
                todos.forEach { todo ->
                    val position = positions[MapEndpoint(EdgeEndpointKind.TODO, todo.id)] ?: return@forEach
                    TodoNodeCard(
                        todo = todo,
                        items = todoItems.filter { it.todoId == todo.id },
                        onTitleClick = { clicked ->
                            todoTitleDialog = clicked
                            todoTitleDraft = clicked.title
                        },
                        onRowClick = { item ->
                            todoItemDialog = TodoItemDialogState(todo.id, item)
                            todoItemDraft = item.text
                        },
                        onToggleItem = { viewModel.toggleTodoItem(it) },
                        onAddClick = { clicked ->
                            todoItemDialog = TodoItemDialogState(clicked.id, null)
                            todoItemDraft = ""
                        },
                        modifier = Modifier.offset {
                            IntOffset(position.x.roundToInt(), position.y.roundToInt())
                        }
                    )
                }
                // Text box nodes (X5, K5): kotak label yang sama seperti
                // Board (lebar mengikuti teks) + port di tepi kotak.
                // Ketuk node = dialog ubah teks (loop gesture di atas);
                // tidak ada anak yang bisa diketuk di dalam kotak.
                textBoxes.forEach { textBox ->
                    val position = positions[MapEndpoint(EdgeEndpointKind.TEXTBOX, textBox.id)] ?: return@forEach
                    TextBoxNodeCard(
                        textBox = textBox,
                        modifier = Modifier.offset {
                            IntOffset(position.x.roundToInt(), position.y.roundToInt())
                        }
                    )
                }
            }
        }

        // Connection type picker (T7): shown after dragging from a port
        // onto another node. No arrows (K4); the line is undirected, so a
        // duplicate of the same type in either direction is refused.
        val pending = pendingEdge
        if (pending != null) {
            val (fromEndpoint, toEndpoint) = pending
            AlertDialog(
                onDismissRequest = { pendingEdge = null },
                title = {
                    Text(
                        text = "Connection type",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                text = {
                    Column {
                        ConnectionType.entries.forEach { type ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val exists = currentEdges.any { edge ->
                                            edge.type == type.name &&
                                                ((edge.fromKind == fromEndpoint.kind && edge.fromItemId == fromEndpoint.id &&
                                                    edge.toKind == toEndpoint.kind && edge.toItemId == toEndpoint.id) ||
                                                    (edge.fromKind == toEndpoint.kind && edge.fromItemId == toEndpoint.id &&
                                                        edge.toKind == fromEndpoint.kind && edge.toItemId == fromEndpoint.id))
                                        }
                                        if (exists) {
                                            Toast.makeText(
                                                context,
                                                "Garis '${type.label}' sudah ada",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            viewModel.insertEdge(
                                                fromItemId = fromEndpoint.id,
                                                toItemId = toEndpoint.id,
                                                type = type,
                                                fromKind = fromEndpoint.kind,
                                                toKind = toEndpoint.kind
                                            )
                                        }
                                        pendingEdge = null
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(type.colorArgb))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = type.label,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { pendingEdge = null }) {
                        Text("Batal")
                    }
                }
            )
        }

        // Delete edge confirmation (T7): opened by tapping an edge line.
        val doomed = edgeToDelete
        if (doomed != null) {
            val type = ConnectionType.fromName(doomed.type)
            AlertDialog(
                onDismissRequest = { edgeToDelete = null },
                title = {
                    Text(
                        text = "Hapus garis",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                text = {
                    Text("Hapus garis '${type.label}' ini?")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteEdge(doomed)
                            edgeToDelete = null
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Hapus", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { edgeToDelete = null }) {
                        Text("Batal")
                    }
                }
            )
        }

        // Note dialog (fase 4, T8 / K6): add or edit the note of one node.
        // The draft is prefilled with the current note; saving blank text
        // clears the note (no bubble). The note bubble shows in Map AND
        // on the Board (O4 direvisi R1 — bubble Board di CanvasItemView);
        // adding/editing is also possible from the Board (+ button under
        // the selected image, same updateNote).
        val noteItem = noteDialogItem
        if (noteItem != null) {
            AlertDialog(
                onDismissRequest = { noteDialogItem = null },
                title = {
                    Text(
                        text = if (noteItem.note.isBlank()) "Add note" else "Edit note",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                text = {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it },
                            label = { Text("Note") },
                            placeholder = { Text("Write a note...") },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("map_note_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            // Fresh item in case the list changed while the
                            // dialog was open; blank draft clears the note.
                            val fresh = currentItems.find { it.id == noteItem.id } ?: noteItem
                            viewModel.updateNote(fresh, if (noteDraft.isBlank()) "" else noteDraft)
                            noteDialogItem = null
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { noteDialogItem = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Dialog judul todo (R1, K11): dari ketuk judul kartu todo.
        val titleTodo = todoTitleDialog
        if (titleTodo != null) {
            AlertDialog(
                onDismissRequest = { todoTitleDialog = null },
                title = {
                    Text(
                        text = if (titleTodo.title.isBlank()) "Judul todo" else "Edit judul",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                text = {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedTextField(
                            value = todoTitleDraft,
                            onValueChange = { todoTitleDraft = it },
                            label = { Text("Judul") },
                            placeholder = { Text("Tulis judul...") },
                            minLines = 1,
                            maxLines = 2,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("map_todo_title_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val fresh = currentTodos.find { it.id == titleTodo.id } ?: titleTodo
                            viewModel.updateTodo(fresh, todoTitleDraft)
                            todoTitleDialog = null
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { todoTitleDialog = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Dialog baris todo (R1, K11): tambah (item null) atau ubah baris.
        // Hapus baris lewat tombol Hapus di sini → konfirmasi terpisah
        // (baris belum ikut undo, T7 — sama seperti hapus todo).
        val itemDialog = todoItemDialog
        if (itemDialog != null) {
            val editing = itemDialog.item
            AlertDialog(
                onDismissRequest = { todoItemDialog = null },
                title = {
                    Text(
                        text = if (editing == null) "Tambah baris" else "Ubah baris",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                text = {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedTextField(
                            value = todoItemDraft,
                            onValueChange = { todoItemDraft = it },
                            label = { Text("Baris") },
                            placeholder = { Text("Tulis baris todo...") },
                            minLines = 1,
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("map_todo_item_input")
                        )
                        if (editing != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = { todoItemToDelete = editing },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Hapus baris", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (editing == null) {
                                viewModel.addTodoItem(itemDialog.todoId, todoItemDraft)
                            } else {
                                val fresh = currentTodoItems.find { it.id == editing.id } ?: editing
                                viewModel.updateTodoItem(fresh, todoItemDraft)
                            }
                            todoItemDialog = null
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { todoItemDialog = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Konfirmasi hapus baris todo (R1, K11).
        val doomedItem = todoItemToDelete
        if (doomedItem != null) {
            AlertDialog(
                onDismissRequest = { todoItemToDelete = null },
                title = {
                    Text(
                        text = "Hapus baris?",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                text = {
                    Text("Baris ini akan dihapus permanen.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteTodoItem(doomedItem)
                            todoItemToDelete = null
                            todoItemDialog = null
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Hapus", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { todoItemToDelete = null }) {
                        Text("Batal")
                    }
                }
            )
        }

        // Dialog ubah teks text box (X5, K6): dari ketuk node text box.
        // Enter = baris baru; simpan kosong dibolehkan. Hapus hanya dari
        // Board (menu long-press), sama seperti todo.
        val textBoxTarget = textBoxDialog
        if (textBoxTarget != null) {
            AlertDialog(
                onDismissRequest = { textBoxDialog = null },
                title = {
                    Text(
                        text = "Ubah teks",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                text = {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedTextField(
                            value = textBoxDraft,
                            onValueChange = { textBoxDraft = it },
                            label = { Text("Teks") },
                            placeholder = { Text("Tulis teks...") },
                            minLines = 3,
                            maxLines = 8,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("map_text_box_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val fresh = currentTextBoxes.find { it.id == textBoxTarget.id } ?: textBoxTarget
                            viewModel.updateTextBox(fresh, textBoxDraft)
                            textBoxDialog = null
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { textBoxDialog = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

// Satu node di Map (T5; X5 text box): gambar, todo, atau text box.
// Lebar + tinggi visual penuh sudah dihitung pemanggil (gambar/todo:
// 180dp; text box: ikut teks terukur), jadi grid dan hit-test tidak perlu
// tahu jenis node-nya. mapX/mapY di sini selalu KIRI-ATAS kartu (text box
// diubah dari titik tengahnya di buildNodes).
private data class MapNode(
    val id: Int,
    val kind: String, // EdgeEndpointKind.ITEM / TODO / TEXTBOX
    val mapX: Float,
    val mapY: Float,
    val widthPx: Float, // lebar kartu (180dp, atau lebar kotak text box)
    val heightPx: Float, // tinggi visual penuh (kartu + kontrol bawah, bila ada)
    val cardHeightPx: Float, // tinggi kartu saja (daerah hit-test node)
    val portYOffsetPx: Float // jarak tengah port dari atas kartu
)

// Satu ujung edge (T5): pasangan (jenis, id) — kunci posisi node dan
// nilai pendingEdge. Data class supaya `target != source` membedakan
// gambar #5 dari todo #5 (id boleh sama angkanya).
private data class MapEndpoint(val kind: String, val id: Int)

// Full visual height of one node in Map content px: the card, then the
// note controls below it (gap + button, plus bubble + gap when the item
// has a note). Derived from the same constants MapNodeCard (layout) and
// controlsAt (hit-test) use, so the three can never drift apart.
// 232dp without a note, 296dp with one.
private fun nodeHeightPx(
    item: CanvasItem,
    cardHeightPx: Float,
    noteGapPx: Float,
    noteBubbleHeightPx: Float,
    noteButtonSizePx: Float
): Float =
    cardHeightPx + noteGapPx +
        (if (item.note.isNotBlank()) noteBubbleHeightPx + noteGapPx else 0f) +
        noteButtonSizePx

// Top y offset of each grid row in Map content px. A row is as tall as
// its tallest node plus a 16dp gap (cellGap), so a noted node never
// overlaps the row below and rows never touch exactly; adding a note to a
// row-0 node pushes every row below it down, removing it pulls them back
// up. Only nodes that were never positioned (the ones actually placed on
// the grid) count toward a row's height — a dragged node's visual lives at
// its stored position, so it must not push grid rows down. A row with no
// grid-placed nodes is 0 tall (no gap either).
private fun gridRowTopYPx(
    nodes: List<MapNode>,
    columns: Int,
    cellGapPx: Float,
    startYPx: Float
): List<Float> {
    val rows = (nodes.size + columns - 1) / columns
    val tops = ArrayList<Float>(rows)
    var y = startYPx
    for (row in 0 until rows) {
        tops.add(y)
        var tallest = 0f
        for (col in 0 until columns) {
            val index = row * columns + col
            if (index >= nodes.size) break
            val node = nodes[index]
            if (node.mapX == 0f && node.mapY == 0f) {
                tallest = max(tallest, node.heightPx)
            }
        }
        y += tallest
        if (tallest > 0f) y += cellGapPx
    }
    return tops
}

// Stored mapX/mapY when the node was positioned, otherwise a deterministic
// grid slot by index (see the MapView header comment). The grid slot's y
// comes from rowTopYPx (see gridRowTopYPx); x is the uniform column pitch.
private fun effectiveMapPosition(
    node: MapNode,
    index: Int,
    columns: Int,
    cellWidthPx: Float,
    rowTopYPx: List<Float>,
    startXPx: Float
): Offset {
    if (node.mapX == 0f && node.mapY == 0f) {
        val column = index % columns
        val row = index / columns
        return Offset(
            x = startXPx + column * cellWidthPx,
            y = rowTopYPx[row]
        )
    }
    return Offset(node.mapX, node.mapY)
}

// Port centers of a node card (left, right), in Map content coords.
// The ports sit half outside the card; their centers are on the card edge.
private fun portCenters(
    nodePos: Offset,
    cardWidthPx: Float,
    portYOffsetPx: Float
): Pair<Offset, Offset> =
    Offset(nodePos.x, nodePos.y + portYOffsetPx) to
        Offset(nodePos.x + cardWidthPx, nodePos.y + portYOffsetPx)

// A cubic bezier between two nodes (K5): from the facing port of the first
// node to the facing port of the second. Lebar tiap node sendiri-sendiri
// (X5: kotak text box tidak 180dp). Control points run along the axis
// of greater separation so the curve stays smooth in both orientations.
private data class EdgeCurve(val p0: Offset, val p1: Offset, val p2: Offset, val p3: Offset)

private fun edgeCurve(
    fromPos: Offset,
    toPos: Offset,
    fromWidthPx: Float,
    toWidthPx: Float,
    fromPortYOffsetPx: Float,
    toPortYOffsetPx: Float
): EdgeCurve {
    val fromCenterX = fromPos.x + fromWidthPx / 2
    val toCenterX = toPos.x + toWidthPx / 2
    val (p0, p3) = if (fromCenterX <= toCenterX) {
        Offset(fromPos.x + fromWidthPx, fromPos.y + fromPortYOffsetPx) to
            Offset(toPos.x, toPos.y + toPortYOffsetPx)
    } else {
        Offset(fromPos.x, fromPos.y + fromPortYOffsetPx) to
            Offset(toPos.x + toWidthPx, toPos.y + toPortYOffsetPx)
    }
    val dx = p3.x - p0.x
    val dy = p3.y - p0.y
    val (p1, p2) = if (abs(dx) >= abs(dy)) {
        val c = max(64f, abs(dx) * 0.5f) * if (dx >= 0) 1f else -1f
        Offset(p0.x + c, p0.y) to Offset(p3.x - c, p3.y)
    } else {
        val c = max(64f, abs(dy) * 0.5f) * if (dy >= 0) 1f else -1f
        Offset(p0.x, p0.y + c) to Offset(p3.x, p3.y - c)
    }
    return EdgeCurve(p0, p1, p2, p3)
}

private fun cubicPoint(t: Float, p0: Offset, p1: Offset, p2: Offset, p3: Offset): Offset {
    val u = 1f - t
    return Offset(
        x = u * u * u * p0.x + 3 * u * u * t * p1.x + 3 * u * t * t * p2.x + t * t * t * p3.x,
        y = u * u * u * p0.y + 3 * u * u * t * p1.y + 3 * u * t * t * p2.y + t * t * t * p3.y
    )
}

private enum class MapDragMode { NODE_DRAG, EDGE_CREATE, PAN, IGNORED }

@Composable
fun MapNodeCard(
    item: CanvasItem,
    name: String,
    imageFull: Boolean,
    alwaysFullRes: Boolean,
    isHd: Boolean,
    popNonce: Int = 0,
    onNoteClick: (CanvasItem) -> Unit,
    modifier: Modifier = Modifier
) {
    // Efek pop (ADR-024): saat node diketuk, kartu mengembang ~1,12x lalu
    // kembali — animasi visual saja (spring ~300ms); posisi grid, garis
    // edge, port, dan hit-test tidak berubah.
    val popScale = remember { Animatable(1f) }
    LaunchedEffect(popNonce) {
        if (popNonce > 0) {
            popScale.animateTo(
                1.12f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
            )
            popScale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }
    // The ports sit OUTSIDE the Card (half past its left/right edge) so they
    // are not clipped by the Card's rounded shape. They are centered on the
    // thumbnail (tengah thumbnail = setengah mapThumbHeightDp, minus half
    // the 12dp port) — thumbnail ikut rasio media (R3).
    // Below the card (fase 4, K6): the note bubble (only when the item has a
    // note) and the circular + button, which both open the note dialog. The
    // below-card content is part of the node visual but NOT part of the
    // node drag hit area (see controlsAt) — a drag starting there must not
    // move the node.
    Box(
        modifier = modifier
            .width(180.dp)
            .graphicsLayer {
                scaleX = popScale.value
                scaleY = popScale.value
                transformOrigin = TransformOrigin.Center
            }
            .testTag("map_node_${item.id}")
    ) {
        Column {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(mapThumbHeightDp(item, imageFull))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                // HD node Map (2026-11-19): gambar asli bila
                                // "Gambar selalu HD" nyala ATAU node ini
                                // yang terakhir diketuk (single HD seperti
                                // Board — ketuk node = HD, ketuk lagi =
                                // kembali thumbnail).
                                .data(if (alwaysFullRes || isHd) item.fullPath else item.thumbPath)
                                .crossfade(true)
                                .build(),
                            contentDescription = name,
                            // Utuh (Fit): kotak menyesuaikan rasio media
                            // (R3) — seluruh gambar kelihatan, tanpa potong
                            // dan tanpa mengecil. Mati (Crop): mengisi
                            // kotak 120dp. Opsi di Settings (mapImageFull,
                            // default utuh).
                            contentScale = if (imageFull) ContentScale.Fit else ContentScale.Crop,
                            colorFilter = if (item.isGrayscale) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        )
                    }
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = name,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (item.note.isNotBlank()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = "Has note",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = "IMAGE",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(noteGap))
            if (item.note.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(noteBubbleHeight)
                        .clickable { onNoteClick(item) }
                        .testTag("map_note_bubble_${item.id}")
                ) {
                    Text(
                        text = item.note,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
                Spacer(modifier = Modifier.height(noteGap))
            }
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(noteButtonSize)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { onNoteClick(item) }
                        .testTag("map_note_add_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add note",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        // Left port — anchor for edge creation (fase 3); visual only here,
        // the gesture is handled by the MapView pointerInput.
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (-6).dp, y = mapThumbHeightDp(item, imageFull) / 2 - 6.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                .testTag("map_port_left_${item.id}")
        )
        // Right port — anchor for edge creation (fase 3); visual only here.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 6.dp, y = mapThumbHeightDp(item, imageFull) / 2 - 6.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                .testTag("map_port_right_${item.id}")
        )
    }
}

// Isi kartu todo (R1, K11) — dipakai Board (TodoCardView) dan Map
// (TodoNodeCard) supaya keduanya tampil sama persis ("Seperti board"):
// judul tebal 1 baris + garis pemisah + baris-baris (centang + teks) +
// tombol + di tengah di bawah daftar. Ketuk judul → ubah judul; ketuk
// baris → centang/batal centang; long-press baris → ubah baris; + →
// tambah baris. Ketuk anak (judul/baris/centang/+) ditangani anak dulu —
// gesture geser kartu di parent tidak lagi mundur saat sentuhan
// dikonsumsi anak (ADR-026): geser bisa mulai dari mana saja. Semua
// baris punya tinggi tetap, jadi tinggi kartu =
// todoCardHeightDp(jumlah baris) — lihat ukuran-ukuran di atas.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TodoListContent(
    todo: Todo,
    items: List<TodoItem>,
    onTitleClick: (Todo) -> Unit,
    onRowClick: (TodoItem) -> Unit,
    onToggleItem: (TodoItem) -> Unit,
    onAddClick: (Todo) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(todoCardPadding)) {
        Text(
            text = if (todo.title.isBlank()) "Todo kosong" else todo.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (todo.title.isBlank()) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .height(todoTitleHeight)
                .clickable { onTitleClick(todo) }
        )
        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        items.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(todoRowHeight)
                    // Ketuk baris = centang/batal centang (selebar baris,
                    // ADR-027); long-press baris = ubah baris (dialog yang
                    // sama seperti sebelumnya, hapus baris di dalamnya).
                    .combinedClickable(
                        onClick = { onToggleItem(item) },
                        onLongClick = { onRowClick(item) }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { onToggleItem(item) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (item.done) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = if (item.done) "Tandai belum selesai" else "Tandai selesai",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = if (item.text.isBlank()) "Baris kosong" else item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (item.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    color = MaterialTheme.colorScheme.onSurface.copy(
                        alpha = if (item.done || item.text.isBlank()) 0.5f else 1f
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(todoAddRowHeight),
            // Tombol + di tengah (2026-11-19 — dulu rata kanan, K11;
            // user minta tengah, sejajar baris-baris di atasnya).
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(todoAddRowHeight)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable { onAddClick(todo) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Tambah baris todo",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// Skala layout node Map (S3, ADR-030): isi diukur pada ukuran asalnya,
// lalu dilaporkan sebesar scale kali dan digambar diskala dari
// kiri-atas — jadi kotak layout, port, dan hit-test geometri
// (buildNodes) semuanya sepakat pada ukuran berskala, tanpa mengubah
// isi kartu (font/padding tetap, ikut membesar visual).
private fun Modifier.scaledLayout(scale: Float): Modifier =
    if (scale == 1f) this else layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(
            (placeable.width * scale).roundToInt(),
            (placeable.height * scale).roundToInt()
        ) {
            placeable.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }

// Todo node di Map (T5, K7; R1, K11): tampil seperti kartu todo di Board
// (TodoListContent di atas), lebar node Map 180dp, tinggi ikut jumlah
// baris, plus port di kiri/kanan setinggi tengah judul — jadi bisa jadi
// ujung edge (dot-to-dot). Ketuk judul → ubah judul; ketuk teks baris →
// ubah baris; centang → toggle baris; + → tambah baris. Dialog-dialognya
// hidup di MapView (di atas), seperti dialog note. Ketuk kartu sendiri
// tidak membuka apa-apa; drag kartu menggeser node (loop NODE_DRAG);
// tidak ada menu long-press di Map.
@Composable
fun TodoNodeCard(
    todo: Todo,
    items: List<TodoItem>,
    onTitleClick: (Todo) -> Unit,
    onRowClick: (TodoItem) -> Unit,
    onToggleItem: (TodoItem) -> Unit,
    onAddClick: (Todo) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .testTag("map_todo_node_${todo.id}")
    ) {
        // Kartu + port diskala SEBAGAI SATU kelompok (S3, ADR-030):
        // port di dalam kelompok yang sama selalu persis di tepi kartu
        // pada ukuran berapa pun. Port di luar kelompok menempel ke
        // kotak layout induk, yang ukurannya bisa mentok batas layar
        // saat node besar — port jadi masuk ke dalam kartu dan tidak
        // simetris (laporan user 2026-12-18).
        Box(
            modifier = Modifier
                .scaledLayout(todo.scale)
                .width(180.dp)
        ) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                TodoListContent(
                    todo = todo,
                    items = items,
                    onTitleClick = onTitleClick,
                    onRowClick = onRowClick,
                    onToggleItem = onToggleItem,
                    onAddClick = onAddClick
                )
            }
            // Port kiri/kanan setinggi tengah judul (padding 10dp +
            // setengah judul 24dp = 22dp dari atas kartu, minus
            // setengah port 12dp; semuanya ikut terkali scale karena
            // di dalam kelompok yang diskala).
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-6).dp, y = 16.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    .testTag("map_todo_port_left_${todo.id}")
            )
            // Right port — anchor for edge creation (fase 3); visual only here.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = 16.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    .testTag("map_todo_port_right_${todo.id}")
            )
        }
    }
}

// Node text box di Map (langkah 7, X5; K5): kotak label yang SAMA seperti
// Board — container membulat primaryContainer, lebar mengikuti teks
// (maks textBoxMaxWidth lalu wrap), teks tengah bodyMedium, kosong →
// "Teks kosong" pudar. Port 12dp di tepi kiri/kanan setinggi tengah
// kotak. Ukuran kotak diukur di MapView (textBoxSizePx) dengan konstanta
// yang sama, jadi port geometri persis di tepi kotak ini. Ketuk node =
// dialog ubah teks dan drag = geser node, keduanya ditangani loop
// gesture MapView (tidak ada anak yang bisa diketuk di sini); hapus
// hanya dari Board.
@Composable
fun TextBoxNodeCard(
    textBox: TextBox,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .testTag("map_text_box_node_${textBox.id}")
    ) {
        // Kotak + port diskala sebagai satu kelompok, sama seperti
        // TodoNodeCard (port selalu persis di tepi kotak).
        Box(
            modifier = Modifier.scaledLayout(textBox.scale)
        ) {
          Box(
            modifier = Modifier
                .widthIn(max = textBoxMaxWidth)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(horizontal = textBoxPaddingH, vertical = textBoxPaddingV)
          ) {
            if (textBox.text.isEmpty()) {
                Text(
                    text = "Teks kosong",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            } else {
                Text(
                    text = textBox.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
          // Port kiri/kanan setinggi tengah kotak (tengah port persis
          // di tepi kotak: geser setengah ukuran port 12dp ke luar;
          // ikut terkali scale karena di dalam kelompok yang diskala).
          Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = (-6).dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                .testTag("map_text_box_port_left_${textBox.id}")
          )
          Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 6.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                .testTag("map_text_box_port_right_${textBox.id}")
          )
        }
    }
}
