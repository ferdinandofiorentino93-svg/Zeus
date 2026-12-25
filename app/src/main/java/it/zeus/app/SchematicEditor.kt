package it.zeus.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.min

private val CanvasBackground = Color(0xFF0D1726)
private val CanvasGrid = Color(0xFF26384D)
private val WireColor = Color(0xFF55C0DD)
private val SelectedColor = Color(0xFFFFB547)

@Composable
fun SchematicEditorScreen(
    initial: ElectricalSchematic,
    onBack: () -> Unit,
    onSave: (ElectricalSchematic) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var schematic by remember(initial.id) { mutableStateOf(initial) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var connectMode by remember { mutableStateOf(false) }
    var firstWireId by remember { mutableStateOf<String?>(null) }
    var showRename by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Tocca un simbolo per selezionarlo oppure trascinalo per spostarlo.") }
    val recognizerState = remember { mutableStateOf<SpeechRecognizer?>(null) }

    val latestSchematic by rememberUpdatedState(schematic)
    val latestSave by rememberUpdatedState(onSave)
    DisposableEffect(Unit) {
        onDispose {
            try { recognizerState.value?.destroy() } catch (_: Throwable) { }
            latestSave(latestSchematic)
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    SchematicPdf.write(schematic, output)
                } ?: error("Impossibile aprire il file di destinazione.")
                status = "PDF esportato correttamente."
            } catch (failure: Throwable) {
                status = "Esportazione PDF non riuscita: ${failure.message}"
            }
        }
    }

    fun applyVoiceText(text: String) {
        val result = VoiceCommands.apply(text, schematic)
        status = "Hai detto: «$text». ${result.message}"
        if (result.changed) {
            schematic = result.schematic
            onSave(result.schematic)
        }
    }

    fun beginListening() {
        try {
            val available = SpeechRecognizer.isRecognitionAvailable(context)
            if (!available) {
                status = "Non è disponibile un servizio di riconoscimento vocale su questo telefono."
                return
            }
            val recognizer = if (Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            recognizerState.value?.destroy()
            recognizerState.value = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { listening = true; status = "Ascolto attivo: pronuncia un comando." }
                override fun onBeginningOfSpeech() { listening = true }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { listening = false; status = "Elaborazione del comando…" }
                override fun onError(error: Int) {
                    listening = false
                    status = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Non ho capito. Riprova con una frase breve."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Non ho rilevato una voce."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permesso microfono non concesso."
                        else -> "Riconoscimento vocale non riuscito (codice $error)."
                    }
                    recognizerState.value?.destroy()
                    recognizerState.value = null
                }
                override fun onResults(results: Bundle?) {
                    listening = false
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) applyVoiceText(text) else status = "Non ho ricevuto un comando."
                    recognizerState.value?.destroy()
                    recognizerState.value = null
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "it-IT")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer.startListening(intent)
        } catch (failure: Throwable) {
            listening = false
            status = "Impossibile avviare il microfono: ${failure.message}"
        }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) beginListening() else status = "Per usare i comandi vocali devi autorizzare il microfono."
    }

    val selected = schematic.components.firstOrNull { it.id == selectedId }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = schematic.title,
            onValueChange = { schematic = schematic.copy(title = it.take(80)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Nome dello schema") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        )

        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = { onSave(schematic); status = "Schema salvato sul dispositivo." }) { Text("Salva") }
            OutlinedButton(onClick = {
                val safeName = schematic.title.ifBlank { "Schema_Zeus" }.replace(Regex("[^A-Za-z0-9_-]"), "_")
                pdfLauncher.launch("$safeName.pdf")
            }) { Text("PDF") }
            OutlinedButton(
                onClick = {
                    connectMode = !connectMode
                    firstWireId = null
                    selectedId = null
                    status = if (connectMode) "Modalità collega: seleziona il primo componente e poi il secondo." else "Modalità collegamento disattivata."
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = if (connectMode) ZeusAccent else Color.White)
            ) { Text(if (connectMode) "Collega: ON" else "Collega") }
            OutlinedButton(
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginListening()
                    else microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            ) { Text(if (listening) "Ascolto…" else "Voce 🎙") }
        }

        Spacer(Modifier.height(7.dp))
        Text("AGGIUNGI COMPONENTE", color = ZeusMuted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SymbolCatalog.symbols.forEach { (type, label) ->
                AssistChip(
                    onClick = {
                        val index = schematic.components.size
                        val x = (0.22f + (index % 3) * 0.27f).coerceIn(0.12f, 0.88f)
                        val y = (0.2f + ((index / 3) % 4) * 0.17f).coerceIn(0.12f, 0.88f)
                        val component = SchematicComponent(type = type, label = "$label ${index + 1}", x = x, y = y)
                        schematic = schematic.copy(components = schematic.components + component)
                        selectedId = component.id
                        connectMode = false
                        status = "$label aggiunto. Trascinalo per posizionarlo."
                    },
                    label = { Text(label) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = ZeusSurface, labelColor = Color.White)
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CanvasBackground, RoundedCornerShape(18.dp))
                .border(1.dp, ZeusSurfaceAlt, RoundedCornerShape(18.dp))
                .pointerInput(schematic.components, connectMode, selectedId) {
                    detectTapGestures { offset ->
                        val hit = closestComponent(schematic.components, offset, size)
                        if (hit != null) {
                            if (connectMode) {
                                if (firstWireId == null) {
                                    firstWireId = hit.id
                                    selectedId = hit.id
                                    status = "Primo elemento: ${hit.label}. Ora seleziona il secondo."
                                } else {
                                    val first = firstWireId!!
                                    if (first != hit.id && schematic.wires.none {
                                            (it.fromId == first && it.toId == hit.id) || (it.fromId == hit.id && it.toId == first)
                                        }) {
                                        schematic = schematic.copy(wires = schematic.wires + SchematicWire(fromId = first, toId = hit.id))
                                        status = "Collegamento creato tra i componenti."
                                    } else {
                                        status = "Seleziona un componente diverso."
                                    }
                                    firstWireId = null
                                    connectMode = false
                                    selectedId = hit.id
                                }
                            } else {
                                selectedId = hit.id
                                status = "${hit.label} selezionato. Usa Rinomina o trascinalo."
                            }
                        } else {
                            selectedId = null
                            if (!connectMode) status = "Nessun componente selezionato."
                        }
                    }
                }
                .pointerInput(schematic.components, selectedId) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val hit = closestComponent(schematic.components, offset, size)
                            selectedId = hit?.id
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val currentId = selectedId
                            if (currentId != null && size.width > 0 && size.height > 0) {
                                schematic = schematic.copy(
                                    components = schematic.components.map { component ->
                                        if (component.id == currentId) {
                                            component.copy(
                                                x = (component.x + dragAmount.x / size.width).coerceIn(0.06f, 0.94f),
                                                y = (component.y + dragAmount.y / size.height).coerceIn(0.08f, 0.91f)
                                            )
                                        } else component
                                    }
                                )
                            }
                        }
                    )
                }
        ) {
            val step = 26.dp.toPx()
            var gx = 0f
            while (gx < size.width) {
                drawLine(CanvasGrid, Offset(gx, 0f), Offset(gx, size.height), 1f)
                gx += step
            }
            var gy = 0f
            while (gy < size.height) {
                drawLine(CanvasGrid, Offset(0f, gy), Offset(size.width, gy), 1f)
                gy += step
            }

            val byId = schematic.components.associateBy { it.id }
            schematic.wires.forEach { wire ->
                val a = byId[wire.fromId]
                val b = byId[wire.toId]
                if (a != null && b != null) {
                    val start = Offset(a.x * size.width, a.y * size.height)
                    val end = Offset(b.x * size.width, b.y * size.height)
                    val midX = (start.x + end.x) / 2f
                    val path = Path().apply {
                        moveTo(start.x, start.y)
                        lineTo(midX, start.y)
                        lineTo(midX, end.y)
                        lineTo(end.x, end.y)
                    }
                    drawPath(path, WireColor, style = Stroke(width = 3.dp.toPx()))
                }
            }
            schematic.components.forEach { component ->
                val center = Offset(component.x * size.width, component.y * size.height)
                val radius = min(size.width, size.height) * 0.026f
                drawSymbol(center, radius, component.type, component.label, component.id == selectedId, component.id == firstWireId)
            }
            if (schematic.components.isEmpty()) {
                drawContext.canvas.nativeCanvas.drawText(
                    "Aggiungi i componenti dalla barra superiore",
                    24f,
                    size.height / 2f,
                    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.LTGRAY
                        textSize = 14.dp.toPx()
                    }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                selected?.let { "Selezionato: ${it.label}" } ?: if (connectMode) "Seleziona due simboli da collegare" else "Nessun simbolo selezionato",
                modifier = Modifier.weight(1f),
                color = if (selected != null) ZeusAccent else ZeusMuted,
                style = MaterialTheme.typography.labelMedium
            )
            Text("${schematic.components.size} elementi · ${schematic.wires.size} fili", color = ZeusMuted, style = MaterialTheme.typography.labelSmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedButton(
                onClick = {
                    selected?.let {
                        renameText = it.label
                        showRename = true
                    } ?: run { status = "Seleziona prima un componente." }
                },
                enabled = selected != null,
                modifier = Modifier.weight(1f)
            ) { Text("Rinomina") }
            OutlinedButton(
                onClick = {
                    selected?.let { component ->
                        schematic = schematic.copy(
                            components = schematic.components.filterNot { it.id == component.id },
                            wires = schematic.wires.filterNot { it.fromId == component.id || it.toId == component.id }
                        )
                        selectedId = null
                        status = "${component.label} eliminato."
                    }
                },
                enabled = selected != null,
                modifier = Modifier.weight(1f)
            ) { Text("Elimina") }
        }
        Text(status, color = ZeusMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 5.dp))
        Text(
            "Comandi vocali: «aggiungi una lampada», «elimina presa», «rinomina lampada in luce cucina», «collega lampada con presa».",
            color = ZeusMuted,
            style = MaterialTheme.typography.labelSmall
        )
    }

    if (showRename && selected != null) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Rinomina componente") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Etichetta") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    schematic = schematic.copy(components = schematic.components.map {
                        if (it.id == selected.id) it.copy(label = renameText.trim().ifBlank { it.label }) else it
                    })
                    showRename = false
                    status = "Etichetta aggiornata."
                }) { Text("Conferma") }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Annulla") } }
        )
    }
}

