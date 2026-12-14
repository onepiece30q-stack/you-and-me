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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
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

/**
 * Authentic Tanggle.io-style Jigsaw Puzzle:
 * - Interlocking jigsaw tabs & blanks (no number hints)
 * - Scattered pieces around the dark board frame
 * - Drag-and-drop with magnetic snap onto target slot
 * - Live Players Scoreboard HUD (pieces placed & percentage) + Winner Banner!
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

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val raw = BitmapFactory.decodeStream(stream)
                    if (raw != null) {
                        val scaled = Bitmap.createScaledBitmap(raw, 480, 480, true)
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        onUpdatePuzzle(
                            PuzzleSessionState(
                                imagePresetIndex = -1,
                                customImageBase64 = b64,
                                gridSize = puzzleState.gridSize,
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

    val gridSize = puzzleState.gridSize.coerceIn(3, 5)
    val totalPieces = gridSize * gridSize
    val solvedSet = puzzleState.solvedIndices.toSet()
    val isCompleted = solvedSet.size >= totalPieces

    val cleanMyName = myName.ifBlank { "You" }
    val cleanPartnerName = partnerName.ifBlank { "Partner" }
    val myCount = puzzleState.playerScores[cleanMyName] ?: 0
    val partnerCount = puzzleState.playerScores[cleanPartnerName] ?: 0
    val myPct = if (totalPieces > 0) (myCount * 100) / totalPieces else 0
    val partnerPct = if (totalPieces > 0) (partnerCount * 100) / totalPieces else 0
    val totalPct = if (totalPieces > 0) (solvedSet.size * 100) / totalPieces else 0

    // Deterministic interlocking tab directions (+1 = out tab, -1 = in blank, 0 = flat border)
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
                val boardSize = minOf(arenaSize.width * 0.72f, arenaSize.height * 0.54f)
                val boardTop = 86f
                val trayTop = boardTop + boardSize + 24f
                val cellSize = boardSize / gridSize
                val maxX = (arenaSize.width - cellSize - 16f).coerceAtLeast(24f)
                val maxY = (arenaSize.height - cellSize - 16f).coerceAtLeast(trayTop + 20f)
                for (i in 0 until totalPieces) {
                    put(
                        i,
                        Offset(
                            x = 16f + rng.nextFloat() * (maxX - 16f).coerceAtLeast(1f),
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
        // Top Tanggle-Style Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NavySurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(3 to "3×3", 4 to "4×4", 5 to "5×5").forEach { (sz, label) ->
                    FilterChip(
                        selected = gridSize == sz,
                        onClick = {
                            onUpdatePuzzle(
                                PuzzleSessionState(
                                    imagePresetIndex = puzzleState.imagePresetIndex,
                                    customImageBase64 = puzzleState.customImageBase64,
                                    gridSize = sz,
                                    solvedIndices = emptyList(),
                                    pieceContributors = emptyMap(),
                                    playerScores = emptyMap(),
                                    lastMovedBy = cleanMyName
                                )
                            )
                        },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showReferencePreview = !showReferencePreview },
                    modifier = Modifier.size(34.dp).background(NavySurfaceElevated, RoundedCornerShape(10.dp))
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = "Peek Image", tint = AccentPink, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier.size(34.dp).background(AccentPink, RoundedCornerShape(10.dp))
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Custom Photo", tint = NavyBackground, modifier = Modifier.size(18.dp))
                }
                TextButton(
                    onClick = {
                        val nextPreset = ((puzzleState.imagePresetIndex + 1) % 3)
                        onUpdatePuzzle(
                            PuzzleSessionState(
                                imagePresetIndex = nextPreset,
                                customImageBase64 = "",
                                gridSize = gridSize,
                                solvedIndices = emptyList(),
                                pieceContributors = emptyMap(),
                                playerScores = emptyMap(),
                                lastMovedBy = cleanMyName
                            )
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text("Next 🎨", color = SecondaryPink, fontSize = 12.sp)
                }
            }
        }

        // Interactive Tanggle Playfield Arena
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { arenaSize = it }
                .pointerInput(gridSize, solvedSet, arenaSize) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            if (arenaSize.width == 0) return@detectDragGestures
                            val boardSize = minOf(arenaSize.width * 0.72f, arenaSize.height * 0.54f)
                            val cellSize = boardSize / gridSize
                            // Pick topmost unsolved piece under finger
                            val hit = (totalPieces - 1 downTo 0).firstOrNull { idx ->
                                if (idx in solvedSet) return@firstOrNull false
                                val pos = piecePositions[idx] ?: return@firstOrNull false
                                startOffset.x in (pos.x - 14f)..(pos.x + cellSize + 14f) &&
                                    startOffset.y in (pos.y - 14f)..(pos.y + cellSize + 14f)
                            }
                            draggingPiece = hit
                        },
                        onDrag = { change, dragAmount ->
                            val idx = draggingPiece ?: return@detectDragGestures
                            change.consume()
                            val current = piecePositions[idx] ?: return@detectDragGestures
                            val boardSize = minOf(arenaSize.width * 0.72f, arenaSize.height * 0.54f)
                            val cellSize = boardSize / gridSize
                            piecePositions[idx] = Offset(
                                x = (current.x + dragAmount.x).coerceIn(0f, (arenaSize.width - cellSize).coerceAtLeast(0f)),
                                y = (current.y + dragAmount.y).coerceIn(0f, (arenaSize.height - cellSize).coerceAtLeast(0f))
                            )
                        },
                        onDragEnd = {
                            val idx = draggingPiece ?: return@detectDragGestures
                            draggingPiece = null
                            val pos = piecePositions[idx] ?: return@detectDragGestures
                            val boardSize = minOf(arenaSize.width * 0.72f, arenaSize.height * 0.54f)
                            val boardLeft = (arenaSize.width - boardSize) / 2f
                            val boardTop = 86f
                            val cellSize = boardSize / gridSize
                            val row = idx / gridSize
                            val col = idx % gridSize
                            val targetX = boardLeft + col * cellSize
                            val targetY = boardTop + row * cellSize

                            val dist = kotlin.math.hypot(pos.x - targetX, pos.y - targetY)
                            if (dist <= cellSize * 0.45f) {
                                // Magnetic snap into place & credit player!
                                val newSolved = (solvedSet + idx).toList()
                                val updatedScores = puzzleState.playerScores.toMutableMap().apply {
                                    this[cleanMyName] = (this[cleanMyName] ?: 0) + 1
                                }
                                val updatedContributors = puzzleState.pieceContributors.toMutableMap().apply {
                                    this[idx.toString()] = cleanMyName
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
                        },
                        onDragCancel = { draggingPiece = null }
                    )
                }
        ) {
            if (arenaSize.width > 0 && arenaSize.height > 0) {
                val boardSize = minOf(arenaSize.width * 0.72f, arenaSize.height * 0.54f)
                val boardLeft = (arenaSize.width - boardSize) / 2f
                val boardTop = 86f
                val cellSize = boardSize / gridSize

                Canvas(modifier = Modifier.fillMaxSize()) {
                    // 1. Dark Tanggle Board Frame
                    drawRect(
                        color = Color(0xFF171A29),
                        topLeft = Offset(boardLeft, boardTop),
                        size = androidx.compose.ui.geometry.Size(boardSize, boardSize)
                    )
                    drawRect(
                        color = AccentPink.copy(alpha = 0.45f),
                        topLeft = Offset(boardLeft, boardTop),
                        size = androidx.compose.ui.geometry.Size(boardSize, boardSize),
                        style = Stroke(width = 3f)
                    )

                    // Optional Peek Ghost Reference
                    if (showReferencePreview) {
                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(boardLeft.toInt(), boardTop.toInt()),
                            dstSize = IntSize(boardSize.toInt(), boardSize.toInt()),
                            alpha = 0.35f
                        )
                    }

                    // 2. Draw Snapped Interlocking Pieces on Board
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
                            isDragging = false
                        )
                    }

                    // 3. Draw Scattered Unsolved Interlocking Pieces (dragging piece on top)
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
                            isDragging = idx == draggingPiece
                        )
                    }
                }
            }

            // Top-Right Tanggle Live Players Scoreboard HUD
            Surface(
                color = Color(0xFF141726).copy(alpha = 0.86f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(
                        text = "Players",
                        color = SecondaryPink,
                        fontSize = 11.sp,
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

            // Winner & Progress Celebration Overlay when Completed!
            if (isCompleted) {
                val winnerTitle = when {
                    myCount > partnerCount -> "🏆 $cleanMyName Won! ($myCount vs $partnerCount)"
                    partnerCount > myCount -> "🏆 $cleanPartnerName Won! ($partnerCount vs $myCount)"
                    else -> "🤝 Tie Game! ($myCount each)"
                }
                Surface(
                    color = NavySurface.copy(alpha = 0.94f),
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
                        Icon(
                            Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = AnniversaryGold,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Puzzle Completed! 🎉",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = winnerTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = AnniversaryGold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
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
    isDragging: Boolean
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
        color = if (isDragging) AnniversaryGold else Color.White.copy(alpha = 0.55f),
        style = Stroke(width = if (isDragging) 4f else 1.8f)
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
        // Top edge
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
        // Right edge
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
        // Bottom edge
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
        // Left edge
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
    val size = 480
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
    canvas.drawCircle(size * 0.28f, size * 0.30f, 75f, circlePaint)
    canvas.drawCircle(size * 0.74f, size * 0.72f, 95f, circlePaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 48f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    canvas.drawText("you & me ❤️", size / 2f, size * 0.48f, textPaint)
    textPaint.textSize = 28f
    canvas.drawText("Forever Together ✨", size / 2f, size * 0.60f, textPaint)
    return bmp
}