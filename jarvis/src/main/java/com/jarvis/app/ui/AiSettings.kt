package com.jarvis.app.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.app.ai.AiEngine
import com.jarvis.app.ai.AiException
import com.jarvis.app.ai.Assistant
import com.jarvis.app.ai.ChatMessage
import com.jarvis.app.ai.CloudAi
import com.jarvis.app.ai.CloudProvider
import com.jarvis.app.ai.DownloadState
import com.jarvis.app.ai.LocalModel
import com.jarvis.app.ai.LocalModels
import com.jarvis.app.ai.ModelChooser
import com.jarvis.app.ai.ModelFiles
import com.jarvis.app.data.AppData
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Settings
import com.jarvis.app.ui.components.ChoiceRow
import com.jarvis.app.ui.components.ConfirmDialog
import com.jarvis.app.ui.components.JarvisCard
import com.jarvis.app.ui.components.ValueRow
import com.jarvis.app.ui.theme.Cyan
import com.jarvis.app.ui.theme.Hairline
import com.jarvis.app.ui.theme.TextPrimary
import com.jarvis.app.ui.theme.TextSecondary
import com.jarvis.app.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ajustes › AI: elegir donde piensa JARVIS (celular o nube), descargar los
 * modelos, la clave gratis, "About me" y que datos puede ver la IA.
 */
@Composable
internal fun AiCard(data: AppData, settings: Settings, onAsk: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var showAbout by remember { mutableStateOf(false) }
    val engine = AiEngine.of(settings.aiEngine)

    JarvisCard(modifier = modifier, padding = 12.dp) {
        ChoiceRow(
            label = "JARVIS thinks",
            value = engine.label,
            options = AiEngine.entries.map { it to it.label },
            onSelect = { choice ->
                if (choice != AiEngine.LOCAL) Assistant.release()
                AppGraph.settings.update { it.copy(aiEngine = choice.name) }
            }
        )
        Hint(
            when (engine) {
                AiEngine.OFF -> "The AI is off. Turn it on to chat with JARVIS (Ask JARVIS) and to get answers " +
                    "by voice for questions that aren't commands. Everything below is free."
                AiEngine.LOCAL -> "The AI runs inside this phone: private and free, no internet once the model " +
                    "is downloaded. Answers take from a few seconds to a minute and use battery."
                AiEngine.CLOUD -> "Uses a free online AI with your own key. Fast and smart, but what JARVIS shares " +
                    "with it travels over the internet. Free plans have daily limits."
            }
        )
        when (engine) {
            AiEngine.LOCAL -> LocalSection(settings)
            AiEngine.CLOUD -> CloudSection(settings)
            AiEngine.OFF -> Unit
        }

        HorizontalDivider(color = Hairline, modifier = Modifier.padding(vertical = 4.dp))
        ValueRow(
            "About me",
            if (settings.aboutMe.isBlank()) "Tell JARVIS about you" else "${settings.aboutMe.trim().length} characters",
            onClick = { showAbout = true }
        )
        Text("WHAT THE AI CAN SEE", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
        SwitchRow("Tasks", settings.aiShareTasks) { on -> AppGraph.settings.update { it.copy(aiShareTasks = on) } }
        SwitchRow("Projects", settings.aiShareProjects) { on -> AppGraph.settings.update { it.copy(aiShareProjects = on) } }
        SwitchRow("Habits", settings.aiShareHabits) { on -> AppGraph.settings.update { it.copy(aiShareHabits = on) } }
        SwitchRow("Notes", settings.aiShareNotes) { on -> AppGraph.settings.update { it.copy(aiShareNotes = on) } }
        Hint("Habits marked “Private from AI” (in each habit) are never shared. Your morning routine and the alarm aren't shared.")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(onClick = onAsk, modifier = Modifier.weight(1f)) { Text("Ask JARVIS") }
            OutlinedButton(onClick = { sendToClaude(context, data, settings) }, modifier = Modifier.weight(1f)) { Text("Send to Claude") }
        }
        Hint(
            "Send to Claude: free with your own Claude account. JARVIS copies a summary of your data and shares " +
                "it to the Claude app, where you can ask anything."
        )
    }

    if (showAbout) {
        AboutMeDialog(
            initial = settings.aboutMe,
            onConfirm = { text ->
                AppGraph.settings.update { it.copy(aboutMe = text.trim()) }
                showAbout = false
            },
            onDismiss = { showAbout = false }
        )
    }
}

