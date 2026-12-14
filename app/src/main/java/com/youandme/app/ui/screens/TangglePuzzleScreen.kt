package com.youandme.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youandme.app.model.PuzzleSessionState
import com.youandme.app.ui.theme.*
import java.io.ByteArrayOutputStream
import java.util.Random
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Tanggle.io-style Jigsaw Puzzle with:
 * - Custom Piece Count (50 to 200 pieces: 7x7 up to 14x14)
 * - Two-Finger Pinch-to-Zoom (0.6x to 3.5x) & Pan Camera + Zoom Buttons
 * - Single-Finger Drag & Drop with Magnetic Snap
 * - Live Players Scoreboard & Winner Celebration
 */
@Composable
fun TangglePuzzleScreen(
    puzzleState: PuzzleSessionState,
    myName: String,
    partnerName: String,
    onUpdatePuzzle: (PuzzleSessionState) -> Unit
) {
    val context = LocalContext.current
    var showReferencePreview by remember { mutableStateOf(false) }
    var showPieceCountDialog by remember { mutableStateOf(false) }

    // Camera Zoom & Pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val raw = BitmapFactory.decodeStream(stream)
                    if (raw != null) {
                        val scaled = Bitmap.createScaledBitmap(raw, 560, 560, true)
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 74, out)
                        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        onUpdatePuzzle(
                            PuzzleSessionState(
                                imagePresetIndex = -1,
                                customImageBase64 = b64,
                                gridSize = puzzleState.gridSize.coerceIn(7, 14),
                                solvedIndices = emptyList(),
                                pieceContributors = emptyMap(),
                                playerScores = emptyMap(),
                                lastMovedBy = myName
                            )
                        )
                    }
                }
            }
        }
    }

    val puzzleBitmap = remember(puzzleState.imagePresetIndex, puzzleState.customImageBase64) {
        if (puzzleState.customImageBase64.isNotBlank()) {
            runCatching {
                val bytes = Base64.decode(puzzleState.customImageBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull() ?: createRomanticPresetBitmap(0)
        } else {
            createRomanticPresetBitmap(puzzleState.imagePresetIndex.coerceAtLeast(0))
        }
    }
    val imageBitmap = remember(puzzleBitmap) { puzzleBitmap.asImageBitmap() }

    // Clamp gridSize between 7x7 (~50 pieces) and 14x14 (~200 pieces)
    val gridSize = puzzleState.gridSize.coerceIn(7, 14)
    val totalPieces = gridSize * gridSize
    val solvedSet = remember(puzzleState.solvedIndices) { puzzleState.solvedIndices.toSet() }
    val isCompleted = solvedSet.size >= totalPieces

    val cleanMyName = myName.ifBlank { "You" }
    val cleanPartnerName = partnerName.ifBlank { "Partner" }
    val myCount = puzzleState.playerScores[cleanMyName] ?: 0
    val partnerCount = puzzleState.playerScores[cleanPartnerName] ?: 0
    val myPct = if (totalPieces > 0) (myCount * 100) / totalPieces else 0
    val partnerPct = if (totalPieces > 0) (partnerCount * 100) / totalPieces else 0
    val totalPct = if (totalPieces > 0) (solvedSet.size * 100) / totalPieces else 0

    // Deterministic interlocking tabs (+1) and blanks (-1)
    val horizontalEdges = remember(gridSize) {
        val rng = Random(2608L + gridSize)
        Array(gridSize + 1) { r ->
            IntArray(gridSize) { _ ->
                if (r == 0 || r == gridSize) 0 else if (rng.nextBoolean()) 1 else -1
            }
        }
    }
    val verticalEdges = remember(gridSize) {
        val rng = Random(8062L + gridSize)
        Array(gridSize) { _ ->
            IntArray(gridSize + 1) { c ->
                if (c == 0 || c == gridSize) 0 else if (rng.nextBoolean()) 1 else -1
            }
        }
    }

    var arenaSize by remember { mutableStateOf(IntSize.Zero) }
    val piecePositions = remember(gridSize, arenaSize) {
        mutableStateMapOf<Int, Offset>().apply {
            if (arenaSize.width > 0 && arenaSize.height > 0) {
                val rng = Random(999L + gridSize)
                val boardSize = minOf(arenaSize.width * 0.78f, arenaSize.height * 0.56f)
                val boardTop = 82f
                val trayTop = boardTop + boardSize + 18f
                val cellSize = boardSize / gridSize
                val maxX = (arenaSize.width - cellSize - 12f).coerceAtLeast(24f)
                val maxY = (arenaSize.height - cellSize - 12f).coerceAtLeast(trayTop + 24f)
                for (i in 0 until totalPieces) {
                    put(
                        i,
                        Offset(
                            x = 12f + rng.nextFloat() * (maxX - 12f).coerceAtLeast(1f),
                            y = trayTop + rng.nextFloat() * (maxY - trayTop).coerceAtLeast(1f)
                        )
                    )
                }
            }
        }
    }
    var draggingPiece by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E101A))
    ) {
        // Top Toolbar: Custom Piece Count (50-200) + Zoom Controls + Image Picker
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NavySurface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { showPieceCountDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = NavySurfaceElevated),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = AccentPink, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("$totalPieces Pcs (${gridSize}×${gridSize})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        zoomScale = (zoomScale - 0.35f).coerceIn(0.6f, 3.5f)
                    },
                    modifier = Modifier.size(32.dp).background(NavySurfaceElevated, RoundedCornerShape(8.dp))
                ) {
                    Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom Out", tint = Color.White, modifier = Modifier.size(17.dp))
                }
                Text(
                    text = "${(zoomScale * 100).roundToInt()}%",
                    color = SecondaryPink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = {
                        zoomScale = (zoomScale + 0.35f).coerceIn(0.6f, 3.5f)
                    },
                    modifier = Modifier.size(32.dp).background(NavySurfaceElevated, RoundedCornerShape(8.dp))
                ) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom In", tint = Color.White, modifier = Modifier.size(17.dp))
                }
                if (zoomScale != 1f || panOffset != Offset.Zero) {
                    IconButton(
                        onClick = {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        },
                        modifier = Modifier.size(32.dp).background(NavySurfaceElevated, RoundedCornerShape(8.dp))
                    ) {
                        Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Reset View", tint = AnniversaryGold, modifier = Modifier.size(17.dp))
                    }
                }
                IconButton(
                    onClick = { showReferencePreview = !showReferencePreview },
                    modifier = Modifier.size(32.dp).background(NavySurfaceElevated, RoundedCornerShape(8.dp))
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = "Peek Image", tint = AccentPink, modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier.size(32.dp).background(AccentPink, RoundedCornerShape(8.dp))
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Pick Photo", tint = NavyBackground, modifier = Modifier.size(17.dp))
                }
            }
        }

        // Interactive Tanggle Arena with Multi-Touch Zoom/Pan & Piece Dragging
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { arenaSize = it }
                .pointerInput(gridSize, solvedSet, arenaSize) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        if (arenaSize.width == 0) return@awaitEachGesture

                        val boardSize = minOf(arenaSize.width * 0.78f, arenaSize.height * 0.56f)
                        val cellSize = boardSize / gridSize

                        // Convert screen touch point into world canvas coordinates
                        fun screenToWorld(screenPt: Offset): Offset {
                            return (screenPt - panOffset) / zoomScale
                        }

                        val worldStart = screenToWorld(firstDown.position)
                        val hitPiece = (totalPieces - 1 downTo 0).firstOrNull { idx ->
                            if (idx in solvedSet) return@firstOrNull false
                            val pos = piecePositions[idx] ?: return@firstOrNull false
                            val pad = (cellSize * 0.25f).coerceAtLeast(10f)
                            worldStart.x in (pos.x - pad)..(pos.x + cellSize + pad) &&
                                worldStart.y in (pos.y - pad)..(pos.y + cellSize + pad)
                        }

                        var activePiece: Int? = hitPiece
                        draggingPiece = activePiece

                        do {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.count { it.pressed }

                            if (activePointers >= 2) {
                                // Two-finger Pinch-to-Zoom & Camera Pan
                                activePiece = null
                                draggingPiece = null
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val oldZoom = zoomScale
                                val newZoom = (oldZoom * zoomChange).coerceIn(0.6f, 3.5f)
                                val centroid = event.changes.filter { it.pressed }
                                    .map { it.position }
                                    .reduce { a, b -> a + b } / activePointers.toFloat()

                                panOffset = centroid - (centroid - panOffset) * (newZoom / oldZoom) + panChange
                                zoomScale = newZoom
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (activePointers == 1) {
                                val change = event.changes.first()
                                if (change.positionChanged()) {
                                    val deltaScreen = change.position - change.previousPosition
                                    val idx = activePiece
                                    if (idx != null) {
                                        val current = piecePositions[idx]
                                        if (current != null) {
                                            piecePositions[idx] = current + (deltaScreen / zoomScale)
                                        }
                                    } else {
                                        // Drag empty canvas background to pan around zoomed board
                                        panOffset += deltaScreen
                                    }
                                    change.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        // Finger lifted: Check magnetic snap for dragged piece
                        val droppedIdx = activePiece
                        draggingPiece = null
                        if (droppedIdx != null) {
                            val pos = piecePositions[droppedIdx]
                            if (pos != null) {
                                val boardLeft = (arenaSize.width - boardSize) / 2f
                                val boardTop = 82f
                                val row = droppedIdx / gridSize
                                val col = droppedIdx % gridSize
                                val targetX = boardLeft + col * cellSize
                                val targetY = boardTop + row * cellSize
                                val dist = hypot(pos.x - targetX, pos.y - targetY)

                                if (dist <= (cellSize * 0.52f).coerceAtLeast(18f)) {
                                    val newSolved = (solvedSet + droppedIdx).toList()
                                    val updatedScores = puzzleState.playerScores.toMutableMap().apply {
                                        this[cleanMyName] = (this[cleanMyName] ?: 0) + 1
                                    }
                                    val updatedContributors = puzzleState.pieceContributors.toMutableMap().apply {
                                        this[droppedIdx.toString()] = cleanMyName
                                    }
                                    onUpdatePuzzle(
                                        puzzleState.copy(
                                            solvedIndices = newSolved,
                                            playerScores = updatedScores,
                                            pieceContributors = updatedContributors,
                                            lastMovedBy = cleanMyName
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
        ) {
            if (arenaSize.width > 0 && arenaSize.height > 0) {
                val boardSize = minOf(arenaSize.width * 0.78f, arenaSize.height * 0.56f)
                val boardLeft = (arenaSize.width - boardSize) / 2f
                val boardTop = 82f
                val cellSize = boardSize / gridSize

                Canvas(modifier = Modifier.fillMaxSize()) {
                    withTransform({
                        translate(left = panOffset.x, top = panOffset.y)
                        scale(scaleX = zoomScale, scaleY = zoomScale, pivot = Offset.Zero)
                    }) {
                        // 1. Dark Board Frame
                        drawRect(
                            color = Color(0xFF171A29),
                            topLeft = Offset(boardLeft, boardTop),
                            size = androidx.compose.ui.geometry.Size(boardSize, boardSize)
                        )
                        drawRect(
                            color = AccentPink.copy(alpha = 0.5f),
                            topLeft = Offset(boardLeft, boardTop),
                            size = androidx.compose.ui.geometry.Size(boardSize, boardSize),
                            style = Stroke(width = 2.5f / zoomScale)
                        )

                        if (showReferencePreview) {
                            drawImage(
                                image = imageBitmap,
                                dstOffset = IntOffset(boardLeft.toInt(), boardTop.toInt()),
                                dstSize = IntSize(boardSize.toInt(), boardSize.toInt()),
                                alpha = 0.35f
                            )
                        }

                        // 2. Solved Snapped Pieces
                        for (idx in solvedSet) {
                            val r = idx / gridSize
                            val c = idx % gridSize
                            drawJigsawPiece(
                                imageBitmap = imageBitmap,
                                row = r,
                                col = c,
                                gridSize = gridSize,
                                topLeft = Offset(boardLeft + c * cellSize, boardTop + r * cellSize),
                                cellSize = cellSize,
                                topEdge = -horizontalEdges[r][c],
                                rightEdge = verticalEdges[r][c + 1],
                                bottomEdge = horizontalEdges[r + 1][c],
                                leftEdge = -verticalEdges[r][c],
                                isDragging = false,
                                zoomScale = zoomScale
                            )
                        }

                        // 3. Scattered Unsolved Pieces
                        val renderOrder = (0 until totalPieces)
                            .filterNot { it in solvedSet }
                            .sortedBy { if (it == draggingPiece) 1 else 0 }

                        for (idx in renderOrder) {
                            val pos = piecePositions[idx] ?: continue
                            val r = idx / gridSize
                            val c = idx % gridSize
                            drawJigsawPiece(
                                imageBitmap = imageBitmap,
                                row = r,
                                col = c,
                                gridSize = gridSize,
                                topLeft = pos,
                                cellSize = cellSize,
                                topEdge = -horizontalEdges[r][c],
                                rightEdge = verticalEdges[r][c + 1],
                                bottomEdge = horizontalEdges[r + 1][c],
                                leftEdge = -verticalEdges[r][c],
                                isDragging = idx == draggingPiece,
                                zoomScale = zoomScale
                            )
                        }
                    }
                }
            }

            // Live Players Scoreboard HUD
            Surface(
                color = Color(0xFF141726).copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(
                        text = "Players • Pinch to Zoom 🔍",
                        color = SecondaryPink,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$cleanMyName: $myCount ($myPct%)",
                        color = AnniversaryGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$cleanPartnerName: $partnerCount ($partnerPct%)",
                        color = Color(0xFF7DD3FC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Total: ${solvedSet.size} / $totalPieces ($totalPct%)",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 10.sp
                    )
                }
            }

            // Winner Overlay
            if (isCompleted) {
                val winnerTitle = when {
                    myCount > partnerCount -> "🏆 $cleanMyName Won! ($myCount vs $partnerCount)"
                    partnerCount > myCount -> "🏆 $cleanPartnerName Won! ($partnerCount vs $myCount)"
                    else -> "🤝 Tie Game! ($myCount each)"
                }
                Surface(
                    color = NavySurface.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .border(2.dp, AnniversaryGold, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = AnniversaryGold, modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Puzzle Completed! 🎉", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(winnerTitle, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AnniversaryGold)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                                onUpdatePuzzle(
                                    puzzleState.copy(
                                        solvedIndices = emptyList(),
                                        pieceContributors = emptyMap(),
                                        playerScores = emptyMap(),
                                        lastMovedBy = cleanMyName
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                        ) {
                            Text("Play Again 🔄", color = NavyBackground, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Custom Piece Count Dialog (50 to 200 pieces)
    if (showPieceCountDialog) {
        var sliderPieces by remember { mutableFloatStateOf(totalPieces.toFloat().coerceIn(50f, 200f)) }
        val chosenGrid = sqrt(sliderPieces).roundToInt().coerceIn(7, 14)
        val exactPieces = chosenGrid * chosenGrid

        AlertDialog(
            onDismissRequest = { showPieceCountDialog = false },
            containerColor = NavySurface,
            title = { Text("Choose Puzzle Difficulty 🧩") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Select between 50 and 200 interlocking pieces:",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "$exactPieces Pieces (${chosenGrid} × ${chosenGrid})",
                        color = AccentPink,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Slider(
                        value = sliderPieces,
                        onValueChange = { sliderPieces = it },
                        valueRange = 49f..196f,
                        colors = SliderDefaults.colors(
                            thumbColor = AccentPink,
                            activeTrackColor = AccentPink
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf(49 to "49", 100 to "100", 144 to "144", 196 to "196").forEach { (count, label) ->
                            FilterChip(
                                selected = exactPieces == count,
                                onClick = { sliderPieces = count.toFloat() },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPieceCountDialog = false
                        zoomScale = 1f
                        panOffset = Offset.Zero
                        onUpdatePuzzle(
                            PuzzleSessionState(
                                imagePresetIndex = puzzleState.imagePresetIndex,
                                customImageBase64 = puzzleState.customImageBase64,
                                gridSize = chosenGrid,
                                solvedIndices = emptyList(),
                                pieceContributors = emptyMap(),
                                playerScores = emptyMap(),
                                lastMovedBy = cleanMyName
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                ) {
                    Text("Start Puzzle ❤️", color = NavyBackground, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPieceCountDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawJigsawPiece(
    imageBitmap: ImageBitmap,
    row: Int,
    col: Int,
    gridSize: Int,
    topLeft: Offset,
    cellSize: Float,
    topEdge: Int,
    rightEdge: Int,
    bottomEdge: Int,
    leftEdge: Int,
    isDragging: Boolean,
    zoomScale: Float
) {
    val tab = cellSize * 0.20f
    val path = createJigsawPath(topLeft, cellSize, tab, topEdge, rightEdge, bottomEdge, leftEdge)

    clipPath(path) {
        val boardSpan = cellSize * gridSize
        val fullLeft = topLeft.x - col * cellSize
        val fullTop = topLeft.y - row * cellSize
        drawImage(
            image = imageBitmap,
            dstOffset = IntOffset(fullLeft.toInt(), fullTop.toInt()),
            dstSize = IntSize(boardSpan.toInt(), boardSpan.toInt())
        )
    }

    drawPath(
        path = path,
        color = if (isDragging) AnniversaryGold else Color.White.copy(alpha = 0.52f),
        style = Stroke(width = (if (isDragging) 3.5f else 1.3f) / zoomScale)
    )
}

private fun createJigsawPath(
    topLeft: Offset,
    s: Float,
    tab: Float,
    top: Int,
    right: Int,
    bottom: Int,
    left: Int
): Path {
    val x = topLeft.x
    val y = topLeft.y
    return Path().apply {
        moveTo(x, y)
        if (top == 0) {
            lineTo(x + s, y)
        } else {
            val dir = -top.toFloat()
            lineTo(x + s * 0.36f, y)
            cubicTo(
                x + s * 0.32f, y + dir * tab,
                x + s * 0.68f, y + dir * tab,
                x + s * 0.64f, y
            )
            lineTo(x + s, y)
        }
        if (right == 0) {
            lineTo(x + s, y + s)
        } else {
            val dir = right.toFloat()
            lineTo(x + s, y + s * 0.36f)
            cubicTo(
                x + s + dir * tab, y + s * 0.32f,
                x + s + dir * tab, y + s * 0.68f,
                x + s, y + s * 0.64f
            )
            lineTo(x + s, y + s)
        }
        if (bottom == 0) {
            lineTo(x, y + s)
        } else {
            val dir = bottom.toFloat()
            lineTo(x + s * 0.64f, y + s)
            cubicTo(
                x + s * 0.68f, y + s + dir * tab,
                x + s * 0.32f, y + s + dir * tab,
                x + s * 0.36f, y + s
            )
            lineTo(x, y + s)
        }
        if (left == 0) {
            close()
        } else {
            val dir = -left.toFloat()
            lineTo(x, y + s * 0.64f)
            cubicTo(
                x + dir * tab, y + s * 0.68f,
                x + dir * tab, y + s * 0.32f,
                x, y + s * 0.36f
            )
            close()
        }
    }
}

private fun createRomanticPresetBitmap(preset: Int): Bitmap {
    val size = 560
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val colors = when (preset) {
        1 -> intArrayOf(
            android.graphics.Color.parseColor("#FF5E94"),
            android.graphics.Color.parseColor("#6D28D9")
        )
        2 -> intArrayOf(
            android.graphics.Color.parseColor("#F59E0B"),
            android.graphics.Color.parseColor("#DB2777")
        )
        else -> intArrayOf(
            android.graphics.Color.parseColor("#1E1B4B"),
            android.graphics.Color.parseColor("#EC4899")
        )
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, size.toFloat(), size.toFloat(),
            colors[0], colors[1], Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)

    val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(65, 255, 255, 255)
    }
    canvas.drawCircle(size * 0.28f, size * 0.30f, 85f, circlePaint)
    canvas.drawCircle(size * 0.74f, size * 0.72f, 110f, circlePaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 54f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    canvas.drawText("you & me ❤️", size / 2f, size * 0.48f, textPaint)
    textPaint.textSize = 32f
    canvas.drawText("Forever Together ✨", size / 2f, size * 0.60f, textPaint)
    return bmp
}
