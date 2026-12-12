package br.com.gestaoculturalpro.gcpshot.ui

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon as AndroidIcon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import br.com.gestaoculturalpro.gcpshot.BuildConfig
import br.com.gestaoculturalpro.gcpshot.R
import br.com.gestaoculturalpro.gcpshot.capture.FloatingCaptureService
import br.com.gestaoculturalpro.gcpshot.capture.GcpShotAccessibilityService
import br.com.gestaoculturalpro.gcpshot.capture.GcpShotTileService
import br.com.gestaoculturalpro.gcpshot.data.AppSettingsState
import br.com.gestaoculturalpro.gcpshot.data.HardwareShortcutMode
import br.com.gestaoculturalpro.gcpshot.ui.theme.GCP_THEMES
import br.com.gestaoculturalpro.gcpshot.ui.theme.LocalGcpColors
import br.com.gestaoculturalpro.gcpshot.update.AndroidUpdateInfo

@Composable
fun SettingsAndPermissionsScreen(
    settings: AppSettingsState,
    availableUpdate: AndroidUpdateInfo?,
    updateChecking: Boolean,
    updateDownloading: Boolean,
    updateProgress: Float,
    updateStatusText: String,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadAndInstallUpdate: (AndroidUpdateInfo) -> Unit,
    onOpenSupport: () -> Unit
) {
    val context = LocalContext.current
    val gcp = LocalGcpColors.current
    var permRefreshTick by remember { mutableIntStateOf(0) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    // Prominent disclosure shown before sending the user to the system Accessibility settings.
    if (showAccessibilityDisclosure) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            title = { Text("Captura Direta (Acessibilidade)") },
            text = {
                Text(
                    "O GCPShot usa o serviço de acessibilidade do Android apenas para:\n\n" +
                        "• capturar a tela sem o aviso \"Compartilhar a tela\";\n" +
                        "• reconhecer os atalhos dos botões de volume que você escolher;\n" +
                        "• rolar a página sozinho na captura de página inteira.\n\n" +
                        "Ele não lê textos, senhas nem o conteúdo de outros apps, não registra o que você digita " +
                        "e não envia nada para a internet. As capturas ficam somente no seu aparelho.\n\n" +
                        "Na próxima tela, toque em \"GCPShot Captura Direta e Atalhos\" e ative."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showAccessibilityDisclosure = false
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Concordo, abrir configurações") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAccessibilityDisclosure = false }) { Text("Agora não") }
            }
        )
    }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permRefreshTick++
        FloatingCaptureService.sync(context)
    }

    val hasNotifications = remember(permRefreshTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val hasOverlay = remember(permRefreshTick) { Settings.canDrawOverlays(context) }
    val hasAccessibility = remember(permRefreshTick) { GcpShotAccessibilityService.instance != null }
    val hasMediaRead = remember(permRefreshTick) {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
    val hasInstallPackages = remember(permRefreshTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gcp.spec.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = "CONFIGURAÇÕES & INTEGRAÇÃO ANDROID",
                color = gcp.spec.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            Text(
                text = "Atalhos, Permissões, Temas e Atualizações",
                style = MaterialTheme.typography.titleLarge,
                color = gcp.spec.textPrimary
            )
        }

        // 1. Direct GitHub Updates Card
        SectionCard(title = "Atualizações diretas via GitHub") {
            Text(
                text = "Versão instalada: v${BuildConfig.VERSION_NAME}",
                fontWeight = FontWeight.Bold,
                color = gcp.spec.textPrimary,
                fontSize = 13.5.sp
            )
            Text(
                text = updateStatusText,
                color = gcp.spec.textSecondary,
                fontSize = 12.5.sp
            )
            if (updateDownloading) {
                LinearProgressIndicator(
                    progress = { updateProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCheckUpdates,
                    enabled = !updateChecking && !updateDownloading,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (updateChecking) "Verificando…" else "Verificar agora")
                }
                if (availableUpdate != null) {
                    Button(
                        onClick = { onDownloadAndInstallUpdate(availableUpdate) },
                        enabled = !updateDownloading,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = gcp.ocrEmerald)
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Baixar e instalar v${availableUpdate.version}", fontWeight = FontWeight.Bold)
                    }
                }
            }
            ToggleRow(
                title = "Avisar quando houver nova versão",
                subtitle = "Verifica o GitHub em segundo plano e notifica; a atualização é aplicada por cima, sem desinstalar e sem perder capturas.",
                checked = settings.autoCheckUpdates,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(autoCheckUpdates = enabled) }
                    if (enabled) {
                        br.com.gestaoculturalpro.gcpshot.update.UpdateCheckWorker.schedule(context)
                    } else {
                        br.com.gestaoculturalpro.gcpshot.update.UpdateCheckWorker.cancel(context)
                    }
                }
            )
            val certSha = remember { br.com.gestaoculturalpro.gcpshot.update.UpdateInstaller.installedCertSha256(context) }
            if (certSha != null) {
                Text(
                    text = "Assinatura digital oficial (SHA-256 do certificado):\n" +
                        certSha.uppercase().chunked(2).joinToString(":"),
                    color = gcp.spec.textSecondary,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp
                )
            }
        }

        // 2. Guided OS Permissions Checklist
        SectionCard(title = "Permissões do sistema (Integração nativa)") {
            Text(
                text = "Conceda estas permissões para capturar em qualquer app, usar botões físicos como atalho e substituir a captura limitada do aparelho.",
                fontSize = 12.5.sp,
                color = gcp.spec.textSecondary
            )

            PermissionRow(
                icon = Icons.Rounded.AccessibilityNew,
                title = "Atalhos físicos & Captura direta",
                subtitle = "Habilita Volume+ / Volume- e captura instantânea sem avisos repetidos.",
                granted = hasAccessibility,
                actionLabel = "Ativar",
                onAction = { showAccessibilityDisclosure = true }
            )

            PermissionRow(
                icon = Icons.Rounded.Layers,
                title = "Botão flutuante sobre outros apps",
                subtitle = "Toque rápido para capturar ou segure para OCR em qualquer tela.",
                granted = hasOverlay,
                actionLabel = "Permitir",
                onAction = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }
            )

            PermissionRow(
                icon = Icons.Rounded.PhotoLibrary,
                title = "Interceptar capturas padrão do celular",
                subtitle = "Ao usar o print nativo do aparelho, abre direto no editor do GCPShot.",
                granted = hasMediaRead,
                actionLabel = "Permitir",
                onAction = {
                    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_IMAGES
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    }
                    runtimePermLauncher.launch(arrayOf(perm))
                }
            )

            PermissionRow(
                icon = Icons.Rounded.Notifications,
                title = "Notificações e serviço em segundo plano",
                subtitle = "Mantém atalhos, gestos e alertas de atualização ativos.",
                granted = hasNotifications,
                actionLabel = "Permitir",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        runtimePermLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    }
                }
            )

            PermissionRow(
                icon = Icons.Rounded.SystemUpdate,
                title = "Instalar atualizações diretas do GitHub",
                subtitle = "Atualize o GCPShot sem desinstalar nem perder suas configurações.",
                granted = hasInstallPackages,
                actionLabel = "Permitir",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }
                }
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                OutlinedButton(
                    onClick = {
                        val sbm = context.getSystemService(StatusBarManager::class.java)
                        sbm?.requestAddTileService(
                            ComponentName(context, GcpShotTileService::class.java),
                            "Capturar GCPShot",
                            AndroidIcon.createWithResource(context, R.drawable.ic_gcpshot_brand),
                            context.mainExecutor
                        ) {
                            Toast.makeText(context, "Bloco rápido adicionado ao painel do Android!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Widgets, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Adicionar botão nas Configurações Rápidas")
                }
            }
        }

        // 3. Hardware Shortcuts & Gestures
        SectionCard(title = "Atalhos de botões e gestos") {
            HardwareShortcutMode.entries.forEach { mode ->
                val selected = settings.shortcutMode == mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) gcp.spec.accent.copy(alpha = 0.14f) else gcp.spec.surfaceVariant)
                        .border(
                            1.dp,
                            if (selected) gcp.spec.accent else gcp.spec.border,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onUpdateSettings { it.copy(shortcutMode = mode) } }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (selected) gcp.spec.accent else gcp.spec.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mode.title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = gcp.spec.textPrimary)
                        Text(mode.subtitle, fontSize = 11.5.sp, color = gcp.spec.textSecondary)
                    }
                }
            }

            ToggleRow(
                title = "Botão flutuante na tela",
                subtitle = "1 toque = Capturar · 2 toques = Página Inteira (Rolagem) · Segurar = " +
                    if (settings.bubbleStyle.longPressAction == br.com.gestaoculturalpro.gcpshot.data.BubbleLongPressAction.OCR) "OCR" else "Expandir menu",
                checked = settings.floatingBubbleEnabled,
                onCheckedChange = { enabled ->
                    if (enabled && !Settings.canDrawOverlays(context)) {
                        Toast.makeText(context, "Ative primeiro a permissão de sobreposição acima.", Toast.LENGTH_SHORT).show()
                    } else {
                        onUpdateSettings { it.copy(floatingBubbleEnabled = enabled) }
                        FloatingCaptureService.sync(context)
                    }
                }
            )

            if (settings.floatingBubbleEnabled) {
                BubbleCustomizationPanel(settings = settings, onUpdateSettings = onUpdateSettings)
            }

            ToggleRow(
                title = "Agitar celular para capturar (Shake)",
                subtitle = "Agite o aparelho firmemente para disparar a captura",
                checked = settings.shakeToCaptureEnabled,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(shakeToCaptureEnabled = enabled) }
                    FloatingCaptureService.sync(context)
                }
            )

            ToggleRow(
                title = "Abrir capturas do sistema no GCPShot",
                subtitle = "Detecta prints tirados pelos botões padrão e abre direto para anotar",
                checked = settings.interceptSystemScreenshots,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(interceptSystemScreenshots = enabled) }
                    FloatingCaptureService.sync(context)
                }
            )

            ToggleRow(
                title = "Copiar texto OCR automaticamente",
                subtitle = "Ao escanear texto, já deixa na área de transferência pronto para colar",
                checked = settings.autoCopyOcr,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(autoCopyOcr = enabled) }
                }
            )
        }

        // 3b. Multitouch Screen Gestures (2/3/4 fingers & Edge Swipe)
        SectionCard(title = "Gestos multitoque na tela") {
            Text(
                text = "Escolha um gesto de 2, 3 ou 4 dedos (ou puxar pela borda lateral) para capturar sem apertar botões físicos. Requer permissão de sobreposição ou acessibilidade.",
                fontSize = 12.sp,
                color = gcp.spec.textSecondary
            )
            br.com.gestaoculturalpro.gcpshot.data.TouchGestureMode.entries.forEach { gMode ->
                val selected = settings.touchGestureMode == gMode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) gcp.spec.accent.copy(alpha = 0.14f) else gcp.spec.surfaceVariant)
                        .border(
                            1.dp,
                            if (selected) gcp.spec.accent else gcp.spec.border,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            if (gMode != br.com.gestaoculturalpro.gcpshot.data.TouchGestureMode.DISABLED &&
                                !Settings.canDrawOverlays(context) &&
                                GcpShotAccessibilityService.instance == null
                            ) {
                                Toast.makeText(
                                    context,
                                    "Ative Sobreposição ou Acessibilidade acima para habilitar gestos em qualquer app.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            onUpdateSettings { it.copy(touchGestureMode = gMode) }
                            FloatingCaptureService.sync(context)
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (selected) gcp.spec.accent else gcp.spec.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(gMode.title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = gcp.spec.textPrimary)
                        Text(gMode.subtitle, fontSize = 11.5.sp, color = gcp.spec.textSecondary)
                    }
                }
            }

            ToggleRow(
                title = "Gestos rápidos nas bordas (Voltar / Avançar)",
                subtitle = "Borda esquerda → direita volta a tela; direita → esquerda avança/alterna apps",
                checked = settings.edgeNavGesturesEnabled,
                onCheckedChange = { enabled ->
                    if (enabled && !Settings.canDrawOverlays(context)) {
                        Toast.makeText(context, "Ative primeiro a permissão de sobreposição e acessibilidade acima.", Toast.LENGTH_LONG).show()
                    } else {
                        onUpdateSettings { it.copy(edgeNavGesturesEnabled = enabled) }
                        FloatingCaptureService.sync(context)
                    }
                }
            )
        }

        // 4. All 8 Curated Dark & Light Themes
        SectionCard(title = "Aparência — 8 Temas Claros e Escuros") {
            val darkThemes = GCP_THEMES.filter { it.isDark }
            val lightThemes = GCP_THEMES.filterNot { it.isDark }

            Text("Temas Escuros", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = gcp.spec.textSecondary)
            ThemeGrid(themes = darkThemes, currentId = settings.themeId) { id ->
                onUpdateSettings { it.copy(themeId = id) }
            }

            Spacer(Modifier.height(4.dp))
            Text("Temas Claros", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = gcp.spec.textSecondary)
            ThemeGrid(themes = lightThemes, currentId = settings.themeId) { id ->
                onUpdateSettings { it.copy(themeId = id) }
            }
        }

        // 5. Support & Credits Card
        Surface(
            color = gcp.spec.surface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, gcp.heartRose.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenSupport)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(gcp.heartRose.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = gcp.heartRose)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Apoie o projeto (PIX + Stripe)", fontWeight = FontWeight.Bold, color = gcp.spec.textPrimary)
                    Text("Desenvolvido por Bruno Albertini · Gestão Cultural Pro", fontSize = 12.sp, color = gcp.spec.textSecondary)
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    val gcp = LocalGcpColors.current
    Surface(
        color = gcp.spec.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, gcp.spec.border, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = gcp.spec.textPrimary)
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val gcp = LocalGcpColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(gcp.spec.surfaceVariant)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (granted) gcp.ocrEmerald else gcp.spec.accent, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = gcp.spec.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = gcp.spec.textSecondary)
        }
        if (granted) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Concedida", tint = gcp.ocrEmerald)
        } else {
            OutlinedButton(onClick = onAction, shape = RoundedCornerShape(10.dp)) {
                Text(actionLabel, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val gcp = LocalGcpColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = gcp.spec.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = gcp.spec.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ThemeGrid(
    themes: List<br.com.gestaoculturalpro.gcpshot.ui.theme.GcpThemeSpec>,
    currentId: String,
    onSelect: (String) -> Unit
) {
    val gcp = LocalGcpColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        themes.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { theme ->
                    val active = theme.id == currentId
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(theme.background)
                            .border(
                                if (active) 2.dp else 1.dp,
                                if (active) theme.accent else gcp.spec.border,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelect(theme.id) }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(theme.accent))
                            Box(Modifier.size(14.dp).clip(CircleShape).background(theme.accentSecondary))
                            Spacer(Modifier.weight(1f))
                            if (active) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = theme.accent, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(theme.name, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = theme.textPrimary)
                        Text(theme.tagline, fontSize = 10.5.sp, color = theme.textSecondary, maxLines = 1)
                    }
                }
            }
        }
    }
}
