package br.com.gestaoculturalpro.gcpshot

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gestaoculturalpro.gcpshot.capture.CaptureCoordinator
import br.com.gestaoculturalpro.gcpshot.capture.FloatingCaptureService
import br.com.gestaoculturalpro.gcpshot.data.AppPreferences
import br.com.gestaoculturalpro.gcpshot.ui.ColorLabScreen
import br.com.gestaoculturalpro.gcpshot.ui.EditorScreen
import br.com.gestaoculturalpro.gcpshot.ui.SettingsAndPermissionsScreen
import br.com.gestaoculturalpro.gcpshot.ui.StudioScreen
import br.com.gestaoculturalpro.gcpshot.ui.SupportDialog
import br.com.gestaoculturalpro.gcpshot.ui.theme.GcpShotTheme
import br.com.gestaoculturalpro.gcpshot.ui.theme.LocalGcpColors
import br.com.gestaoculturalpro.gcpshot.update.AndroidUpdateInfo
import br.com.gestaoculturalpro.gcpshot.update.GitHubUpdater
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    private val pendingCaptureFile = mutableStateOf<File?>(null)
    private val pendingAutoOcr = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val preferences = AppPreferences(this)
        FloatingCaptureService.sync(this)

        setContent {
            val settings by preferences.settings.collectAsState()
            GcpShotTheme(themeId = settings.themeId) {
                GcpShotRootApp(
                    preferences = preferences,
                    incomingEditorFile = pendingCaptureFile.value,
                    incomingAutoOcr = pendingAutoOcr.value,
                    onConsumeIncomingEditor = {
                        pendingCaptureFile.value = null
                        pendingAutoOcr.value = false
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val path = intent.getStringExtra(CaptureCoordinator.EXTRA_IMAGE_PATH)
        if (!path.isNullOrBlank()) {
            val file = File(path)
            if (file.exists()) {
                pendingCaptureFile.value = file
                pendingAutoOcr.value = intent.getBooleanExtra(CaptureCoordinator.EXTRA_AUTO_OCR, false)
                return
            }
        }

        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_EDIT) {
            @Suppress("DEPRECATION")
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) ?: intent.data
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM) ?: intent.data
            }
            if (uri != null) {
                CaptureCoordinator.copyUriToInternalFile(this, uri)?.let { copied ->
                    pendingCaptureFile.value = copied
                    pendingAutoOcr.value = false
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GcpShotRootApp(
    preferences: AppPreferences,
    incomingEditorFile: File?,
    incomingAutoOcr: Boolean,
    onConsumeIncomingEditor: () -> Unit
) {
    val context = LocalContext.current
    val gcp = LocalGcpColors.current
    val scope = rememberCoroutineScope()

    val settings by preferences.settings.collectAsState()
    val palettes by preferences.palettes.collectAsState()

    var currentTab by remember { mutableIntStateOf(0) } // 0=Home, 1=Studio, 2=Colors, 3=Settings
    var editorFile by remember { mutableStateOf<File?>(null) }
    var editorAutoOcr by remember { mutableStateOf(false) }
    var studioFile by remember { mutableStateOf<File?>(null) }
    var captures by remember { mutableStateOf(preferences.listCaptures()) }
    var showSupport by remember { mutableStateOf(false) }

    // Direct GitHub Self-Update state
    var availableUpdate by remember { mutableStateOf<AndroidUpdateInfo?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateDownloading by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableFloatStateOf(0f) }
    var updateStatusText by remember { mutableStateOf("Atualizações oficiais verificadas direto no GitHub.") }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            CaptureCoordinator.copyUriToInternalFile(context, uri)?.let { copied ->
                captures = preferences.listCaptures()
                if (currentTab == 1) {
                    studioFile = copied
                } else {
                    editorFile = copied
                    editorAutoOcr = false
                }
            }
        }
    }

    fun checkUpdatesNow(silent: Boolean) {
        if (updateChecking) return
        updateChecking = true
        updateStatusText = "Verificando novas versões no GitHub…"
        scope.launch {
            val found = GitHubUpdater.checkForUpdate()
            updateChecking = false
            availableUpdate = found
            if (found != null) {
                updateStatusText = "Nova versão v${found.version} disponível! Toque abaixo para baixar e instalar."
                if (!silent) {
                    Toast.makeText(context, "GCPShot v${found.version} disponível!", Toast.LENGTH_LONG).show()
                }
            } else {
                updateStatusText = "Você já está na versão mais recente (v${BuildConfig.VERSION_NAME})."
                if (!silent) {
                    Toast.makeText(context, "GCPShot já está atualizado!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun downloadAndInstall(update: AndroidUpdateInfo) {
        if (updateDownloading) return
        updateDownloading = true
        updateProgress = 0f
        updateStatusText = "Baixando ${update.assetName} e verificando SHA-256…"
        scope.launch {
            val result = GitHubUpdater.downloadAndVerifyApk(context, update) { pct ->
                updateProgress = pct
            }
            updateDownloading = false
            result.onSuccess { apkFile ->
                updateStatusText = "APK validado! Abrindo instalador do Android…"
                context.startActivity(GitHubUpdater.buildInstallIntent(context, apkFile))
            }.onFailure { err ->
                updateStatusText = "Falha ao baixar atualização: ${err.message}"
                Toast.makeText(context, "Erro ao baixar APK: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(incomingEditorFile) {
        if (incomingEditorFile != null) {
            captures = preferences.listCaptures()
            editorFile = incomingEditorFile
            editorAutoOcr = incomingAutoOcr
            onConsumeIncomingEditor()
        }
    }

    LaunchedEffect(Unit) {
        if (settings.autoCheckUpdates) {
            checkUpdatesNow(silent = true)
        }
    }

    // Full-screen Annotation Editor mode when a capture is active
    editorFile?.let { file ->
        EditorScreen(
            imageFile = file,
            autoOcrOnOpen = editorAutoOcr,
            autoCopyOcr = settings.autoCopyOcr,
            onBack = {
                editorFile = null
                editorAutoOcr = false
                captures = preferences.listCaptures()
            },
            onOpenInStudio = { studioSaved ->
                captures = preferences.listCaptures()
                editorFile = null
                editorAutoOcr = false
                studioFile = studioSaved
                currentTab = 1
            }
        )
        return
    }

    Scaffold(
        containerColor = gcp.spec.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = gcp.spec.surface,
                    titleContentColor = gcp.spec.textPrimary
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(
                            painter = painterResource(R.drawable.ic_gcpshot_brand),
                            contentDescription = "GCPShot",
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column {
                            Text("GCPShot", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            Text("v${BuildConfig.VERSION_NAME} · Gestão Cultural Pro", fontSize = 10.5.sp, color = gcp.spec.textSecondary)
                        }
                    }
                },
                actions = {
                    // Quick Light / Dark theme toggle
                    IconButton(onClick = {
                        val nextId = if (gcp.spec.isDark) "alabaster-violet" else "obsidian-violet"
                        preferences.updateSettings { it.copy(themeId = nextId) }
                    }) {
                        Icon(
                            if (gcp.spec.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Alternar tema claro/escuro",
                            tint = gcp.spec.textPrimary
                        )
                    }

                    // Update notification bell
                    IconButton(onClick = { currentTab = 3 }) {
                        BadgedBox(
                            badge = {
                                if (availableUpdate != null) {
                                    Badge(containerColor = gcp.ocrEmerald)
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = "Atualizações",
                                tint = if (availableUpdate != null) gcp.ocrEmerald else gcp.spec.textSecondary
                            )
                        }
                    }

                    // Rose Heart Support Button ("♡ Apoie o projeto")
                    IconButton(
                        onClick = { showSupport = true },
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(CircleShape)
                            .background(gcp.heartRose.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            Icons.Rounded.Favorite,
                            contentDescription = "Apoie o projeto",
                            tint = gcp.heartRose
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = gcp.spec.surface) {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = {
                        captures = preferences.listCaptures()
                        currentTab = 0
                    },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                    label = { Text("Início") }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = {
                        captures = preferences.listCaptures()
                        currentTab = 1
                    },
                    icon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) },
                    label = { Text("Estúdio") }
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Rounded.ColorLens, contentDescription = null) },
                    label = { Text("Cores") }
                )
                NavigationBarItem(
                    selected = currentTab == 3,
                    onClick = { currentTab = 3 },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text("Ajustes") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (currentTab) {
                0 -> HomeDashboard(
                    captures = captures,
                    availableUpdate = availableUpdate,
                    onCaptureScreen = { CaptureCoordinator.triggerCapture(context, autoOcr = false) },
                    onCaptureOcr = { CaptureCoordinator.triggerCapture(context, autoOcr = true) },
                    onImportImage = { galleryPicker.launch("image/*") },
                    onOpenStudio = { currentTab = 1 },
                    onOpenColors = { currentTab = 2 },
                    onOpenSettings = { currentTab = 3 },
                    onSelectCapture = { file ->
                        editorFile = file
                        editorAutoOcr = false
                    },
                    onUpdateNow = { availableUpdate?.let { downloadAndInstall(it) } }
                )

                1 -> StudioScreen(
                    captures = captures,
                    selectedFile = studioFile,
                    autoCopyOcr = settings.autoCopyOcr,
                    onSelectFile = { studioFile = it },
                    onPickFromGallery = { galleryPicker.launch("image/*") },
                    onAnnotateFile = { file ->
                        editorFile = file
                        editorAutoOcr = false
                    }
                )

                2 -> ColorLabScreen(
                    palettes = palettes,
                    onSavePalette = { name, cols -> preferences.savePalette(name, cols) },
                    onDeletePalette = { id -> preferences.deletePalette(id) }
                )

                else -> SettingsAndPermissionsScreen(
                    settings = settings,
                    availableUpdate = availableUpdate,
                    updateChecking = updateChecking,
                    updateDownloading = updateDownloading,
                    updateProgress = updateProgress,
                    updateStatusText = updateStatusText,
                    onUpdateSettings = { preferences.updateSettings(it) },
                    onCheckUpdates = { checkUpdatesNow(silent = false) },
                    onDownloadAndInstallUpdate = { downloadAndInstall(it) },
                    onOpenSupport = { showSupport = true }
                )
            }
        }
    }

    if (showSupport) {
        SupportDialog(onDismiss = { showSupport = false })
    }
}

@Composable
private fun HomeDashboard(
    captures: List<File>,
    availableUpdate: AndroidUpdateInfo?,
    onCaptureScreen: () -> Unit,
    onCaptureOcr: () -> Unit,
    onImportImage: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenColors: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectCapture: (File) -> Unit,
    onUpdateNow: () -> Unit
) {
    val gcp = LocalGcpColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live Update Notification Banner when a new GitHub release is available
        if (availableUpdate != null) {
            Surface(
                color = gcp.ocrEmerald.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, gcp.ocrEmerald.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Nova versão v${availableUpdate.version} disponível!", fontWeight = FontWeight.Bold, color = gcp.spec.textPrimary, fontSize = 13.5.sp)
                        Text("Atualize direto pelo GitHub sem desinstalar.", fontSize = 12.sp, color = gcp.spec.textSecondary)
                    }
                    Button(
                        onClick = onUpdateNow,
                        colors = ButtonDefaults.buttonColors(containerColor = gcp.ocrEmerald),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Atualizar", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Hero Banner Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(gcp.spec.accent, gcp.spec.accentSecondary)
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "SEU WORKSPACE MÓVEL",
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Capture, anote com precisão e extraia textos offline.",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 25.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onCaptureScreen,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF151725)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Screenshot, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Capturar tela", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onCaptureOcr,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0x38000000), contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Capturar OCR", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Quick Actions Bento Grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.PhotoLibrary,
                title = "Anotar da Galeria",
                subtitle = "Setas Snagit e PDF (OCR)",
                tint = gcp.spec.accent,
                onClick = onImportImage
            )
            QuickActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.AutoFixHigh,
                title = "Estúdio",
                subtitle = "Molduras e 12 filtros",
                tint = gcp.spec.accentSecondary,
                onClick = onOpenStudio
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.ColorLens,
                title = "Color Lab",
                subtitle = "WCAG e paletas CSS",
                tint = gcp.ocrEmerald,
                onClick = onOpenColors
            )
            QuickActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Settings,
                title = "Atalhos & Permissões",
                subtitle = "Botões físicos e bolha",
                tint = Color(0xFFF59E0B),
                onClick = onOpenSettings
            )
        }

        // Recent Captures Section
        Text("Capturas recentes", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = gcp.spec.textPrimary)
        if (captures.isEmpty()) {
            Surface(
                color = gcp.spec.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, gcp.spec.border, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nenhuma captura ainda", fontWeight = FontWeight.Bold, color = gcp.spec.textPrimary)
                    Text(
                        "Toque em 'Capturar tela' ou ative o botão flutuante e os atalhos de volume em Ajustes.",
                        fontSize = 12.5.sp,
                        color = gcp.spec.textSecondary
                    )
                }
            }
        } else {
            val rows = (captures.take(6).size + 1) / 2
            Box(modifier = Modifier.fillMaxWidth().height((rows * 140).dp)) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    userScrollEnabled = false
                ) {
                    items(captures.take(6)) { file ->
                        val thumb = remember(file.absolutePath) {
                            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                            BitmapFactory.decodeFile(file.absolutePath, opts)
                        }
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = file.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(128.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, gcp.spec.border, RoundedCornerShape(14.dp))
                                    .clickable { onSelectCapture(file) }
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "Desenvolvido por Bruno Albertini · Gestão Cultural Pro",
            fontSize = 11.5.sp,
            color = gcp.spec.textSecondary,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp)
        )
    }
}

@Composable
private fun QuickActionCard(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit
) {
    val gcp = LocalGcpColors.current
    Surface(
        color = gcp.spec.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .border(1.dp, gcp.spec.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = gcp.spec.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = gcp.spec.textSecondary, lineHeight = 15.sp)
        }
    }
}
