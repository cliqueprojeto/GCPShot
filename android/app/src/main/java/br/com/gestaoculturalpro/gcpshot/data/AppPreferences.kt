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

enum class BubbleColor(val id: String, val title: String, val fillArgb: Long, val strokeArgb: Long) {
    VIOLET("violet", "Violeta GCP", 0xFF161428, 0xFF8B5CF6),
    MIDNIGHT("midnight", "Grafite", 0xFF111318, 0xFF6B7280),
    SNOW("snow", "Claro", 0xFFF8FAFC, 0xFF6D4AFF),
    OCEAN("ocean", "Oceano", 0xFF0B1E3A, 0xFF38BDF8),
    EMERALD("emerald", "Esmeralda", 0xFF062A22, 0xFF10B981),
    ROSE("rose", "Rosa", 0xFF2A0B1C, 0xFFEC4899);

    companion object {
        fun fromId(id: String?): BubbleColor = entries.firstOrNull { it.id == id } ?: VIOLET
    }
}

enum class BubbleLongPressAction(val id: String, val title: String) {
    EXPAND_MENU("menu", "Expandir menu de ações"),
    OCR("ocr", "Capturar e extrair texto (OCR)");

    companion object {
        fun fromId(id: String?): BubbleLongPressAction = entries.firstOrNull { it.id == id } ?: EXPAND_MENU
    }
}

