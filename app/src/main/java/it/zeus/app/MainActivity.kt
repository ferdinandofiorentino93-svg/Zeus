package it.zeus.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

internal val ZeusBackground = Color(0xFF0B1220)
internal val ZeusSurface = Color(0xFF121D2E)
internal val ZeusSurfaceAlt = Color(0xFF1A2940)
internal val ZeusAccent = Color(0xFFFFB547)
internal val ZeusBlue = Color(0xFF49B6D7)
internal val ZeusMuted = Color(0xFF99A9BF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(11, 18, 32)
        window.navigationBarColor = android.graphics.Color.rgb(11, 18, 32)
        setContent { ZeusTheme { ZeusApp() } }
    }
}

@Composable
private fun ZeusTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = ZeusAccent,
        secondary = ZeusBlue,
        background = ZeusBackground,
        surface = ZeusSurface,
        onPrimary = Color(0xFF172033),
        onBackground = Color(0xFFF2F5FA),
        onSurface = Color(0xFFF2F5FA),
        surfaceVariant = ZeusSurfaceAlt,
        onSurfaceVariant = ZeusMuted
    )
    MaterialTheme(colorScheme = colors, content = content)
}

private enum class AppPage { HOME, TUTOR, SCHEMATICS, EDITOR, MODELS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZeusApp() {
    val context = LocalContext.current
    val profile = remember { DeviceAdvisor.inspect(context) }
    var page by remember { mutableStateOf(AppPage.HOME) }
    var activeSchematic by remember { mutableStateOf(ElectricalSchematic()) }
    var schematics by remember { mutableStateOf(SchematicStore.loadAll(context)) }
    var refreshModels by remember { mutableIntStateOf(0) }

    fun reloadSchematics() { schematics = SchematicStore.loadAll(context) }
    fun openEditor(schematic: ElectricalSchematic) {
        activeSchematic = schematic
        page = AppPage.EDITOR
    }

    val title = when (page) {
        AppPage.HOME -> "Zeus"
        AppPage.TUTOR -> "Zeus Tutor"
        AppPage.SCHEMATICS -> "I miei schemi"
        AppPage.EDITOR -> activeSchematic.title
        AppPage.MODELS -> "Modelli AI locali"
    }