@Composable
private fun Hint(text: String, warning: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (warning) Warning else TextSecondary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

// ------------------------------------------------------------ En el celular

@Composable
private fun LocalSection(settings: Settings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var confirmDownload by remember { mutableStateOf<LocalModel?>(null) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf<Long?>(null) }

    // Se refresca cada segundo para mostrar el avance de las descargas.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            tick++
        }
    }
    val states = remember(tick) {
        LocalModels.ALL.associate { it.id to ModelFiles.downloadState(context, it.id) }
    }
    val ready = remember(tick) { LocalModels.ALL.associate { it.id to ModelFiles.isReady(context, it.id) } }
    val imported = remember(tick) { ModelFiles.imported(context) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importing = 0L
            scope.launch {
                val message = try {
                    val choice = withContext(Dispatchers.IO) {
                        ModelFiles.import(context, uri) { copied -> importing = copied }
                    }
                    Assistant.release()
                    AppGraph.settings.update { it.copy(aiLocalModel = choice) }
                    "Model imported"
                } catch (e: AiException) {
                    e.message
                }
                importing = null
                tick++
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    Text("MODEL", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
    for (model in LocalModels.ALL) {
        ModelRow(
            title = "${model.label} · ${model.sizeLabel}",
            description = model.description,
            selected = settings.aiLocalModel == model.id,
            ready = ready[model.id] == true,
            download = states[model.id],
            usedBytes = if (ready[model.id] == true) ModelFiles.usedBytes(context, model.id) else 0L,
            onSelect = {
                Assistant.release()
                AppGraph.settings.update { it.copy(aiLocalModel = model.id) }
            },
            onDownload = { confirmDownload = model },
            onCancel = {
                ModelFiles.cancelDownload(context, model.id)
                tick++
            },
            onDelete = { confirmDelete = model.id }
        )
    }
    for (choice in imported) {
        ModelRow(
            title = LocalModels.labelOf(choice),
            description = "Imported from a file.",
            selected = settings.aiLocalModel == choice,
            ready = true,
            download = null,
            usedBytes = ModelFiles.usedBytes(context, choice),
            onSelect = {
                Assistant.release()
                AppGraph.settings.update { it.copy(aiLocalModel = choice) }
            },
            onDownload = {},
            onCancel = {},
            onDelete = { confirmDelete = choice }
        )
    }
    val copied = importing
    if (copied != null) {
        Hint("Copying the model… ${copied / 1_000_000} MB")
    } else {
        TextButton(onClick = { importer.launch(arrayOf("*/*")) }) { Text("Import a .litertlm file") }
    }

    val ramGb = remember { totalRamGb(context) }
    if (settings.aiLocalModel == LocalModels.GEMMA4.id && ramGb in 0.1..7.0) {
        Hint(
            "This phone has about ${"%.0f".format(ramGb)} GB of RAM. Gemma may be slow or close other apps; " +
                "if it fails, try Qwen2.5 1.5B.",
            warning = true
        )
    }
    if (settings.aiLocalModel.isNotBlank() && !ModelFiles.isReady(context, settings.aiLocalModel)) {
        Hint("Download the chosen model to use it.", warning = true)
    }

    confirmDownload?.let { model ->
        DownloadDialog(
            model = model,
            onConfirm = { wifiOnly ->
                ModelFiles.startDownload(context, model, wifiOnly)
                Assistant.release()
                AppGraph.settings.update { it.copy(aiLocalModel = model.id) }
                confirmDownload = null
                tick++
            },
            onDismiss = { confirmDownload = null }
        )
    }
    confirmDelete?.let { choice ->
        ConfirmDialog(
            title = "Delete this model?",
            text = "${LocalModels.labelOf(choice)} will be removed from this phone. You can download it again later.",
            confirmLabel = "Delete",
            onConfirm = {
                Assistant.release()
                ModelFiles.delete(context, choice)
                confirmDelete = null
                tick++
            },
            onDismiss = { confirmDelete = null }
        )
    }
}

@Composable
private fun ModelRow(
    title: String,
    description: String,
    selected: Boolean,
    ready: Boolean,
    download: DownloadState?,
    usedBytes: Long,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Column(Modifier.weight(1f).padding(top = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            when {
                download != null && !download.failed -> {
                    LinearProgressIndicator(
                        progress = { download.percent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (download.waitingForWifi) "Waiting for Wi‑Fi…"
                            else "Downloading… ${download.percent}% (${download.downloaded / 1_000_000} of ${download.total / 1_000_000} MB)",
                            style = MaterialTheme.typography.bodySmall,
                            color = Cyan,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onCancel) { Text("Cancel") }
                    }
                }
                ready -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "On this phone · ${usedBytes / 1_000_000} MB used",
                        style = MaterialTheme.typography.bodySmall,
                        color = Cyan,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete $title", tint = TextSecondary)
                    }
                }
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    if (download?.failed == true) {
                        Text("Download failed.", style = MaterialTheme.typography.bodySmall, color = Warning, modifier = Modifier.weight(1f))
                    }
                    TextButton(onClick = onDownload) { Text(if (download?.failed == true) "Try again" else "Download") }
                }
            }
        }
    }
}