/** Visual and behaviour options of the floating capture button. */
data class BubbleStyle(
    val sizeDp: Int = 52,
    val activeOpacity: Int = 92,
    val idleOpacity: Int = 45,
    val idleFadeSeconds: Int = 3,
    val autoDock: Boolean = true,
    val dockDelaySeconds: Int = 8,
    val colorId: String = BubbleColor.VIOLET.id,
    val longPressAction: BubbleLongPressAction = BubbleLongPressAction.EXPAND_MENU,
    val snapToEdge: Boolean = true
) {
    fun normalized(): BubbleStyle = copy(
        sizeDp = sizeDp.coerceIn(36, 76),
        activeOpacity = activeOpacity.coerceIn(30, 100),
        idleOpacity = idleOpacity.coerceIn(10, 100).coerceAtMost(activeOpacity.coerceIn(30, 100)),
        idleFadeSeconds = idleFadeSeconds.coerceIn(0, 60),
        dockDelaySeconds = dockDelaySeconds.coerceIn(2, 120)
    )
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
    val autoCheckUpdates: Boolean = true,
    val bubbleStyle: BubbleStyle = BubbleStyle()
)

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("gcpshot_prefs", Context.MODE_PRIVATE)
    private val capturesDir = File(context.applicationContext.filesDir, "captures").apply { mkdirs() }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettingsState> = _settings.asStateFlow()

    // Keeps every AppPreferences instance (activity, overlay service, accessibility service) in sync
    // with changes made elsewhere, so new settings apply immediately without restarting services.
    private val changeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != KEY_PALETTES && key?.startsWith(KEY_BUBBLE_POS_PREFIX) != true) {
            _settings.value = loadSettings()
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(changeListener)
    }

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
        autoCheckUpdates = prefs.getBoolean(KEY_AUTO_UPDATES, true),
        bubbleStyle = BubbleStyle(
            sizeDp = prefs.getInt(KEY_BUBBLE_SIZE, 52),
            activeOpacity = prefs.getInt(KEY_BUBBLE_OPACITY, 92),
            idleOpacity = prefs.getInt(KEY_BUBBLE_IDLE_OPACITY, 45),
            idleFadeSeconds = prefs.getInt(KEY_BUBBLE_IDLE_FADE, 3),
            autoDock = prefs.getBoolean(KEY_BUBBLE_AUTO_DOCK, true),
            dockDelaySeconds = prefs.getInt(KEY_BUBBLE_DOCK_DELAY, 8),
            colorId = prefs.getString(KEY_BUBBLE_COLOR, BubbleColor.VIOLET.id) ?: BubbleColor.VIOLET.id,
            longPressAction = BubbleLongPressAction.fromId(prefs.getString(KEY_BUBBLE_LONG_PRESS, null)),
            snapToEdge = prefs.getBoolean(KEY_BUBBLE_SNAP, true)
        ).normalized()
    )

    fun updateSettings(transform: (AppSettingsState) -> AppSettingsState) {
        val transformed = transform(_settings.value)
        val next = transformed.copy(bubbleStyle = transformed.bubbleStyle.normalized())
        _settings.value = next
        val bubble = next.bubbleStyle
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
            .putInt(KEY_BUBBLE_SIZE, bubble.sizeDp)
            .putInt(KEY_BUBBLE_OPACITY, bubble.activeOpacity)
            .putInt(KEY_BUBBLE_IDLE_OPACITY, bubble.idleOpacity)
            .putInt(KEY_BUBBLE_IDLE_FADE, bubble.idleFadeSeconds)
            .putBoolean(KEY_BUBBLE_AUTO_DOCK, bubble.autoDock)
            .putInt(KEY_BUBBLE_DOCK_DELAY, bubble.dockDelaySeconds)
            .putString(KEY_BUBBLE_COLOR, bubble.colorId)
            .putString(KEY_BUBBLE_LONG_PRESS, bubble.longPressAction.id)
            .putBoolean(KEY_BUBBLE_SNAP, bubble.snapToEdge)
            .apply()
    }

    /** Last bubble position as fractions of the screen (survives rotation and restarts). */
    fun loadBubblePosition(): Triple<Float, Float, Boolean> = Triple(
        prefs.getFloat(KEY_BUBBLE_POS_X, 1f),
        prefs.getFloat(KEY_BUBBLE_POS_Y, 0.42f),
        prefs.getBoolean(KEY_BUBBLE_POS_DOCKED, false)
    )

    fun saveBubblePosition(xFraction: Float, yFraction: Float, docked: Boolean) {
        prefs.edit()
            .putFloat(KEY_BUBBLE_POS_X, xFraction.coerceIn(0f, 1f))
            .putFloat(KEY_BUBBLE_POS_Y, yFraction.coerceIn(0f, 1f))
            .putBoolean(KEY_BUBBLE_POS_DOCKED, docked)
            .apply()
    }

    /** Last update version already announced by notification (avoids repeating the same alert). */
    fun lastNotifiedUpdate(): String? = prefs.getString(KEY_LAST_NOTIFIED_UPDATE, null)

    fun markUpdateNotified(version: String) {
        prefs.edit().putString(KEY_LAST_NOTIFIED_UPDATE, version).apply()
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
        private const val KEY_BUBBLE_SIZE = "bubble_size_dp"
        private const val KEY_BUBBLE_OPACITY = "bubble_opacity"
        private const val KEY_BUBBLE_IDLE_OPACITY = "bubble_idle_opacity"
        private const val KEY_BUBBLE_IDLE_FADE = "bubble_idle_fade_s"
        private const val KEY_BUBBLE_AUTO_DOCK = "bubble_auto_dock"
        private const val KEY_BUBBLE_DOCK_DELAY = "bubble_dock_delay_s"
        private const val KEY_BUBBLE_COLOR = "bubble_color"
        private const val KEY_BUBBLE_LONG_PRESS = "bubble_long_press"
        private const val KEY_BUBBLE_SNAP = "bubble_snap_edge"
        private const val KEY_BUBBLE_POS_PREFIX = "bubble_pos_"
        private const val KEY_BUBBLE_POS_X = "bubble_pos_x"
        private const val KEY_BUBBLE_POS_Y = "bubble_pos_y"
        private const val KEY_BUBBLE_POS_DOCKED = "bubble_pos_docked"
        private const val KEY_LAST_NOTIFIED_UPDATE = "last_notified_update"
    }
}
