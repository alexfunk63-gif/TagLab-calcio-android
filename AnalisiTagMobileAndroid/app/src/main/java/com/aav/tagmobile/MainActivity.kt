package com.aav.tagmobile

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.OutputStreamWriter
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TaggingScreen(this)
                }
            }
        }
    }
}

@Serializable
data class TagDefinition(
    val name: String,
    val isContinuous: Boolean
)

@Serializable
data class MobileTagEvent(
    val id: String,
    val tag: String,
    val type: String,
    val startOffsetMs: Long,
    val endOffsetMs: Long? = null,
    val note: String? = null,
    val createdEpochMs: Long
)

@Serializable
data class MobileTagSession(
    val appVersion: String = "0.1.0",
    val sessionLabel: String,
    val createdEpochMs: Long,
    val sessionStartEpochMs: Long,
    val syncOffsetMs: Long,
    val events: List<MobileTagEvent>
)

@Serializable
data class DraftState(
    val sessionLabel: String,
    val sessionStartEpochMs: Long,
    val syncOffsetMs: Long,
    val noteDraft: String,
    val events: List<MobileTagEvent>,
    val activeContinuous: Map<String, Long>
)

private val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
}

@Composable
private fun TaggingScreen(context: Context) {
    val tags = remember {
        listOf(
            TagDefinition("Corner", false),
            TagDefinition("Punizione", false),
            TagDefinition("Rinvio", false),
            TagDefinition("Gol", false),
            TagDefinition("Cross", false),
            TagDefinition("Pressing", true),
            TagDefinition("Possesso", true),
            TagDefinition("Transizione", true)
        )
    }

    var sessionLabel by remember { mutableStateOf("Partita Test") }
    var syncOffsetText by remember { mutableStateOf("0") }
    var noteDraft by remember { mutableStateOf("") }
    var sessionStartEpochMs by remember { mutableStateOf(System.currentTimeMillis()) }
    val events = remember { mutableStateListOf<MobileTagEvent>() }
    val activeContinuous = remember { mutableStateMapOf<String, Long>() }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    fun persistDraft() {
        val draft = DraftState(
            sessionLabel = sessionLabel,
            sessionStartEpochMs = sessionStartEpochMs,
            syncOffsetMs = syncOffsetText.toLongOrNull() ?: 0L,
            noteDraft = noteDraft,
            events = events.toList(),
            activeContinuous = activeContinuous.toMap()
        )
        context.getSharedPreferences("tag_mobile_pref", Context.MODE_PRIVATE)
            .edit()
            .putString("draft_json", json.encodeToString(draft))
            .apply()
    }

    LaunchedEffect(Unit) {
        val saved = context.getSharedPreferences("tag_mobile_pref", Context.MODE_PRIVATE)
            .getString("draft_json", null)
            ?: return@LaunchedEffect
        runCatching { json.decodeFromString<DraftState>(saved) }
            .onSuccess { draft ->
                sessionLabel = draft.sessionLabel
                sessionStartEpochMs = draft.sessionStartEpochMs
                syncOffsetText = draft.syncOffsetMs.toString()
                noteDraft = draft.noteDraft
                events.clear()
                events.addAll(draft.events)
                activeContinuous.clear()
                activeContinuous.putAll(draft.activeContinuous)
            }
    }

    val createDocument = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val payload = pendingExportJson
        if (uri == null || payload.isNullOrBlank()) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                OutputStreamWriter(stream).use { writer ->
                    writer.write(payload)
                }
            }
        }.onSuccess {
            Toast.makeText(context, "Export completato", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, "Errore export: ${it.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun nowOffsetMs(): Long = System.currentTimeMillis() - sessionStartEpochMs

    fun addMarker(tag: String) {
        val t = nowOffsetMs()
        events.add(
            MobileTagEvent(
                id = UUID.randomUUID().toString(),
                tag = tag,
                type = "marker",
                startOffsetMs = t,
                endOffsetMs = t,
                note = noteDraft.takeIf { it.isNotBlank() },
                createdEpochMs = System.currentTimeMillis()
            )
        )
        noteDraft = ""
        persistDraft()
    }

    fun toggleContinuous(tag: String) {
        val currentStart = activeContinuous[tag]
        val now = nowOffsetMs()
        if (currentStart == null) {
            activeContinuous[tag] = now
        } else {
            activeContinuous.remove(tag)
            events.add(
                MobileTagEvent(
                    id = UUID.randomUUID().toString(),
                    tag = tag,
                    type = "interval",
                    startOffsetMs = currentStart,
                    endOffsetMs = now,
                    note = noteDraft.takeIf { it.isNotBlank() },
                    createdEpochMs = System.currentTimeMillis()
                )
            )
            noteDraft = ""
        }
        persistDraft()
    }

    fun resetSession() {
        sessionStartEpochMs = System.currentTimeMillis()
        activeContinuous.clear()
        events.clear()
        noteDraft = ""
        persistDraft()
    }

    fun exportJson() {
        // Close open intervals at current time to avoid losing active actions.
        val snapshotEvents = events.toMutableList()
        val now = nowOffsetMs()
        activeContinuous.forEach { (tag, start) ->
            snapshotEvents.add(
                MobileTagEvent(
                    id = UUID.randomUUID().toString(),
                    tag = tag,
                    type = "interval_open_closed_on_export",
                    startOffsetMs = start,
                    endOffsetMs = now,
                    note = "Chiuso automaticamente durante export",
                    createdEpochMs = System.currentTimeMillis()
                )
            )
        }
        val session = MobileTagSession(
            sessionLabel = sessionLabel.ifBlank { "Sessione Mobile" },
            createdEpochMs = System.currentTimeMillis(),
            sessionStartEpochMs = sessionStartEpochMs,
            syncOffsetMs = syncOffsetText.toLongOrNull() ?: 0L,
            events = snapshotEvents.sortedBy { it.startOffsetMs }
        )
        pendingExportJson = json.encodeToString(session)
        val safeName = session.sessionLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        createDocument.launch("${safeName}_${System.currentTimeMillis()}.json")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111317))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Analisi Tag Mobile (MVP)",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = sessionLabel,
            onValueChange = {
                sessionLabel = it
                persistDraft()
            },
            label = { Text("Nome sessione") }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                modifier = Modifier.weight(1f),
                value = syncOffsetText,
                onValueChange = {
                    syncOffsetText = it
                    persistDraft()
                },
                label = { Text("Offset sync ms") }
            )
            OutlinedTextField(
                modifier = Modifier.weight(2f),
                value = noteDraft,
                onValueChange = {
                    noteDraft = it
                    persistDraft()
                },
                label = { Text("Nota (opzionale)") }
            )
        }

        LazyVerticalGrid(
            modifier = Modifier.weight(1f),
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tags) { tag ->
                val isActive = activeContinuous.containsKey(tag.name)
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) Color(0xFF155724) else Color(0xFF222831)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tag.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = {
                                if (tag.isContinuous) toggleContinuous(tag.name)
                                else addMarker(tag.name)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (tag.isContinuous) {
                                    if (isActive) "STOP" else "START"
                                } else {
                                    "TAG"
                                }
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "Eventi registrati: ${events.size} | Intervalli aperti: ${activeContinuous.size}",
            color = Color(0xFFD0D7DE)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(modifier = Modifier.weight(1f), onClick = { exportJson() }) {
                Text("EXPORT JSON")
            }
            Button(modifier = Modifier.weight(1f), onClick = { resetSession() }) {
                Text("NUOVA SESSIONE")
            }
        }
    }
}