private fun closestComponent(components: List<SchematicComponent>, point: Offset, size: IntSize): SchematicComponent? {
    return components.minByOrNull { component ->
        hypot(component.x * size.width - point.x, component.y * size.height - point.y)
    }?.takeIf {
        hypot(it.x * size.width - point.x, it.y * size.height - point.y) < 52.dp.value * 3f
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSymbol(
    center: Offset,
    radius: Float,
    type: String,
    label: String,
    selected: Boolean,
    wireStart: Boolean
) {
    val stroke = Stroke(width = 2.4.dp.toPx())
    val color = when {
        wireStart -> SelectedColor
        selected -> SelectedColor
        else -> Color(0xFFE6F0FA)
    }
    when (type) {
        "lamp" -> {
            drawCircle(color, radius, center, style = stroke)
            drawLine(color, Offset(center.x - radius * .55f, center.y - radius * .55f), Offset(center.x + radius * .55f, center.y + radius * .55f), 2.dp.toPx())
            drawLine(color, Offset(center.x + radius * .55f, center.y - radius * .55f), Offset(center.x - radius * .55f, center.y + radius * .55f), 2.dp.toPx())
        }
        "switch" -> {
            drawCircle(color, 3.dp.toPx(), Offset(center.x - radius, center.y))
            drawCircle(color, 3.dp.toPx(), Offset(center.x + radius, center.y))
            drawLine(color, Offset(center.x - radius, center.y), Offset(center.x + radius * .6f, center.y - radius), 2.dp.toPx())
        }
        "socket" -> {
            drawCircle(color, radius, center, style = stroke)
            drawCircle(color, 2.dp.toPx(), Offset(center.x - radius * .3f, center.y))
            drawCircle(color, 2.dp.toPx(), Offset(center.x + radius * .3f, center.y))
        }
        "breaker", "rcd" -> {
            drawRect(color, Offset(center.x - radius * 1.15f, center.y - radius), Size(radius * 2.3f, radius * 2f), style = stroke)
            drawLine(color, Offset(center.x - radius * .45f, center.y + radius * .4f), Offset(center.x + radius * .45f, center.y - radius * .4f), 2.dp.toPx())
        }
        "supply" -> {
            drawCircle(color, radius, center, style = stroke)
            drawLine(color, Offset(center.x - radius * .42f, center.y), Offset(center.x + radius * .42f, center.y), 2.dp.toPx())
            drawLine(color, Offset(center.x, center.y - radius * .42f), Offset(center.x, center.y + radius * .42f), 2.dp.toPx())
        }
        "motor" -> drawCircle(color, radius, center, style = stroke)
        else -> drawCircle(color, radius * .28f, center)
    }
    val nativePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = when {
            wireStart -> android.graphics.Color.rgb(255, 181, 71)
            selected -> android.graphics.Color.rgb(255, 211, 140)
            else -> android.graphics.Color.rgb(230, 240, 250)
        }
        textSize = 12.dp.toPx()
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    drawContext.canvas.nativeCanvas.drawText(label.take(22), center.x, center.y + radius + 17.dp.toPx(), nativePaint)
}

private fun Context.startLocalSpeech(
    onText: (String) -> Unit,
    onError: (String) -> Unit
): SpeechRecognizer? {
    if (!SpeechRecognizer.isRecognitionAvailable(this)) {
        onError("Servizio vocale non disponibile.")
        return null
    }
    return try {
        val recognizer = if (Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        } else SpeechRecognizer.createSpeechRecognizer(this)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) { onError("Riconoscimento vocale non riuscito (codice $error).") }
            override fun onResults(results: Bundle?) {
                onText(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
            }
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        })
        recognizer
    } catch (failure: Throwable) {
        onError(failure.message ?: "Errore microfono.")
        null
    }
}
