package br.com.gestaoculturalpro.gcpshot.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gestaoculturalpro.gcpshot.color.ColorMath
import br.com.gestaoculturalpro.gcpshot.ui.theme.LocalGcpColors
import java.io.File

/**
 * Full-screen interactive Live Color eyedropper with a real-time 9x9 pixel magnifier loupe
 * positioned cleanly above the finger so the sampled pixel is never occluded.
 */
@Composable
fun LiveColorPickerScreen(
    imageFile: File,
    onBack: () -> Unit,
    onColorConfirmed: (String) -> Unit
) {
    val context = LocalContext.current
    val gcp = LocalGcpColors.current
    val bitmap = remember(imageFile.absolutePath) { BitmapFactory.decodeFile(imageFile.absolutePath) }

    if (bitmap == null) {
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Text("Não foi possível abrir a captura para o Live Color.", color = gcp.spec.textPrimary)
        }
        return
    }

    var normX by remember(imageFile.absolutePath) { mutableFloatStateOf(0.5f) }
    var normY by remember(imageFile.absolutePath) { mutableFloatStateOf(0.5f) }
    var activeHex by remember(imageFile.absolutePath) { mutableStateOf("#6D4AFF") }

    fun sampleAt(nx: Float, ny: Float): String {
        val px = (nx * (bitmap.width - 1)).toInt().coerceIn(0, bitmap.width - 1)
        val py = (ny * (bitmap.height - 1)).toInt().coerceIn(0, bitmap.height - 1)
        val argb = bitmap.getPixel(px, py)
        return ColorMath.rgbToHex(AndroidColor.red(argb), AndroidColor.green(argb), AndroidColor.blue(argb))
    }

    // Initialize sample on center
    activeHex = remember(normX, normY, imageFile.absolutePath) { sampleAt(normX, normY) }
    val rgb = ColorMath.hexToRgb(activeHex)
    val hsl = ColorMath.rgbToHsl(rgb)

    fun copyHex(hex: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("GCPShot Live Color", hex))
        Toast.makeText(context, "Cor $hex copiada!", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gcp.spec.background)
    ) {
        // Top Header safely inset below status bar / camera cutout
        Surface(color = gcp.spec.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar", tint = gcp.spec.textPrimary)
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Colorize, contentDescription = null, tint = gcp.spec.accent, modifier = Modifier.size(18.dp))
                            Text("Live Color", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = gcp.spec.textPrimary)
                        }
                        Text("Arraste o dedo sobre qualquer ponto da tela", fontSize = 11.5.sp, color = gcp.spec.textSecondary)
                    }
                }
            }
        }

        // Interactive Canvas with real-time 9x9 pixel loupe
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            val imgRatio = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
            val boxRatio = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
            val displayW = if (imgRatio > boxRatio) maxWidth else maxHeight * imgRatio
            val displayH = if (imgRatio > boxRatio) maxWidth / imgRatio else maxHeight

            Box(
                modifier = Modifier
                    .size(displayW, displayH)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, gcp.spec.border, RoundedCornerShape(14.dp))
                    .pointerInput(imageFile.absolutePath) {
                        detectTapGestures { offset ->
                            normX = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            normY = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                        }
                    }
                    .pointerInput(imageFile.absolutePath) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            normX = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            normY = (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                        }
                    }
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Tela capturada para Live Color",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = normX * size.width
                    val cy = normY * size.height

                    // Crosshair at sampled pixel
                    drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = 14.dp.toPx(), center = Offset(cx, cy), style = Stroke(3.dp.toPx()))
                    drawCircle(color = Color.White, radius = 12.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
                    drawCircle(color = Color(AndroidColor.parseColor(activeHex)), radius = 4.dp.toPx(), center = Offset(cx, cy))

                    // Real-time 9x9 zoomed pixel grid loupe positioned cleanly above finger
                    val loupeSize = 108.dp.toPx()
                    val halfLoupe = loupeSize / 2f
                    val loupeX = cx.coerceIn(halfLoupe + 8f, (size.width - halfLoupe - 8f).coerceAtLeast(halfLoupe + 8f))
                    val preferredY = cy - loupeSize * 0.92f
                    val loupeY = if (preferredY - halfLoupe > 8f) preferredY else (cy + loupeSize * 0.92f).coerceAtMost(size.height - halfLoupe - 8f)

                    val grid = 9
                    val cell = loupeSize / grid.toFloat()
                    val left = loupeX - halfLoupe
                    val top = loupeY - halfLoupe

                    val samplePx = (normX * (bitmap.width - 1)).toInt().coerceIn(0, bitmap.width - 1)
                    val samplePy = (normY * (bitmap.height - 1)).toInt().coerceIn(0, bitmap.height - 1)

                    // Outer dark frame
                    drawRect(
                        color = Color(0xEE10121E),
                        topLeft = Offset(left - 4f, top - 4f),
                        size = Size(loupeSize + 8f, loupeSize + 8f)
                    )
                    for (gy in 0 until grid) {
                        for (gx in 0 until grid) {
                            val px = (samplePx + gx - grid / 2).coerceIn(0, bitmap.width - 1)
                            val py = (samplePy + gy - grid / 2).coerceIn(0, bitmap.height - 1)
                            val col = Color(bitmap.getPixel(px, py))
                            drawRect(
                                color = col,
                                topLeft = Offset(left + gx * cell, top + gy * cell),
                                size = Size(cell, cell)
                            )
                        }
                    }
                    // Center target pixel box
                    val centerCellX = left + (grid / 2) * cell
                    val centerCellY = top + (grid / 2) * cell
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(centerCellX, centerCellY),
                        size = Size(cell, cell),
                        style = Stroke(2.dp.toPx())
                    )
                    // Accent border matching sampled color
                    drawRect(
                        color = Color(AndroidColor.parseColor(activeHex)),
                        topLeft = Offset(left - 4f, top - 4f),
                        size = Size(loupeSize + 8f, loupeSize + 8f),
                        style = Stroke(3.dp.toPx())
                    )
                }
            }
        }

        // Bottom Live Readout & Action Dock (safely above Android navigation bar)
        Surface(
            color = gcp.spec.surface,
            tonalElevation = 6.dp,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, gcp.spec.border, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
        ) {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(AndroidColor.parseColor(activeHex)))
                            .border(2.dp, Color.White, CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activeHex, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = gcp.spec.textPrimary)
                        Text("RGB(${rgb.r}, ${rgb.g}, ${rgb.b}) · HSL(${hsl.h}°, ${hsl.s}%, ${hsl.l}%)", fontSize = 12.sp, color = gcp.spec.textSecondary)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { copyHex(activeHex) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copiar HEX")
                    }
                    Button(
                        onClick = {
                            copyHex(activeHex)
                            onColorConfirmed(activeHex)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = gcp.spec.accent),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Usar no Color Lab", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
