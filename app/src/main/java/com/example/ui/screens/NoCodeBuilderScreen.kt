package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AppProject
import com.example.model.GenerationState
import com.example.model.TargetFramework

private val BRAND_COLORS = listOf(
    "#FF6B35" to "Ámbar",
    "#38BDF8" to "Cian",
    "#10B981" to "Esmeralda",
    "#A855F7" to "Violeta",
    "#F59E0B" to "Oro",
    "#EC4899" to "Rosa"
)

private val AVAILABLE_MODULES = listOf(
    "Autenticación",
    "Base de Datos Cloud",
    "Tema Oscuro",
    "Catálogo & Carrito",
    "Notificaciones",
    "Modo Offline",
    "Panel Analíticas"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoCodeBuilderScreen(
    editingProject: AppProject?,
    generationState: GenerationState,
    onForgeClick: (
        appName: String,
        appIdea: String,
        framework: TargetFramework,
        packageId: String,
        primaryColorHex: String,
        selectedFeatures: List<String>
    ) -> Unit,
    onClearGenerationState: () -> Unit,
    onProjectGenerated: (String) -> Unit,
    onBack: () -> Unit
) {
    val isGenerating = generationState is GenerationState.Streaming

    BackHandler(enabled = !isGenerating) {
        onClearGenerationState()
        onBack()
    }

    var appName by remember(editingProject) {
        mutableStateOf(editingProject?.name ?: "")
    }
    var appIdea by remember(editingProject) {
        mutableStateOf(editingProject?.appIdea ?: "")
    }
    var framework by remember(editingProject) {
        mutableStateOf(editingProject?.targetFramework ?: TargetFramework.FLUTTER)
    }
    var packageEditedManually by remember(editingProject) {
        mutableStateOf(editingProject != null)
    }
    var packageId by remember(editingProject) {
        mutableStateOf(editingProject?.packageId ?: derivePackageId(""))
    }
    var selectedColorHex by remember(editingProject) {
        mutableStateOf(editingProject?.primaryColorHex ?: "#FF6B35")
    }
    val selectedFeatures = remember(editingProject) {
        mutableStateListOf<String>().apply {
            val initial = editingProject?.features ?: listOf("Tema Oscuro", "Base de Datos Cloud")
            addAll(initial)
        }
    }

    LaunchedEffect(generationState) {
        if (generationState is GenerationState.Success) {
            val createdId = generationState.projectId
            onClearGenerationState()
            onProjectGenerated(createdId)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (editingProject != null) "Regenerar Proyecto" else "Constructor No-Code",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (!isGenerating) {
                                onClearGenerationState()
                                onBack()
                            }
                        },
                        enabled = !isGenerating,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("builder_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 700.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                OutlinedTextField(
                    value = appName,
                    onValueChange = { next ->
                        if (next.length <= 60) {
                            appName = next
                            if (!packageEditedManually) {
                                packageId = derivePackageId(next)
                            }
                        }
                    },
                    label = { Text("Nombre de tu aplicación") },
                    placeholder = { Text("Ej. MiTienda, FitPulse, AgendaPro") },
                    singleLine = true,
                    enabled = !isGenerating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("builder_name_input")
                )

                OutlinedTextField(
                    value = appIdea,
                    onValueChange = { if (it.length <= 600) appIdea = it },
                    label = { Text("Describe tu app sin programar") },
                    placeholder = {
                        Text("Ej. Una app de reservas para barbería con catálogo de servicios, horarios y recordatorios...")
                    },
                    minLines = 3,
                    maxLines = 6,
                    supportingText = { Text("${appIdea.length}/600 caracteres") },
                    enabled = !isGenerating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("builder_idea_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Framework destino (APK / IPA)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FrameworkOptionCard(
                            title = "Flutter",
                            subtitle = "Dart • Material 3",
                            selected = framework == TargetFramework.FLUTTER,
                            enabled = !isGenerating,
                            onClick = { framework = TargetFramework.FLUTTER },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("framework_flutter_card")
                        )
                        FrameworkOptionCard(
                            title = "React Native",
                            subtitle = "TypeScript • TSX",
                            selected = framework == TargetFramework.REACT_NATIVE,
                            enabled = !isGenerating,
                            onClick = { framework = TargetFramework.REACT_NATIVE },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("framework_rn_card")
                        )
                    }
                }

                OutlinedTextField(
                    value = packageId,
                    onValueChange = {
                        if (it.length <= 100) {
                            packageEditedManually = true
                            packageId = it
                        }
                    },
                    label = { Text("Package / Bundle ID") },
                    placeholder = { Text("com.appforge.miapp") },
                    singleLine = true,
                    enabled = !isGenerating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("builder_package_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Color principal de marca",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BRAND_COLORS.forEach { (hex, label) ->
                            val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                            val color = parseColorSafe(hex)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.clickable(enabled = !isGenerating) {
                                    selectedColorHex = hex
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                Color.Transparent
                                            },
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = label,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Módulos incluidos",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AVAILABLE_MODULES.forEach { module ->
                            val active = module in selectedFeatures
                            FilterChip(
                                selected = active,
                                onClick = {
                                    if (!isGenerating) {
                                        if (active) selectedFeatures.remove(module)
                                        else if (selectedFeatures.size < 12) selectedFeatures.add(module)
                                    }
                                },
                                label = { Text(module) }
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = generationState is GenerationState.Streaming) {
                    val streaming = generationState as? GenerationState.Streaming
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Text(
                                    text = streaming?.statusMessage ?: "Generando...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            if ((streaming?.charsReceived ?: 0) > 0) {
                                Text(
                                    text = "${streaming?.charsReceived} caracteres generados en tiempo real",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = generationState is GenerationState.Error) {
                    val err = (generationState as? GenerationState.Error)?.message.orEmpty()
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        onForgeClick(
                            appName.ifBlank { "MiApp" },
                            appIdea,
                            framework,
                            packageId,
                            selectedColorHex,
                            selectedFeatures.toList()
                        )
                    },
                    enabled = !isGenerating,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("forge_project_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isGenerating) "Forjando proyecto..." else "Forjar Proyecto con IA",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun FrameworkOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                },
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun derivePackageId(name: String): String {
    val slug = name.lowercase()
        .replace(Regex("[^a-z0-9]"), "")
        .take(24)
        .ifEmpty { "miapp" }
    val safeSlug = if (slug.first().isDigit()) "app$slug" else slug
    return "com.appforge.$safeSlug"
}
