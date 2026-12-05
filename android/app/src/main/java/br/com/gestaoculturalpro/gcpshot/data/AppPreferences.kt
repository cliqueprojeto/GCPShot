package br.com.gestaoculturalpro.gcpshot.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class HardwareShortcutMode(val id: String, val title: String, val subtitle: String) {
    VOLUME_DOWN_POWER(
        "vol_down_power",
        "Volume - + Liga/Desliga (Captura direta)",
        "Usa o atalho clássico do aparelho e abre automaticamente no editor do GCPShot"
    ),
    VOLUME_UP_POWER(
        "vol_up_power",
        "Volume + + Liga/Desliga",
        "Pressione Volume + junto ao botão Liga/Desliga para capturar sem diálogos"
    ),
    VOLUME_BOTH(
        "volume_both",
        "Volume + e Volume - juntos",
        "Pressione os dois botões de volume simultaneamente em qualquer app"
    ),
    LONG_VOLUME_DOWN(
        "long_vol_down",
        "Segurar Volume - (0,6s)",
        "Segure o botão de diminuir volume para capturar e anotar na hora"
    ),
    DOUBLE_VOLUME_UP(
        "double_vol_up",
        "Duplo toque em Volume +",
        "Pressione Volume + duas vezes rapidamente para capturar"
    ),
    TRIPLE_VOLUME_DOWN(
        "triple_vol_down",
        "Triplo toque em Volume -",
        "Pressione Volume - três vezes rapidamente para capturar"
    ),
    DISABLED(
        "disabled",
        "Desativado",
        "Use apenas o botão flutuante, bloco rápido ou gestos multitoque"
    );

    companion object {
        fun fromId(id: String?): HardwareShortcutMode =
            entries.firstOrNull { it.id == id } ?: VOLUME_BOTH
    }
}

enum class TouchGestureMode(val id: String, val title: String, val subtitle: String) {
    SWIPE_DOWN_3_FINGERS(
        "swipe_down_3",
        "Deslizar para baixo com 3 dedos",
        "Deslize 3 dedos do topo para baixo para disparar a captura instantânea"
    ),
    SWIPE_DOWN_2_FINGERS(
        "swipe_down_2",
        "Deslizar para baixo com 2 dedos",
        "Deslize 2 dedos do topo para baixo para capturar rapidamente"
    ),
    SWIPE_DOWN_4_FINGERS(
        "swipe_down_4",
        "Deslizar para baixo com 4 dedos",
        "Deslize 4 dedos para baixo na tela para capturar sem interferir em apps"
    ),
    HOLD_4_FINGERS(
        "hold_4_fingers",
        "Pousar 4 dedos na tela",
        "Encoste 4 dedos simultaneamente na parte superior da tela por 0,3s"
    ),
    EDGE_SWIPE_IN(
        "edge_swipe_in",
        "Deslizar da borda lateral",
        "Puxe a alça discreta da borda direita para dentro para capturar"
    ),
    DISABLED(
        "disabled",
        "Desativado",
        "Nenhum gesto multitoque de tela ativo"
    );

    companion object {
        fun fromId(id: String?): TouchGestureMode =
            entries.firstOrNull { it.id == id } ?: DISABLED
    }
}

data class SavedPalette(
    val id: String,
    val name: String,
    val colors: List<String>
)

