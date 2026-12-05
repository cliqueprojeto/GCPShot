package br.com.gestaoculturalpro.gcpshot.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gestaoculturalpro.gcpshot.color.ColorMath
import br.com.gestaoculturalpro.gcpshot.data.SavedPalette
import br.com.gestaoculturalpro.gcpshot.ui.theme.LocalGcpColors
import kotlin.math.roundToInt

@Composable
fun ColorLabScreen(
    palettes: List<SavedPalette>,
    pickedHex: String? = null,
    onConsumePickedHex: () -> Unit = {},
    onStartLiveColorScreen: () -> Unit = {},
    onPickColorFromGallery: () -> Unit = {},
    onSavePalette: (String, List<String>) -> Unit,
    onDeletePalette: (String) -> Unit
) {
    val context = LocalContext.current
    val gcp = LocalGcpColors.current

    var hue by remember { mutableFloatStateOf(252f) }
    var sat by remember { mutableFloatStateOf(90f) }
    var light by remember { mutableFloatStateOf(64f) }
    var harmonyKind by remember { mutableStateOf("analogous") }
    var paletteName by remember { mutableStateOf("") }

    LaunchedEffect(pickedHex) {
        if (!pickedHex.isNullOrBlank()) {
            val hsl = ColorMath.rgbToHsl(ColorMath.hexToRgb(pickedHex))
            hue = hsl.h.toFloat()
            sat = hsl.s.toFloat()
            light = hsl.l.toFloat().coerceIn(8f, 92f)
            onConsumePickedHex()
        }
    }

    val hex = ColorMath.hslToHex(hue.roundToInt(), sat.roundToInt(), light.roundToInt())
    val rgb = ColorMath.hexToRgb(hex)
    val contrastWhite = ColorMath.contrastRatio(hex, "#FFFFFF")
    val contrastDark = ColorMath.contrastRatio(hex, "#0C0D14")
    val harmony = remember(hex, harmonyKind) { ColorMath.generateHarmony(hex, harmonyKind) }

    fun copy(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("GCPShot Color", text))
        Toast.makeText(context, "$text copiado!", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gcp.spec.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text(
                text = "COLOR LAB & LIVE COLOR",
                color = gcp.spec.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            Text(
                text = "Conta-gotas, WCAG e Harmonias",
                style = MaterialTheme.typography.titleLarge,
                color = gcp.spec.textPrimary
            )
        }

        // Live Color Eyedropper Hero Card (Screen + Gallery Image)
        Surface(
            color = gcp.spec.accent.copy(alpha = 0.14f),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, gcp.spec.accent.copy(alpha = 0.48f), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Colorize, contentDescription = null, tint = gcp.spec.accent, modifier = Modifier.size(20.dp))
                    Column {
                        Text("Live Color — Capturar cor com lupa", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = gcp.spec.textPrimary)
                        Text("Captura a tela ou uma imagem e abre a lupa de pixels 9×9.", fontSize = 11.5.sp, color = gcp.spec.textSecondary)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onStartLiveColorScreen,
                        colors = ButtonDefaults.buttonColors(containerColor = gcp.spec.accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Colorize, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Cor da tela", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    OutlinedButton(
                        onClick = onPickColorFromGallery,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("De imagem", fontSize = 12.5.sp)
                    }
                }
            }
        }

        // Focused Color Hero Card
        Surface(
            color = gcp.spec.surface,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, gcp.spec.border, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(AndroidColor.parseColor(hex)))
                            .border(2.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                            .clickable { copy(hex) }
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(hex, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = gcp.spec.textPrimary)
                        Text("RGB(${rgb.r}, ${rgb.g}, ${rgb.b}) · HSL(${hue.roundToInt()}°, ${sat.roundToInt()}%, ${light.roundToInt()}%)", fontSize = 12.sp, color = gcp.spec.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ContrastPill("Branco", contrastWhite)
                            ContrastPill("Escuro", contrastDark)
                        }
                    }
                    IconButton(onClick = { copy(hex) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar HEX", tint = gcp.spec.accent)
                    }
                }

                LabeledSlider("Matiz (${hue.roundToInt()}°)", hue, 0f..359f) { hue = it }
                LabeledSlider("Saturação (${sat.roundToInt()}%)", sat, 0f..100f) { sat = it }
                LabeledSlider("Luminosidade (${light.roundToInt()}%)", light, 8f..92f) { light = it }
            }
        }

        // Harmonies Card
        Surface(
            color = gcp.spec.surface,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, gcp.spec.border, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Harmonia automática", fontWeight = FontWeight.Bold, color = gcp.spec.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("analogous" to "Análoga", "complementary" to "Complementar", "triadic" to "Tríade").forEach { (id, lbl) ->
                        FilterChip(
                            selected = harmonyKind == id,
                            onClick = { harmonyKind = id },
                            label = { Text(lbl, fontSize = 12.sp) }
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    harmony.forEach { swatchHex ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { copy(swatchHex) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(AndroidColor.parseColor(swatchHex)))
                                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(swatchHex, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, color = gcp.spec.textSecondary)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = paletteName,
                        onValueChange = { paletteName = it },
                        placeholder = { Text("Nome da paleta…", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = {
                            onSavePalette(paletteName.ifBlank { "Paleta $hex" }, harmony)
                            paletteName = ""
                            Toast.makeText(context, "Paleta salva!", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Salvar")
                    }
                }
            }
        }

        // Saved Palettes List
        Text("Minhas Paletas (${palettes.size})", fontWeight = FontWeight.Bold, color = gcp.spec.textPrimary, fontSize = 16.sp)
        palettes.forEach { pal ->
            Surface(
                color = gcp.spec.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, gcp.spec.border, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(pal.name, fontWeight = FontWeight.Bold, color = gcp.spec.textPrimary)
                        Row {
                            IconButton(onClick = {
                                val css = ColorMath.exportCss(pal.name, pal.colors)
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, css)
                                }
                                context.startActivity(Intent.createChooser(share, "Exportar CSS da paleta"))
                            }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Compartilhar CSS", tint = gcp.spec.accent, modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = { onDeletePalette(pal.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover", tint = gcp.spec.textSecondary, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pal.colors.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(AndroidColor.parseColor(c)))
                                    .clickable { copy(c) }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ContrastPill(label: String, ratio: Double) {
    val gcp = LocalGcpColors.current
    val badge = when {
        ratio >= 7.0 -> "AAA"
        ratio >= 4.5 -> "AA"
        else -> "Baixo"
    }
    Text(
        text = "$label ${"%.1f".format(ratio)}:1 ($badge)",
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        color = if (ratio >= 4.5) gcp.ocrEmerald else gcp.spec.textSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(gcp.spec.surfaceVariant)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val gcp = LocalGcpColors.current
    Column {
        Text(label, fontSize = 12.sp, color = gcp.spec.textSecondary, fontWeight = FontWeight.Medium)
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