@Composable
private fun DownloadDialog(model: LocalModel, onConfirm: (wifiOnly: Boolean) -> Unit, onDismiss: () -> Unit) {
    var wifiOnly by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Download ${model.label}?") },
        text = {
            Column {
                Text(
                    "It's ${model.sizeLabel}. The download continues if you close JARVIS; you'll see it in " +
                        "your notifications. It comes from Hugging Face (litert-community, Apache 2.0 license)."
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { wifiOnly = !wifiOnly }
                        .padding(top = 8.dp)
                ) {
                    Checkbox(checked = wifiOnly, onCheckedChange = { wifiOnly = it })
                    Text("Only on Wi‑Fi")
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(wifiOnly) }) { Text("Download") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun totalRamGb(context: Context): Double =
    try {
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        info.totalMem / 1e9
    } catch (e: Exception) {
        0.0
    }

// ------------------------------------------------------------------ Nube

@Composable
private fun CloudSection(settings: Settings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val provider = CloudProvider.of(settings.aiProvider)
    val keyVersion by AppGraph.secrets.changes.collectAsStateWithLifecycle()
    val key = remember(provider, keyVersion) { AppGraph.secrets.apiKey(provider.name) }
    var showKey by remember { mutableStateOf(false) }
    var showUrl by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }

    ChoiceRow(
        label = "Service",
        value = provider.label,
        options = CloudProvider.entries.map { it to it.label },
        onSelect = { p -> AppGraph.settings.update { it.copy(aiProvider = p.name, aiModel = "") } }
    )
    Hint(provider.note, warning = provider == CloudProvider.GEMINI)
    if (provider == CloudProvider.CUSTOM) {
        ValueRow("Address", settings.aiBaseUrl.ifBlank { "Not set" }, onClick = { showUrl = true })
    }
    ValueRow(
        "API key",
        if (key.isBlank()) (if (provider == CloudProvider.CUSTOM) "Optional" else "Not set") else "Saved ••••${key.takeLast(4)}",
        valueColor = if (key.isBlank() && provider != CloudProvider.CUSTOM) Warning else Cyan,
        onClick = { showKey = true }
    )
    ValueRow("Model", settings.aiModel.ifBlank { "Automatic" }, onClick = { showModels = true })
    OutlinedButton(
        onClick = {
            testing = true
            scope.launch {
                val message = try {
                    val s = AppGraph.settings.value
                    val client = CloudAi(Assistant.cloudBaseUrl(s), AppGraph.secrets.apiKey(provider.name))
                    val answer = withContext(Dispatchers.IO) {
                        var model = s.aiModel
                        if (model.isBlank()) {
                            model = ModelChooser.recommended(client.models(), provider)
                                ?: throw AiException("This service didn't list any chat model.")
                            AppGraph.settings.update { it.copy(aiModel = model) }
                        }
                        client.chat(
                            model,
                            listOf(ChatMessage("user", "Say hello to me in five words.")),
                            maxTokens = 400,
                            reasoningEffort = ModelChooser.reasoningEffort(model, provider)
                        )
                    }
                    "It works: $answer"
                } catch (e: AiException) {
                    e.message
                }
                testing = false
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        },
        enabled = !testing && (key.isNotBlank() || provider == CloudProvider.CUSTOM),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (testing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Test the connection")
    }
    // Si el servicio esta saturado o sin preguntas gratis: otros modelos y tus otras claves.
    val others = remember(provider, keyVersion) {
        listOf(CloudProvider.GROQ, CloudProvider.OPENROUTER, CloudProvider.GEMINI)
            .filter { it != provider && AppGraph.secrets.hasKey(it.name) }
    }
    SwitchRow("If it fails, try other models and keys", settings.aiFallback) { on ->
        AppGraph.settings.update { it.copy(aiFallback = on) }
    }
    Hint(
        if (others.isEmpty()) "When ${provider.label} is busy or out of free questions, JARVIS tries its other models. " +
            "Save a key for another service too and it will use it as a backup."
        else "When ${provider.label} is busy or out of free questions, JARVIS tries its other models, then: " +
            others.joinToString(", ") { it.label } + "."
    )

    if (showKey) {
        KeyDialog(
            provider = provider,
            initial = key,
            onConfirm = { value ->
                AppGraph.secrets.setApiKey(provider.name, value)
                showKey = false
            },
            onDismiss = { showKey = false }
        )
    }
    if (showUrl) {
        TextDialog(
            title = "Service address",
            initial = settings.aiBaseUrl.ifBlank { "http://192.168.1.10:11434/v1" },
            hint = "OpenAI-compatible address ending in /v1",
            onConfirm = { url ->
                AppGraph.settings.update { it.copy(aiBaseUrl = url.trim(), aiModel = "") }
                showUrl = false
            },
            onDismiss = { showUrl = false }
        )
    }
    if (showModels) {
        ModelsDialog(settings = settings, provider = provider, onDismiss = { showModels = false })
    }
}

@Composable
private fun KeyDialog(provider: CloudProvider, initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${provider.label} API key") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.trim() },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = { Text("Saved only on this phone, never in backups.") }
                )
                if (provider.keyUrl.isNotEmpty()) {
                    TextButton(onClick = { openUrl(context, provider.keyUrl) }) { Text("Get a free key") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (initial.isNotEmpty()) TextButton(onClick = { onConfirm("") }) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

/** Carga la lista de modelos del servicio y deja elegir uno. */
@Composable
private fun ModelsDialog(settings: Settings, provider: CloudProvider, onDismiss: () -> Unit) {
    var models by remember { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(provider) {
        try {
            val client = CloudAi(Assistant.cloudBaseUrl(settings), AppGraph.secrets.apiKey(provider.name))
            models = withContext(Dispatchers.IO) { ModelChooser.chatModels(client.models(), provider) }
        } catch (e: AiException) {
            error = e.message
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Model") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                ModelChoice("Automatic (recommended)", settings.aiModel.isBlank()) {
                    AppGraph.settings.update { it.copy(aiModel = "") }
                    onDismiss()
                }
                val list = models
                when {
                    error != null -> Text(error!!, color = Warning, modifier = Modifier.padding(8.dp))
                    list == null -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("  Loading models…", color = TextSecondary)
                    }
                    list.isEmpty() -> Text("No chat models found.", color = TextSecondary, modifier = Modifier.padding(8.dp))
                    else -> for (id in list) {
                        ModelChoice(id, settings.aiModel == id) {
                            AppGraph.settings.update { it.copy(aiModel = id) }
                            onDismiss()
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun ModelChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}

@Composable
private fun AboutMeDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About me") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 1_200) text = it },
                minLines = 5,
                maxLines = 10,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                placeholder = {
                    Text("Your goals, studies or work, what motivates you, how you like answers. E.g. “I study engineering. This year I want to get fit and read 12 books.”")
                },
                supportingText = { Text("${text.length}/1200 · Shared with the AI and with Claude.") }
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    }
}
