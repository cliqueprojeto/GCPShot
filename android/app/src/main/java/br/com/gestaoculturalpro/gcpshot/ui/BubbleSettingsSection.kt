package br.com.gestaoculturalpro.gcpshot.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gestaoculturalpro.gcpshot.R
import br.com.gestaoculturalpro.gcpshot.capture.FloatingCaptureService
import br.com.gestaoculturalpro.gcpshot.data.AppSettingsState
import br.com.gestaoculturalpro.gcpshot.data.BubbleColor
import br.com.gestaoculturalpro.gcpshot.data.BubbleLongPressAction
import br.com.gestaoculturalpro.gcpshot.data.BubbleStyle
import br.com.gestaoculturalpro.gcpshot.ui.theme.LocalGcpColors

/** Customisation of the floating capture button: size, colour, transparency, expand/collapse. */
@Composable
fun BubbleCustomizationPanel(
    settings: AppSettingsState,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit
) {
    val context = LocalContext.current
    val gcp = LocalGcpColors.current
    val style = settings.bubbleStyle

    fun commit(transform: (BubbleStyle) -> BubbleStyle) {
        onUpdateSettings { it.copy(bubbleStyle = transform(it.bubbleStyle)) }
        FloatingCaptureService.sync(context)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(gcp.spec.surfaceVariant)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Personalizar botão flutuante", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = gcp.spec.textPrimary)

        // Live preview: active and resting (idle) look side by side.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF2A2F3A))
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BubblePreview(style, idle = false, label = "Em uso")
            BubblePreview(style, idle = true, label = "Em repouso")
            if (style.autoDock) BubblePreview(style, idle = true, label = "Recolhido", docked = true)
        }

        LabeledSlider(
            label = "Tamanho",
            valueText = "${style.sizeDp} dp",
            value = style.sizeDp.toFloat(),
            range = 36f..76f,
            steps = 9,
            onCommit = { v -> commit { it.copy(sizeDp = v.toInt()) } }
        )
        LabeledSlider(
            label = "Opacidade em uso",
            valueText = "${style.activeOpacity}%",
            value = style.activeOpacity.toFloat(),
            range = 30f..100f,
            steps = 13,
            onCommit = { v -> commit { it.copy(activeOpacity = v.toInt()) } }
        )
        LabeledSlider(
            label = "Transparência em repouso",
            valueText = "${style.idleOpacity}% visível",
            value = style.idleOpacity.toFloat(),
            range = 10f..100f,
            steps = 17,
            onCommit = { v -> commit { it.copy(idleOpacity = v.toInt()) } }
        )

        ChipRow(
            label = "Ficar transparente após",
            options = listOf(0 to "Nunca", 2 to "2 s", 3 to "3 s", 5 to "5 s", 10 to "10 s"),
            selected = style.idleFadeSeconds,
            onSelect = { v -> commit { it.copy(idleFadeSeconds = v) } }
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Recolher na borda automaticamente", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = gcp.spec.textPrimary)
                Text(
                    "Esconde metade do botão na lateral quando não está em uso. Toque para expandir de volta; arraste até a borda para recolher na hora.",
                    fontSize = 11.5.sp,
                    color = gcp.spec.textSecondary
                )
            }
            Switch(checked = style.autoDock, onCheckedChange = { v -> commit { it.copy(autoDock = v) } })
        }
        if (style.autoDock) {
            ChipRow(
                label = "Recolher após",
                options = listOf(4 to "4 s", 8 to "8 s", 15 to "15 s", 30 to "30 s", 60 to "1 min"),
                selected = style.dockDelaySeconds,
                onSelect = { v -> commit { it.copy(dockDelaySeconds = v) } }
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Encaixar na lateral ao soltar", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = gcp.spec.textPrimary)
                Text("Desligado, o botão fica exatamente onde você soltar.", fontSize = 11.5.sp, color = gcp.spec.textSecondary)
            }
            Switch(checked = style.snapToEdge, onCheckedChange = { v -> commit { it.copy(snapToEdge = v) } })
        }

        Text("Cor", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = gcp.spec.textPrimary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BubbleColor.entries.forEach { c ->
                val selected = c.id == style.colorId
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(c.fillArgb))
                            .border(if (selected) 3.dp else 2.dp, Color(c.strokeArgb), CircleShape)
                            .clickable { commit { it.copy(colorId = c.id) } }
                    )
                    Text(
                        c.title,
                        fontSize = 10.5.sp,
                        color = if (selected) gcp.spec.accent else gcp.spec.textSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        ChipRow(
            label = "Ao segurar o botão",
            options = BubbleLongPressAction.entries.map { it to it.title },
            selected = style.longPressAction,
            onSelect = { v -> commit { it.copy(longPressAction = v) } }
        )
        Text(
            "Menu expandido: Capturar · Página inteira · OCR · Live Color · Recolher · Fechar. " +
                "O botão e o menu são ocultados automaticamente antes de cada captura e nunca aparecem na imagem.",
            fontSize = 11.5.sp,
            color = gcp.spec.textSecondary
        )
    }
}

@Composable
private fun BubblePreview(style: BubbleStyle, idle: Boolean, label: String, docked: Boolean = false) {
    val color = BubbleColor.fromId(style.colorId)
    val size = style.sizeDp.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(width = if (docked) size * 0.45f else size, height = size).clip(RoundedCornerShape(0.dp))) {
            Box(
                modifier = Modifier
                    .size(size)
                    .alpha((if (idle) style.idleOpacity else style.activeOpacity) / 100f)
                    .clip(CircleShape)
                    .background(Color(color.fillArgb))
                    .border(2.dp, Color(color.strokeArgb), CircleShape)
                    .padding(size * 0.17f)
            ) {
                Image(painter = painterResource(R.drawable.ic_gcpshot_brand), contentDescription = null)
            }
        }
        Text(label, fontSize = 10.5.sp, color = Color(0xFFE5E7EB), modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onCommit: (Float) -> Unit
) {
    val gcp = LocalGcpColors.current
    var current by remember(value) { mutableFloatStateOf(value) }
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = gcp.spec.textPrimary)
            Text(
                valueText.replace(Regex("^\\d+"), current.toInt().toString()),
                fontSize = 12.sp,
                color = gcp.spec.accent,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = current,
            onValueChange = { current = it },
            onValueChangeFinished = { onCommit(current) },
            valueRange = range,
            steps = steps,
            modifier = Modifier.height(36.dp),
            colors = SliderDefaults.colors(thumbColor = gcp.spec.accent, activeTrackColor = gcp.spec.accent)
        )
    }
}

@Composable
private fun <T> ChipRow(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val gcp = LocalGcpColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = gcp.spec.textPrimary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (value, text) ->
                val isSel = value == selected
                Text(
                    text,
                    fontSize = 12.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSel) gcp.spec.accent else gcp.spec.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSel) gcp.spec.accent.copy(alpha = 0.14f) else gcp.spec.surface)
                        .border(1.dp, if (isSel) gcp.spec.accent else gcp.spec.border, RoundedCornerShape(10.dp))
                        .clickable { onSelect(value) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}
