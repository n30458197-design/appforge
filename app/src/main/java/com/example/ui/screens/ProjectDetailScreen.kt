package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.export.ProjectZipExporter
import com.example.model.AppProject
import com.example.model.GeneratedFile
import com.example.model.GenerationState
import com.example.model.TargetFramework
import com.example.model.UiState
import com.example.ui.theme.CodeTextStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreen(
    project: AppProject,
    filesState: UiState<List<GeneratedFile>>,
    aiEditState: GenerationState,
    actionMessage: String?,
    onConsumeMessage: () -> Unit,
    onShowMessage: (String) -> Unit,
    onEditWithAi: (String) -> Unit,
    onClearAiEditState: () -> Unit,
    onRegenerateClick: () -> Unit,
    onSaveStoreData: (
        title: String,
        shortDesc: String,
        fullDesc: String,
        privacyPolicyReady: Boolean,
        iconsReady: Boolean,
        signingKeyReady: Boolean,
        releaseTested: Boolean
    ) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAiEditSheet by remember { mutableStateOf(false) }
    var aiEditPrefill by remember { mutableStateOf("") }

    val currentFiles = (filesState as? UiState.Success)?.data.orEmpty()

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = ProjectZipExporter.writeProjectZipToUri(context, uri, project, currentFiles)
                res.fold(
                    onSuccess = { onShowMessage("Archivo ZIP guardado correctamente.") },
                    onFailure = { onShowMessage(it.localizedMessage ?: "Error al guardar el ZIP.") }
                )
            }
        }
    }

    LaunchedEffect(actionMessage) {
        if (!actionMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(actionMessage)
            onConsumeMessage()
        }
    }

    LaunchedEffect(aiEditState) {
        if (aiEditState is GenerationState.Success) {
            showAiEditSheet = false
            aiEditPrefill = ""
            onClearAiEditState()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    onClearAiEditState()
                    aiEditPrefill = ""
                    showAiEditSheet = true
                },
                icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                text = { Text("Editar con IA") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("open_ai_edit_fab")
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${project.targetFramework.badge} • ${project.packageId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            onClearAiEditState()
                            aiEditPrefill = ""
                            showAiEditSheet = true
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("regenerate_project_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Editar con IA"
                        )
                    }
                    IconButton(
                        onClick = {
                            if (currentFiles.isEmpty()) {
                                onShowMessage("Espera a que carguen los archivos.")
                            } else {
                                saveZipLauncher.launch(ProjectZipExporter.suggestedZipFileName(project.name))
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_zip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Guardar ZIP"
                        )
                    }
                    IconButton(
                        onClick = {
                            if (currentFiles.isEmpty()) {
                                onShowMessage("Espera a que carguen los archivos.")
                            } else {
                                scope.launch {
                                    ProjectZipExporter.shareProjectZip(context, project, currentFiles)
                                        .onFailure {
                                            onShowMessage(it.localizedMessage ?: "No se pudo compartir el ZIP.")
                                        }
                                }
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("share_zip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Compartir proyecto ZIP"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val tabTitles = listOf("Diseño", "Código", "APK/IPA", "Tiendas")
            val tabIcons = listOf(
                Icons.Rounded.PhoneAndroid,
                Icons.Rounded.Code,
                Icons.Rounded.Build,
                Icons.Rounded.Storefront
            )
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        icon = {
                            Icon(
                                imageVector = tabIcons[index],
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("detail_tab_$index")
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp)
                ) {
                    when (selectedTab) {
                        0 -> PreviewTab(
                            project = project,
                            onRegenerateClick = onRegenerateClick
                        )
                        1 -> CodeTab(
                            project = project,
                            filesState = filesState,
                            onEditFileWithAi = { filePath ->
                                onClearAiEditState()
                                aiEditPrefill = "En $filePath: "
                                showAiEditSheet = true
                            },
                            onCopyCode = { onShowMessage("Código copiado al portapapeles.") },
                            onExportZip = {
                                if (currentFiles.isNotEmpty()) {
                                    saveZipLauncher.launch(ProjectZipExporter.suggestedZipFileName(project.name))
                                }
                            }
                        )
                        2 -> BuildApkIpaTab(
                            project = project,
                            onCopyCommand = { onShowMessage("Comando copiado al portapapeles.") }
                        )
                        3 -> StorePublishingTab(
                            project = project,
                            onSaveStoreData = onSaveStoreData
                        )
                    }
                }
            }
        }
    }

    if (showAiEditSheet) {
        AiEditBottomSheet(
            project = project,
            initialInstruction = aiEditPrefill,
            aiEditState = aiEditState,
            onApplyEdit = onEditWithAi,
            onDismiss = {
                if (aiEditState !is GenerationState.Streaming) {
                    onClearAiEditState()
                    showAiEditSheet = false
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewTab(
    project: AppProject,
    onRegenerateClick: () -> Unit
) {
    val accent = remember(project.primaryColorHex) { parseColorSafe(project.primaryColorHex) }
    val screens = remember(project.screenNames) {
        project.screenNames.ifEmpty { listOf("Inicio", "Explorar", "Favoritos", "Perfil") }
    }
    var activeScreenIndex by remember(project.id) { mutableIntStateOf(0) }
    var likedSample by remember(project.id) { mutableStateOf(false) }
    var playingItem by remember(project.id) { mutableIntStateOf(0) }
    var isVideoPlaying by remember(project.id) { mutableStateOf(false) }
    var selectedPromptIndex by remember(project.id) { mutableIntStateOf(0) }
    var cloudSyncEnabled by remember(project.id) { mutableStateOf(true) }

    val safeScreenIndex = activeScreenIndex.coerceIn(0, screens.lastIndex)
    val activeScreenName = screens[safeScreenIndex]
    val appDomain = remember(project.appIdea, project.name, project.screenNames) {
        val text = "${project.name} ${project.appIdea} ${project.screenNames.joinToString(" ")}".lowercase()
        when {
            Regex("""\b(ia|ai|chat|asistente|gemini|gpt|llm|bot|chatbot|prompt|inteligencia)\b""").containsMatchIn(text) -> "AI"
            Regex("""\b(video|videos|stream|streaming|cine|película|peliculas|clip|clips|reel|reels|tv|música|musica|podcast)\b""").containsMatchIn(text) -> "VIDEO"
            Regex("""\b(tienda|shop|store|compra|compras|ecommerce|producto|productos|catalogo|catálogo|venta)\b""").containsMatchIn(text) -> "SHOP"
            Regex("""\b(tarea|tareas|todo|nota|notas|hábito|habitos|habit|gasto|gastos|finanza|finanzas|fitness|salud|rutina)\b""").containsMatchIn(text) -> "TRACKER"
            else -> "GENERAL"
        }
    }

    val aiQuickPrompts = remember(project.name) {
        listOf(
            "Resumir texto" to "Resumen generado al instante por ${project.name}.",
            "Crear ideas" to "3 propuestas listas para tu proyecto en segundos.",
            "Responder dudas" to "Asistente conectado y listo para conversar contigo."
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Interactive No-Code Phone Simulator
        Box(
            modifier = Modifier
                .widthIn(max = 315.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(34.dp))
                .background(Color(0xFF0A0D12))
                .border(3.dp, Color(0xFF334155), RoundedCornerShape(34.dp))
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                // Simulated App Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accent)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeScreenName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }

                // Simulated Interactive Screen Content
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val lowerScreen = activeScreenName.lowercase()
                    when {
                        "chat" in lowerScreen || "asistente" in lowerScreen || "mensaje" in lowerScreen -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 4.dp),
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text(
                                    text = aiQuickPrompts[selectedPromptIndex].first,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                            Surface(
                                color = accent.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = aiQuickPrompts[selectedPromptIndex].second,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                aiQuickPrompts.forEachIndexed { idx, (label, _) ->
                                    Surface(
                                        color = if (selectedPromptIndex == idx) accent.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedPromptIndex = idx }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = if (selectedPromptIndex == idx) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedPromptIndex = (selectedPromptIndex + 1) % aiQuickPrompts.size }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Escribe a ${project.name}...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        "historial" in lowerScreen || "cloud" in lowerScreen || "actividad" in lowerScreen -> {
                            Surface(
                                color = accent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Sincronizado en la nube",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent
                                    )
                                }
                            }
                            val historyRows = if (appDomain == "AI") {
                                listOf("Conversación de ideas • Hoy", "Resumen inteligente • Ayer", "Borrador asistido • Hace 2 días")
                            } else {
                                listOf("Actividad reciente #1 • Hoy", "Registro guardado #2 • Ayer")
                            }
                            historyRows.forEachIndexed { idx, row ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { playingItem = idx }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = if (playingItem == idx) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = row,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        "perfil" in lowerScreen || "cuenta" in lowerScreen || "ajuste" in lowerScreen || "configur" in lowerScreen -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = accent)
                                }
                                Column {
                                    Text("Usuario ${project.name}", style = MaterialTheme.typography.titleMedium)
                                    Text("Cuenta conectada", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            listOf(
                                "Sincronización Cloud" to if (cloudSyncEnabled) "Activa" else "Pausada",
                                "Preferencias de modelo" to "Rápido",
                                "Notificaciones" to "Activadas"
                            ).forEachIndexed { idx, (item, status) ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { if (idx == 0) cloudSyncEnabled = !cloudSyncEnabled }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(item, style = MaterialTheme.typography.bodySmall)
                                        Text(status, style = MaterialTheme.typography.labelSmall, color = accent)
                                    }
                                }
                            }
                        }

                        "explorar" in lowerScreen || "buscar" in lowerScreen || "catálogo" in lowerScreen -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = when (appDomain) {
                                            "VIDEO" -> "Buscar videos, canales..."
                                            "AI" -> "Buscar prompts, asistentes..."
                                            else -> "Buscar en ${project.name}..."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    if (appDomain == "VIDEO") "Tendencias" else "Destacados",
                                    if (appDomain == "VIDEO") "En vivo" else "Nuevos"
                                ).forEach { cat ->
                                    Surface(
                                        color = accent.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (appDomain == "VIDEO") Icons.Rounded.PlayArrow else Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(cat, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }

                        "favorit" in lowerScreen || "guardad" in lowerScreen -> {
                            listOf("Elemento guardado #1", "Colección destacada").forEachIndexed { idx, label ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                            Text(label, style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = accent)
                                    }
                                }
                            }
                        }

                        else -> {
                            // Domain-aware Main Home Screen Preview
                            when (appDomain) {
                                "AI" -> {
                                    Surface(
                                        color = accent.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(color = accent, shape = CircleShape) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.AutoAwesome,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.padding(6.dp).size(16.dp)
                                                    )
                                                }
                                                Column {
                                                    Text(
                                                        text = "Asistente ${project.name}",
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                    Text(
                                                        text = "Listo para responder",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = accent
                                                    )
                                                }
                                            }
                                            Text(
                                                text = aiQuickPrompts[selectedPromptIndex].second,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    aiQuickPrompts.take(2).forEachIndexed { idx, (promptTitle, _) ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedPromptIndex = idx }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                                        contentDescription = null,
                                                        tint = if (selectedPromptIndex == idx) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(text = promptTitle, style = MaterialTheme.typography.bodySmall)
                                                }
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val chatIdx = screens.indexOfFirst { "chat" in it.lowercase() }
                                                if (chatIdx >= 0) activeScreenIndex = chatIdx
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Pregúntale a ${project.name}...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }

                                "VIDEO" -> {
                                    Surface(
                                        color = accent.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { isVideoPlaying = !isVideoPlaying }
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (isVideoPlaying) "Pausar reproducción" else "Reproduciendo ahora",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent
                                                )
                                                Icon(
                                                    imageVector = if (likedSample) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clickable { likedSample = !likedSample }
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(74.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFF0E1117)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Surface(color = accent, shape = CircleShape) {
                                                    Icon(
                                                        imageVector = if (isVideoPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.padding(8.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = project.appIdea,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    listOf(
                                        "Clip recomendado #1 • 04:20",
                                        "Clip recomendado #2 • 08:15"
                                    ).forEachIndexed { idx, rowLabel ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { playingItem = idx }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(if (playingItem == idx) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                                                )
                                                Text(text = rowLabel, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }

                                else -> {
                                    Surface(
                                        color = accent.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (appDomain == "SHOP") "Catálogo destacado" else "Panel principal",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent
                                                )
                                                Icon(
                                                    imageVector = if (appDomain == "SHOP") Icons.Rounded.ShoppingBag else Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Text(
                                                text = project.appIdea,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    listOf(
                                        if (appDomain == "SHOP") "Producto popular • \$24.99" else "Módulo principal activo",
                                        if (appDomain == "SHOP") "Envío rápido disponible" else "Sincronización lista"
                                    ).forEachIndexed { idx, rowLabel ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { playingItem = idx }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(if (playingItem == idx) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                                                )
                                                Text(text = rowLabel, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Simulated Bottom Tabs with compact icons & non-truncating short labels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    screens.take(4).forEachIndexed { idx, label ->
                        val selected = idx == safeScreenIndex
                        val lower = label.lowercase()
                        val tabIcon = when {
                            "chat" in lower || "ia" in lower -> Icons.Rounded.ChatBubbleOutline
                            "historial" in lower || "cloud" in lower -> Icons.Rounded.History
                            "config" in lower || "ajuste" in lower -> Icons.Rounded.Settings
                            "perfil" in lower || "cuenta" in lower -> Icons.Rounded.Person
                            "explor" in lower || "buscar" in lower -> Icons.Rounded.Search
                            "favorit" in lower || "guardad" in lower -> Icons.Rounded.FavoriteBorder
                            else -> Icons.Rounded.Home
                        }
                        val shortLabel = when {
                            "configur" in lower -> "Config."
                            "historial" in lower -> "Historial"
                            label.length > 11 -> label.take(10)
                            else -> label
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { activeScreenIndex = idx }
                                .padding(horizontal = 2.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = tabIcon,
                                contentDescription = null,
                                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Pantallas generadas", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    screens.forEachIndexed { index, screen ->
                        FilterChip(
                            selected = index == safeScreenIndex,
                            onClick = { activeScreenIndex = index },
                            label = { Text(screen) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onRegenerateClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Configuración base (Flutter / RN)")
                }
            }
        }
        Spacer(modifier = Modifier.height(72.dp))
    }
}

@Composable
private fun CodeTab(
    project: AppProject,
    filesState: UiState<List<GeneratedFile>>,
    onEditFileWithAi: (String) -> Unit,
    onCopyCode: () -> Unit,
    onExportZip: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedFileIndex by remember(project.id) { mutableIntStateOf(0) }

    when (filesState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Text(filesState.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is UiState.Success -> {
            val files = filesState.data
            if (files.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No hay archivos generados en este proyecto.")
                }
            } else {
                val safeIndex = selectedFileIndex.coerceIn(0, files.lastIndex)
                val currentFile = files[safeIndex]

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        files.forEachIndexed { idx, file ->
                            FilterChip(
                                selected = idx == safeIndex,
                                onClick = { selectedFileIndex = idx },
                                label = { Text(file.filePath) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onEditFileWithAi(currentFile.filePath) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("edit_file_ai_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Editar con IA", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(currentFile.content))
                                onCopyCode()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_code_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copiar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = onExportZip,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_zip_cta")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ZIP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Surface(
                        color = Color(0xFF0B0F17),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                RoundedCornerShape(16.dp)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 84.dp)
                        ) {
                            Text(
                                text = currentFile.content,
                                style = CodeTextStyle,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuildApkIpaTab(
    project: AppProject,
    onCopyCommand: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val isFlutter = project.targetFramework == TargetFramework.FLUTTER

    val androidApkCmd = if (isFlutter) {
        "flutter pub get && flutter build apk --release"
    } else {
        "npm install && cd android && ./gradlew assembleRelease"
    }
    val androidAabCmd = if (isFlutter) {
        "flutter build appbundle --release"
    } else {
        "cd android && ./gradlew bundleRelease"
    }
    val iosIpaCmd = if (isFlutter) {
        "flutter build ipa --release --export-options-plist=ios/ExportOptions.plist"
    } else {
        "npx pod-install ios && eas build --platform ios --profile production"
    }
    val githubYaml = remember(project.id, project.name, project.targetFramework) {
        ProjectZipExporter.buildGithubWorkflowYaml(project)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (project.buildConfigSummary.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Resumen de compilación", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = project.buildConfigSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        CommandCard(
            title = "1. Compilar Android APK (Pruebas / Instalación directa)",
            command = androidApkCmd,
            onCopy = {
                clipboard.setText(AnnotatedString(androidApkCmd))
                onCopyCommand()
            }
        )
        CommandCard(
            title = "2. Compilar Android App Bundle (AAB para Google Play)",
            command = androidAabCmd,
            onCopy = {
                clipboard.setText(AnnotatedString(androidAabCmd))
                onCopyCommand()
            }
        )
        CommandCard(
            title = "3. Compilar iOS IPA (App Store Connect / TestFlight)",
            command = iosIpaCmd,
            onCopy = {
                clipboard.setText(AnnotatedString(iosIpaCmd))
                onCopyCommand()
            }
        )
        CommandCard(
            title = "4. GitHub Actions (.github/workflows/build.yml)",
            command = githubYaml,
            onCopy = {
                clipboard.setText(AnnotatedString(githubYaml))
                onCopyCommand()
            }
        )
        Spacer(modifier = Modifier.height(76.dp))
    }
}

@Composable
private fun CommandCard(
    title: String,
    command: String,
    onCopy: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Surface(
                color = Color(0xFF0B0F17),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = command,
                        style = CodeTextStyle,
                        color = Color(0xFF38BDF8),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 6.dp)
                    )
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copiar comando",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorePublishingTab(
    project: AppProject,
    onSaveStoreData: (
        title: String,
        shortDesc: String,
        fullDesc: String,
        privacyPolicyReady: Boolean,
        iconsReady: Boolean,
        signingKeyReady: Boolean,
        releaseTested: Boolean
    ) -> Unit
) {
    var title by remember(project.id, project.updatedAt) { mutableStateOf(project.storeListingTitle) }
    var shortDesc by remember(project.id, project.updatedAt) { mutableStateOf(project.storeListingShortDesc) }
    var fullDesc by remember(project.id, project.updatedAt) { mutableStateOf(project.storeListingFullDesc) }
    var privacyReady by remember(project.id, project.updatedAt) { mutableStateOf(project.privacyPolicyReady) }
    var iconsReady by remember(project.id, project.updatedAt) { mutableStateOf(project.iconsReady) }
    var signingReady by remember(project.id, project.updatedAt) { mutableStateOf(project.signingKeyReady) }
    var releaseTested by remember(project.id, project.updatedAt) { mutableStateOf(project.releaseTested) }

    val progress = listOf(privacyReady, iconsReady, signingReady, releaseTested).count { it } / 4f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Checklist Google Play y App Store", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (progress >= 1f) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    }
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )

                ChecklistItem(
                    label = "Política de privacidad y seguridad de datos",
                    checked = privacyReady,
                    onCheckedChange = { privacyReady = it }
                )
                ChecklistItem(
                    label = "Iconos adaptativos y capturas de pantalla",
                    checked = iconsReady,
                    onCheckedChange = { iconsReady = it }
                )
                ChecklistItem(
                    label = "Keystore Android (.jks) y Certificado Apple",
                    checked = signingReady,
                    onCheckedChange = { signingReady = it }
                )
                ChecklistItem(
                    label = "APK / IPA de lanzamiento probado",
                    checked = releaseTested,
                    onCheckedChange = { releaseTested = it }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ficha de publicación en tienda", style = MaterialTheme.typography.titleMedium)

                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 60) title = it },
                    label = { Text("Título en tienda (máx. 30-60)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shortDesc,
                    onValueChange = { if (it.length <= 120) shortDesc = it },
                    label = { Text("Descripción corta") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fullDesc,
                    onValueChange = { if (it.length <= 2500) fullDesc = it },
                    label = { Text("Descripción completa") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        onSaveStoreData(
                            title,
                            shortDesc,
                            fullDesc,
                            privacyReady,
                            iconsReady,
                            signingReady,
                            releaseTested
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_store_button")
                ) {
                    Text("Guardar ficha y checklist")
                }
            }
        }
        Spacer(modifier = Modifier.height(76.dp))
    }
}

@Composable
private fun ChecklistItem(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
    }
}

private val AI_EDIT_SUGGESTIONS = listOf(
    "Agrega una pantalla de Perfil con ajustes",
    "Añade un buscador y filtros en la pantalla principal",
    "Cambia el color principal a azul moderno #38BDF8",
    "Agrega notificaciones locales y recordatorios"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AiEditBottomSheet(
    project: AppProject,
    initialInstruction: String,
    aiEditState: GenerationState,
    onApplyEdit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keyboardController = LocalSoftwareKeyboardController.current
    var instruction by remember(initialInstruction) { mutableStateOf(initialInstruction) }
    val isEditing = aiEditState is GenerationState.Streaming

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Column {
                    Text(
                        text = "Editar ${project.name} con IA",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Describe cualquier cambio en pantallas, lógica o diseño",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AI_EDIT_SUGGESTIONS.forEach { suggestion ->
                    SuggestionChip(
                        onClick = {
                            if (!isEditing) {
                                instruction = if (instruction.isBlank()) suggestion else "$instruction $suggestion"
                            }
                        },
                        label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }

            OutlinedTextField(
                value = instruction,
                onValueChange = { if (it.length <= 500) instruction = it },
                label = { Text("¿Qué quieres modificar o agregar?") },
                placeholder = {
                    Text("Ej. Agrega una pantalla de carrito de compras con total y botón de confirmar pedido")
                },
                minLines = 3,
                maxLines = 5,
                enabled = !isEditing,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_edit_input")
            )

            if (aiEditState is GenerationState.Streaming) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = aiEditState.statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        if (aiEditState.charsReceived > 0) {
                            Text(
                                text = "${aiEditState.charsReceived} caracteres generados",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (aiEditState is GenerationState.Error) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = aiEditState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = {
                    keyboardController?.hide()
                    onApplyEdit(instruction)
                },
                enabled = !isEditing && instruction.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("apply_ai_edit_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isEditing) "Aplicando cambios..." else "Aplicar cambios con IA")
            }
        }
    }
}