data class AppSettingsState(
    val themeId: String = "obsidian-violet",
    val shortcutMode: HardwareShortcutMode = HardwareShortcutMode.VOLUME_BOTH,
    val touchGestureMode: TouchGestureMode = TouchGestureMode.DISABLED,
    val floatingBubbleEnabled: Boolean = false,
    val edgeNavGesturesEnabled: Boolean = false,
    val shakeToCaptureEnabled: Boolean = false,
    val interceptSystemScreenshots: Boolean = true,
    val autoCopyOcr: Boolean = true,
    val autoCheckUpdates: Boolean = true
)

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("gcpshot_prefs", Context.MODE_PRIVATE)
    private val capturesDir = File(context.applicationContext.filesDir, "captures").apply { mkdirs() }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettingsState> = _settings.asStateFlow()

    private val _palettes = MutableStateFlow(loadPalettes())
    val palettes: StateFlow<List<SavedPalette>> = _palettes.asStateFlow()

    private fun loadSettings(): AppSettingsState = AppSettingsState(
        themeId = prefs.getString(KEY_THEME, "obsidian-violet") ?: "obsidian-violet",
        shortcutMode = HardwareShortcutMode.fromId(prefs.getString(KEY_SHORTCUT_MODE, HardwareShortcutMode.VOLUME_BOTH.id)),
        touchGestureMode = TouchGestureMode.fromId(prefs.getString(KEY_TOUCH_GESTURE_MODE, TouchGestureMode.DISABLED.id)),
        floatingBubbleEnabled = prefs.getBoolean(KEY_FLOATING_BUBBLE, false),
        edgeNavGesturesEnabled = prefs.getBoolean(KEY_EDGE_NAV_GESTURES, false),
        shakeToCaptureEnabled = prefs.getBoolean(KEY_SHAKE_CAPTURE, false),
        interceptSystemScreenshots = prefs.getBoolean(KEY_INTERCEPT_SCREENSHOTS, true),
        autoCopyOcr = prefs.getBoolean(KEY_AUTO_COPY_OCR, true),
        autoCheckUpdates = prefs.getBoolean(KEY_AUTO_UPDATES, true)
    )

    fun updateSettings(transform: (AppSettingsState) -> AppSettingsState) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString(KEY_THEME, next.themeId)
            .putString(KEY_SHORTCUT_MODE, next.shortcutMode.id)
            .putString(KEY_TOUCH_GESTURE_MODE, next.touchGestureMode.id)
            .putBoolean(KEY_FLOATING_BUBBLE, next.floatingBubbleEnabled)
            .putBoolean(KEY_EDGE_NAV_GESTURES, next.edgeNavGesturesEnabled)
            .putBoolean(KEY_SHAKE_CAPTURE, next.shakeToCaptureEnabled)
            .putBoolean(KEY_INTERCEPT_SCREENSHOTS, next.interceptSystemScreenshots)
            .putBoolean(KEY_AUTO_COPY_OCR, next.autoCopyOcr)
            .putBoolean(KEY_AUTO_UPDATES, next.autoCheckUpdates)
            .apply()
    }

    fun getCapturesDirectory(): File = capturesDir

    fun listCaptures(): List<File> =
        capturesDir.listFiles { file ->
            file.isFile && (file.name.endsWith(".png", true) || file.name.endsWith(".jpg", true))
        }?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun deleteCapture(file: File) {
        if (file.exists() && file.parentFile?.canonicalPath == capturesDir.canonicalPath) {
            file.delete()
        }
    }

    private fun loadPalettes(): List<SavedPalette> {
        val raw = prefs.getString(KEY_PALETTES, null)
        if (raw.isNullOrBlank()) {
            return listOf(
                SavedPalette(
                    id = "gcp-signature",
                    name = "GCP Assinatura",
                    colors = listOf("#6D4AFF", "#A78BFA", "#EC4899", "#10B981", "#F59E0B")
                ),
                SavedPalette(
                    id = "editorial-contrast",
                    name = "Editorial Alto Contraste",
                    colors = listOf("#0F172A", "#2563EB", "#38BDF8", "#F8FAFC", "#EF4444")
                )
            )
        }
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val cols = obj.getJSONArray("colors")
                    val list = buildList {
                        for (j in 0 until cols.length()) add(cols.getString(j))
                    }
                    add(SavedPalette(obj.getString("id"), obj.getString("name"), list))
                }
            }
        }.getOrElse { emptyList() }
    }

    fun savePalette(name: String, colors: List<String>) {
        val item = SavedPalette(
            id = "pal-${System.currentTimeMillis()}",
            name = name.trim().ifBlank { "Nova Paleta" },
            colors = colors
        )
        val updated = listOf(item) + _palettes.value
        persistPalettes(updated)
    }

    fun deletePalette(id: String) {
        persistPalettes(_palettes.value.filterNot { it.id == id })
    }

    private fun persistPalettes(list: List<SavedPalette>) {
        _palettes.value = list
        val arr = JSONArray()
        list.forEach { pal ->
            val obj = JSONObject().apply {
                put("id", pal.id)
                put("name", pal.name)
                put("colors", JSONArray(pal.colors))
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_PALETTES, arr.toString()).apply()
    }

    companion object {
        private const val KEY_THEME = "theme_id"
        private const val KEY_SHORTCUT_MODE = "shortcut_mode"
        private const val KEY_TOUCH_GESTURE_MODE = "touch_gesture_mode"
        private const val KEY_FLOATING_BUBBLE = "floating_bubble"
        private const val KEY_EDGE_NAV_GESTURES = "edge_nav_gestures"
        private const val KEY_SHAKE_CAPTURE = "shake_capture"
        private const val KEY_INTERCEPT_SCREENSHOTS = "intercept_screenshots"
        private const val KEY_AUTO_COPY_OCR = "auto_copy_ocr"
        private const val KEY_AUTO_UPDATES = "auto_updates"
        private const val KEY_PALETTES = "saved_palettes_json"
    }
}
