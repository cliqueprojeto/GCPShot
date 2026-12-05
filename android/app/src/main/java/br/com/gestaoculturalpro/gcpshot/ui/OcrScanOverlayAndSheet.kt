package br.com.gestaoculturalpro.gcpshot.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.com.gestaoculturalpro.gcpshot.ocr.OfflineOcrEngine
import br.com.gestaoculturalpro.gcpshot.ui.theme.LocalGcpColors

/**
 * Animated visual scanning laser beam effect rendered over the captured image during OCR.
 */
@Composable
fun OcrScanningBeamOverlay(modifier: Modifier = Modifier) {
    val gcp = LocalGcpColors.current
    val transition = rememberInfiniteTransition(label = "ocr_beam")
    val beamFraction by transition.animateFloat(
        initialValue = 0.06f,
        targetValue = 0.94f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beam_y"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x4506151C))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val y = size.height * beamFraction
            val corner = 34.dp.toPx()
            val pad = 14.dp.toPx()
            val stroke = 3.5.dp.toPx()
            val emerald = Color(0xFF34D399)
            val cyan = Color(0xFF38BDF8)

            // Soft glowing sweep band around beam
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, emerald.copy(alpha = 0.28f), cyan.copy(alpha = 0.22f), Color.Transparent),
                    startY = (y - 44.dp.toPx()).coerceAtLeast(0f),
                    endY = (y + 44.dp.toPx()).coerceAtMost(size.height)
                ),
                topLeft = Offset(0f, (y - 44.dp.toPx()).coerceAtLeast(0f)),
                size = Size(size.width, 88.dp.toPx())
            )

            // Main bright laser beam line
            drawLine(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, emerald, cyan, emerald, Color.Transparent)),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Corner viewfinder brackets
            // Top-left
            drawLine(emerald, Offset(pad, pad), Offset(pad + corner, pad), stroke, StrokeCap.Round)
            drawLine(emerald, Offset(pad, pad), Offset(pad, pad + corner), stroke, StrokeCap.Round)
            // Top-right
            drawLine(emerald, Offset(size.width - pad, pad), Offset(size.width - pad - corner, pad), stroke, StrokeCap.Round)
            drawLine(emerald, Offset(size.width - pad, pad), Offset(size.width - pad, pad + corner), stroke, StrokeCap.Round)
            // Bottom-left
            drawLine(emerald, Offset(pad, size.height - pad), Offset(pad + corner, size.height - pad), stroke, StrokeCap.Round)
            drawLine(emerald, Offset(pad, size.height - pad), Offset(pad, size.height - pad - corner), stroke, StrokeCap.Round)
            // Bottom-right
            drawLine(emerald, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - corner, size.height - pad), stroke, StrokeCap.Round)
            drawLine(emerald, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - corner), stroke, StrokeCap.Round)
        }

        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xEB07141E))
                .border(1.dp, gcp.ocrEmerald.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
            Text(
                text = "Escaneando texto (OCR offline)…",
                color = Color(0xFFECFDF5),
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
            )
        }
    }
}

@Composable
fun OcrResultDialog(
    initialText: String,
    durationMs: Long,
    autoCopied: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val gcp = LocalGcpColors.current
    var joinLines by remember { mutableStateOf(false) }
    var text by remember(initialText) { mutableStateOf(initialText) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .border(1.dp, gcp.spec.border, RoundedCornerShape(22.dp)),
            shape = RoundedCornerShape(22.dp),
            color = gcp.spec.surface
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "OCR OFFLINE · ${durationMs}ms",
                            color = gcp.ocrEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = "Texto extraído da captura",
                            style = MaterialTheme.typography.titleMedium,
                            color = gcp.spec.textPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar", tint = gcp.spec.textSecondary)
                    }
                }

                if (autoCopied && text.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(gcp.ocrEmerald.copy(alpha = 0.14f))
                            .border(1.dp, gcp.ocrEmerald.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = gcp.ocrEmerald, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Texto copiado automaticamente — pronto para colar!",
                            color = gcp.spec.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = joinLines,
                        onClick = {
                            joinLines = !joinLines
                            text = OfflineOcrEngine.cleanText(initialText, joinLines)
                            if (text.isNotBlank()) OfflineOcrEngine.copyTextToClipboard(context, text)
                        },
                        label = { Text("Juntar linhas") }
                    )
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    placeholder = { Text("Nenhum texto legível encontrado nesta captura.") },
                    shape = RoundedCornerShape(14.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(share, "Compartilhar texto OCR"))
                        },
                        enabled = text.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Compartilhar")
                    }
                    Button(
                        onClick = {
                            OfflineOcrEngine.copyTextToClipboard(context, text)
                            Toast.makeText(context, "Texto copiado para a área de transferência!", Toast.LENGTH_SHORT).show()
                        },
                        enabled = text.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = gcp.ocrEmerald)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copiar texto", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