    Scaffold(
        containerColor = ZeusBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, fontWeight = FontWeight.Bold)
                        if (page == AppPage.HOME) Text("ASSISTENTE TECNICO OFFLINE", style = MaterialTheme.typography.labelSmall, color = ZeusMuted)
                    }
                },
                navigationIcon = {
                    if (page == AppPage.EDITOR || page == AppPage.TUTOR) {
                        TextButton(onClick = { page = if (page == AppPage.EDITOR) AppPage.SCHEMATICS else AppPage.HOME }) {
                            Text("‹", color = ZeusAccent, style = MaterialTheme.typography.headlineMedium)
                        }
                    } else {
                        Icon(Icons.Default.ElectricBolt, contentDescription = null, tint = ZeusAccent, modifier = Modifier.padding(start = 16.dp).size(28.dp))
                    }
                },
                actions = {
                    if (page != AppPage.MODELS) {
                        TextButton(onClick = { page = AppPage.MODELS }) {
                            Icon(Icons.Default.Memory, contentDescription = "Modelli AI", tint = ZeusBlue)
                            Spacer(Modifier.width(4.dp))
                            Text("AI")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ZeusBackground, titleContentColor = Color.White)
            )
        },
        bottomBar = {
            if (page != AppPage.EDITOR && page != AppPage.TUTOR) {
                NavigationBar(containerColor = ZeusSurface) {
                    NavItem("Home", Icons.Default.Home, page == AppPage.HOME) { page = AppPage.HOME }
                    NavItem("Schemi", Icons.Default.AccountTree, page == AppPage.SCHEMATICS) { reloadSchematics(); page = AppPage.SCHEMATICS }
                    NavItem("Tutor", Icons.Default.SmartToy, false) { page = AppPage.TUTOR }
                    NavItem("Modelli", Icons.Default.Memory, page == AppPage.MODELS) { page = AppPage.MODELS }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (page) {
                AppPage.HOME -> HomeScreen(
                    profile = profile,
                    onTutor = { page = AppPage.TUTOR },
                    onSchematics = { reloadSchematics(); page = AppPage.SCHEMATICS },
                    onModels = { page = AppPage.MODELS },
                    onNewSchematic = { openEditor(ElectricalSchematic()) }
                )
                AppPage.TUTOR -> TutorScreen(onOpenModels = { page = AppPage.MODELS })
                AppPage.SCHEMATICS -> SchematicsScreen(
                    schematics = schematics,
                    onNew = { openEditor(ElectricalSchematic()) },
                    onEdit = { openEditor(it) },
                    onDelete = { SchematicStore.delete(context, it); reloadSchematics() }
                )
                AppPage.EDITOR -> SchematicEditorScreen(
                    initial = activeSchematic,
                    onBack = { reloadSchematics(); page = AppPage.SCHEMATICS },
                    onSave = {
                        activeSchematic = it
                        SchematicStore.save(context, it)
                        reloadSchematics()
                    }
                )
                AppPage.MODELS -> ModelsScreen(profile = profile, refresh = refreshModels, onChanged = { refreshModels++ })
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = ZeusAccent,
            selectedTextColor = ZeusAccent,
            indicatorColor = ZeusSurfaceAlt,
            unselectedIconColor = ZeusMuted,
            unselectedTextColor = ZeusMuted
        )
    )
}

@Composable
private fun HomeScreen(
    profile: DeviceProfile,
    onTutor: () -> Unit,
    onSchematics: () -> Unit,
    onModels: () -> Unit,
    onNewSchematic: () -> Unit
) {
    val context = LocalContext.current
    val chosen = ModelCatalog.models.firstOrNull { it.id == ModelFiles.selectedModelId(context) }
    val readyModel = chosen?.takeIf { ModelFiles.isReady(context, it) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = ZeusSurface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ElectricBolt, null, tint = ZeusAccent, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Il tuo assistente elettrico", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Progetta, impara, organizza.", color = ZeusMuted)
                    }
                }
                Text("Zeus lavora sul telefono: i modelli AI scaricati elaborano le richieste in locale.", color = Color(0xFFDCE6F2))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(if (readyModel != null) "AI pronta" else "Modello da installare", if (readyModel != null) Color(0xFF70D6A0) else ZeusAccent)
                    StatusPill("Offline dopo il download", ZeusBlue)
                }
                Button(onClick = onModels, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Memory, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (readyModel != null) "Gestisci modello · ${readyModel.name}" else "Scarica il tuo modello AI")
                }
            }
        }

        Text("STRUMENTI", color = ZeusMuted, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureCard(
                title = "Zeus Tutor",
                description = "Impara, chiedi spiegazioni e consulta il tuo assistente tecnico.",
                icon = Icons.Default.SmartToy,
                modifier = Modifier.weight(1f),
                onClick = onTutor
            )
            FeatureCard(
                title = "Zeus Schemi",
                description = "Crea, collega e modifica simboli elettrici.",
                icon = Icons.Default.AccountTree,
                modifier = Modifier.weight(1f),
                onClick = onSchematics
            )
        }
        OutlinedButton(onClick = onNewSchematic, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.ElectricBolt, null)
            Spacer(Modifier.width(8.dp))
            Text("Crea un nuovo schema")
        }

        Text("DISPOSITIVO RILEVATO", color = ZeusMuted, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = ZeusSurface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(profile.deviceName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(profile.tier, color = ZeusBlue)
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    StatBlock("RAM", "${profile.totalRamGb} GB")
                    StatBlock("Disponibile", "${profile.availableRamGb} GB")
                    StatBlock("Spazio libero", "${profile.freeStorageGb} GB")
                }
                HorizontalDivider(color = ZeusSurfaceAlt)
                Text("Consiglio AI · ${profile.recommendedModel.name}", fontWeight = FontWeight.SemiBold, color = ZeusAccent)
                Text(profile.reason, color = ZeusMuted, style = MaterialTheme.typography.bodySmall)
                Text("Android ${profile.androidVersion} · ${profile.abi}", color = ZeusMuted, style = MaterialTheme.typography.labelSmall)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF272438)), modifier = Modifier.fillMaxWidth()) {
            Text(
                "Sicurezza: gli schemi sono bozze di lavoro. Verifica sempre dimensionamenti, protezioni e norme CEI vigenti con un professionista abilitato.",
                modifier = Modifier.padding(16.dp),
                color = Color(0xFFFFD6A1),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun FeatureCard(
    title: String,
    description: String,
    icon: ImageVector,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.heightIn(min = 190.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ZeusSurface)
    ) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = ZeusAccent, modifier = Modifier.size(30.dp))
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(description, color = ZeusMuted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            Text("Apri →", color = ZeusBlue, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StatusPill(text: String, tint: Color) {
    Surface(color = tint.copy(alpha = .14f), shape = RoundedCornerShape(50)) {
        Text(text, color = tint, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun StatBlock(label: String, value: String) {
    Column {
        Text(value, fontWeight = FontWeight.Bold)
        Text(label, color = ZeusMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ModelsScreen(profile: DeviceProfile, refresh: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lastMessage by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) { delay(1000); tick++ }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Zeus analizza le risorse del telefono e propone un modello. Puoi comunque scegliere manualmente tra quelli compatibili.", color = ZeusMuted)
        Card(colors = CardDefaults.cardColors(containerColor = ZeusSurface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Raccomandazione per ${profile.deviceName}", fontWeight = FontWeight.Bold)
                Text(profile.recommendedModel.name, color = ZeusAccent, style = MaterialTheme.typography.titleLarge)
                Text(profile.reason, color = ZeusMuted, style = MaterialTheme.typography.bodySmall)
                Text("RAM totale ${profile.totalRamGb} GB · spazio libero ${profile.freeStorageGb} GB", color = ZeusMuted, style = MaterialTheme.typography.labelSmall)
            }
        }
        ModelCatalog.models.forEach { model ->
            val state = remember(tick, refresh, model.id) { ModelFiles.downloadState(context, model) }
            val isSelected = ModelFiles.selectedModelId(context) == model.id
            Card(colors = CardDefaults.cardColors(containerColor = ZeusSurface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(model.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${model.family} · ${model.sizeLabel} · RAM consigliata ${model.minRamGb} GB", color = ZeusMuted, style = MaterialTheme.typography.labelSmall)
                        }
                        if (isSelected) StatusPill("Selezionato", ZeusBlue)
                        else if (state.downloaded) StatusPill("Disponibile", Color(0xFF70D6A0))
                    }
                    Text(model.description, color = ZeusMuted, style = MaterialTheme.typography.bodySmall)
                    Text("Licenza ${model.licence} · LiteRT-LM", color = ZeusMuted, style = MaterialTheme.typography.labelSmall)
                    if (state.downloading) {
                        LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth(), color = ZeusAccent)
                        Text("${state.message} · ${state.progress}%", color = ZeusBlue, style = MaterialTheme.typography.labelSmall)
                    } else if (state.message.isNotBlank() && !state.downloaded) {
                        Text(state.message, color = Color(0xFFFFA18E), style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.downloaded) {
                            Button(onClick = {
                                ModelFiles.select(context, model)
                                lastMessage = "${model.name} è ora il modello attivo."
                                onChanged()
                            }, modifier = Modifier.weight(1f)) {
                                Text(if (isSelected) "Modello attivo" else "Usa questo modello")
                            }
                        } else {
                            Button(
                                onClick = {
                                    val available = context.getExternalFilesDir(null)?.usableSpace ?: context.filesDir.usableSpace
                                    if (available < model.sizeBytes + 350L * 1024 * 1024) {
                                        lastMessage = "Spazio insufficiente. Libera memoria prima del download."
                                    } else {
                                        try {
                                            ModelFiles.startDownload(context, model)
                                            lastMessage = "Download avviato. Puoi seguirlo anche dalle notifiche Android."
                                            onChanged()
                                        } catch (error: Throwable) {
                                            lastMessage = "Impossibile avviare il download: ${error.message}"
                                        }
                                    }
                                },
                                enabled = !state.downloading,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (state.downloading) "Download in corso" else "Scarica modello")
                            }
                        }
                    }
                }
            }
        }
        if (lastMessage.isNotBlank()) Text(lastMessage, color = ZeusBlue, style = MaterialTheme.typography.bodySmall)
        Text(
            "I file sono scaricati direttamente da Hugging Face LiteRT Community. Il download richiede rete e spazio; dopo il download, l'inferenza AI avviene sul telefono.",
            color = ZeusMuted,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private data class TutorLine(val fromUser: Boolean, val text: String)

@Composable
private fun TutorScreen(onOpenModels: () -> Unit) {
    val context = LocalContext.current
    val chosenId = ModelFiles.selectedModelId(context)
    val selected = ModelCatalog.models.firstOrNull { it.id == chosenId }
    val model = selected?.takeIf { ModelFiles.isReady(context, it) }
        ?: ModelCatalog.models.firstOrNull { ModelFiles.isReady(context, it) }
    val tutor = remember { LocalTutor() }
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf(listOf(TutorLine(false, "Ciao! Sono Zeus Tutor. Posso aiutarti a capire i componenti, leggere uno schema o ripassare i concetti di elettrotecnica. Cosa vuoi approfondire?"))) }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { tutor.close() } }
    LaunchedEffect(model?.id) {
        if (model == null) {
            ready = false
            loading = false
        } else {
            loading = true
            error = ""
            try {
                tutor.load(ModelFiles.file(context, model), TutorPrompts.electrician)
                ready = true
            } catch (failure: Throwable) {
                error = failure.message ?: "Errore durante il caricamento del modello."
                ready = false
            } finally { loading = false }
        }
    }

    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = ZeusSurface), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SmartToy, null, tint = ZeusAccent, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Tutor locale", fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            loading -> "Caricamento del modello…"
                            ready -> "${model?.name} · elaborazione sul dispositivo"
                            else -> "Installa un modello per iniziare"
                        },
                        color = if (ready) Color(0xFF70D6A0) else ZeusMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (!ready) TextButton(onClick = onOpenModels) { Text("Modelli") }
            }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFFA18E), modifier = Modifier.padding(vertical = 8.dp))
        if (model == null) {
            Spacer(Modifier.height(20.dp))
            Text("Per usare Zeus Tutor devi prima scaricare un modello AI compatibile.", color = ZeusMuted)
            Button(onClick = onOpenModels, modifier = Modifier.fillMaxWidth()) { Text("Apri catalogo modelli") }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(lines) { _, line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.fromUser) Arrangement.End else Arrangement.Start) {
                        Surface(
                            color = if (line.fromUser) Color(0xFF203A52) else ZeusSurface,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.widthIn(max = 320.dp)
                        ) {
                            Text(line.text, modifier = Modifier.padding(14.dp), color = Color(0xFFEAF1F8))
                        }
                    }
                }
                if (busy) item { Text("Zeus sta elaborando…", color = ZeusBlue, style = MaterialTheme.typography.labelSmall) }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Scrivi una domanda…") },
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp)
                )
                Button(
                    onClick = {
                        val question = draft.trim()
                        if (question.isNotEmpty() && ready && !busy) {
                            draft = ""
                            busy = true
                            lines = lines + TutorLine(true, question) + TutorLine(false, "")
                            val assistantIndex = lines.lastIndex
                            scope.launch {
                                try {
                                    tutor.ask(question) { chunk ->
                                        scope.launch {
                                            lines = lines.toMutableList().also { list ->
                                                list[assistantIndex] = list[assistantIndex].copy(text = list[assistantIndex].text + chunk)
                                            }
                                        }
                                    }
                                } catch (failure: Throwable) {
                                    lines = lines.toMutableList().also { list ->
                                        list[assistantIndex] = list[assistantIndex].copy(text = "Errore del modello: ${failure.message ?: "controlla il file installato"}")
                                    }
                                } finally { busy = false }
                            }
                        }
                    },
                    enabled = ready && !busy,
                    contentPadding = PaddingValues(horizontal = 17.dp, vertical = 15.dp)
                ) { Text("Invia") }
            }
            Text("Le risposte sono generate offline. Controlla sempre le informazioni tecniche e normative prima di applicarle.", color = ZeusMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun SchematicsScreen(
    schematics: List<ElectricalSchematic>,
    onNew: () -> Unit,
    onEdit: (ElectricalSchematic) -> Unit,
    onDelete: (ElectricalSchematic) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Archivio progetti", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${schematics.size} schemi salvati su questo dispositivo", color = ZeusMuted)
            }
            Button(onClick = onNew) { Text("+ Nuovo") }
        }
        if (schematics.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = ZeusSurface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.AccountTree, null, tint = ZeusAccent, modifier = Modifier.size(42.dp))
                    Text("Ancora nessuno schema", fontWeight = FontWeight.Bold)
                    Text("Crea il tuo primo progetto. Potrai aggiungere simboli, collegamenti e comandi vocali.", color = ZeusMuted)
                    Button(onClick = onNew) { Text("Crea schema") }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(schematics, key = { _, it -> it.id }) { _, item ->
                    Card(colors = CardDefaults.cardColors(containerColor = ZeusSurface), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(item.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text("${item.components.size} componenti · ${item.wires.size} collegamenti", color = ZeusMuted, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onEdit(item) }, modifier = Modifier.weight(1f)) { Text("Apri e modifica") }
                                OutlinedButton(onClick = { onDelete(item) }) { Text("Elimina") }
                            }
                        }
                    }
                }
            }
        }
    }
}
