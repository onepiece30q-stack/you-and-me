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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youandme.app.model.PuzzleSessionState
import com.youandme.app.ui.theme.AccentPink
import com.youandme.app.ui.theme.NavyBackground
import com.youandme.app.ui.theme.NavySurface
import com.youandme.app.ui.theme.NavySurfaceElevated
import com.youandme.app.ui.theme.SecondaryPink
import com.youandme.app.ui.theme.TextSecondary
import java.io.ByteArrayOutputStream
import java.util.Random

/**
 * Real-time collaborative jigsaw puzzle screen inspired by Tanggle.io.
 * Supports custom gallery photo uploads, preset romantic artwork, and 3x3 / 4x4 / 5x5 grids.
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
                        val scaled = Bitmap.createScaledBitmap(raw, 420, 420, true)
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 65, out)
                        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        onUpdatePuzzle(
                            PuzzleSessionState(
                                imagePresetIndex = -1,
                                customImageBase64 = b64,
                                gridSize = puzzleState.gridSize,
                                solvedIndices = emptyList(),
                                selectedPieceIndex = -1,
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

    val gridSize = puzzleState.gridSize.coerceIn(3, 5)
    val totalPieces = gridSize * gridSize
    val solvedSet = puzzleState.solvedIndices.toSet()
    val progress = solvedSet.size.toFloat() / totalPieces.toFloat()
    val animatedProgress by animateFloatAsState(targetValue = progress, label = "puzzleProgress")

    val unsolvedPieces = remember(totalPieces, puzzleState.solvedIndices) {
        (0 until totalPieces).filterNot { it in solvedSet }.shuffled(Random(42L))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyBackground)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = NavySurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tanggle Co-op Puzzle 🧩",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 18.sp
                        )
                        Text(
                            text = if (puzzleState.lastMovedBy.isNotBlank()) {
                                "Last piece placed by ${puzzleState.lastMovedBy} ✨"
                            } else {
                                "Solve together with ${partnerName.ifBlank { "your partner" }} ❤️"
                            },
                            fontSize = 12.sp,
                            color = SecondaryPink
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { showReferencePreview = !showReferencePreview },
                            modifier = Modifier
                                .size(36.dp)
                                .background(NavySurfaceElevated, RoundedCornerShape(10.dp))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = "Peek Photo",
                                tint = AccentPink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { imagePicker.launch("image/*") },
                            modifier = Modifier
                                .size(36.dp)
                                .background(AccentPink, RoundedCornerShape(10.dp))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Upload Photo",
                                tint = NavyBackground,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(3 to "3×3", 4 to "4×4", 5 to "5×5").forEach { (size, label) ->
                            FilterChip(
                                selected = gridSize == size,
                                onClick = {
                                    onUpdatePuzzle(
                                        puzzleState.copy(
                                            gridSize = size,
                                            solvedIndices = emptyList(),
                                            selectedPieceIndex = -1,
                                            lastMovedBy = myName
                                        )
                                    )
                                },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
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
                                    selectedPieceIndex = -1,
                                    lastMovedBy = myName
                                )
                            )
                        }
                    ) {
                        Text("Next Art 🎨", color = SecondaryPink, fontSize = 12.sp)
                    }
                }

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = AccentPink,
                    trackColor = NavySurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(NavySurface)
                .border(2.dp, AccentPink.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            val imageBitmap = remember(puzzleBitmap) { puzzleBitmap.asImageBitmap() }

            if (showReferencePreview || solvedSet.size == totalPieces) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawImage(
                        image = imageBitmap,
                        dstSize = IntSize(size.width.toInt(), size.height.toInt())
                    )
                }
                if (solvedSet.size == totalPieces) {
                    Surface(
                        color = NavyBackground.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("🎉❤️🧩", fontSize = 36.sp)
                            Text(
                                text = "Puzzle Completed Together!",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = androidx.compose.ui.graphics.Color.White
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    onUpdatePuzzle(
                                        puzzleState.copy(
                                            solvedIndices = emptyList(),
                                            selectedPieceIndex = -1
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                            ) {
                                Text("Play Again", color = NavyBackground, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    for (row in 0 until gridSize) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            for (col in 0 until gridSize) {
                                val cellIndex = row * gridSize + col
                                val isSolved = cellIndex in solvedSet
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .border(0.5.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f))
                                        .clickable {
                                            val chosen = puzzleState.selectedPieceIndex
                                            if (chosen == cellIndex) {
                                                onUpdatePuzzle(
                                                    puzzleState.copy(
                                                        solvedIndices = (solvedSet + cellIndex).toList(),
                                                        selectedPieceIndex = -1,
                                                        lastMovedBy = myName
                                                    )
                                                )
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSolved) {
                                        PuzzleTileCanvas(
                                            imageBitmap = imageBitmap,
                                            tileIndex = cellIndex,
                                            gridSize = gridSize,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = "#${cellIndex + 1}",
                                            fontSize = 11.sp,
                                            color = TextSecondary.copy(alpha = 0.45f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = if (puzzleState.selectedPieceIndex >= 0) {
                "Selected Piece #${puzzleState.selectedPieceIndex + 1} — Tap slot #${puzzleState.selectedPieceIndex + 1} on the board!"
            } else {
                "Tap a puzzle piece below, then tap its slot on the board:"
            },
            fontSize = 12.sp,
            color = if (puzzleState.selectedPieceIndex >= 0) AccentPink else TextSecondary
        )

        val trayImageBitmap = remember(puzzleBitmap) { puzzleBitmap.asImageBitmap() }
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(unsolvedPieces.size) { idx ->
                val pieceIndex = unsolvedPieces[idx]
                val isSelected = puzzleState.selectedPieceIndex == pieceIndex
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) AccentPink else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            onUpdatePuzzle(
                                puzzleState.copy(
                                    selectedPieceIndex = if (isSelected) -1 else pieceIndex,
                                    lastMovedBy = myName
                                )
                            )
                        }
                ) {
                    PuzzleTileCanvas(
                        imageBitmap = trayImageBitmap,
                        tileIndex = pieceIndex,
                        gridSize = gridSize,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(bottomEnd = 6.dp)
                    ) {
                        Text(
                            text = "${pieceIndex + 1}",
                            color = androidx.compose.ui.graphics.Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PuzzleTileCanvas(
    imageBitmap: ImageBitmap,
    tileIndex: Int,
    gridSize: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val row = tileIndex / gridSize
        val col = tileIndex % gridSize
        val srcW = imageBitmap.width / gridSize
        val srcH = imageBitmap.height / gridSize
        drawImage(
            image = imageBitmap,
            srcOffset = IntOffset(col * srcW, row * srcH),
            srcSize = IntSize(srcW, srcH),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt())
        )
    }
}

private fun createRomanticPresetBitmap(preset: Int): Bitmap {
    val size = 420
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
            0f,
            0f,
            size.toFloat(),
            size.toFloat(),
            colors[0],
            colors[1],
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 44f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    canvas.drawText("you & me ❤️", size / 2f, size * 0.45f, textPaint)
    textPaint.textSize = 28f
    canvas.drawText("Est. 26 • 08 ✨", size / 2f, size * 0.58f, textPaint)
    return bmp
}