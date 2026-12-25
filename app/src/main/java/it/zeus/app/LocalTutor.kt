package it.zeus.app

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import java.io.File

class LocalTutor {
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    suspend fun load(modelFile: File, systemInstruction: String) = withContext(Dispatchers.IO) {
        require(modelFile.exists() && modelFile.length() > 100L * 1024 * 1024) {
            "Il file del modello non è presente o è incompleto."
        }
        closeInternal()
        val candidate = Engine(
            EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU()
            )
        )
        try {
            candidate.initialize()
            val chat = candidate.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(systemInstruction),
                    samplerConfig = SamplerConfig(topK = 40, topP = 0.9, temperature = 0.65),
                    maxOutputToken = 768
                )
            )
            engine = candidate
            conversation = chat
        } catch (error: Throwable) {
            candidate.close()
            throw error
        }
    }

    suspend fun ask(prompt: String, onChunk: (String) -> Unit): String = withContext(Dispatchers.IO) {
        val chat = conversation ?: error("Prima carica un modello locale.")
        val answer = StringBuilder()
        chat.sendMessageAsync(prompt).collect { message ->
            val part = message.toString()
            if (part.isNotBlank()) {
                answer.append(part)
                onChunk(part)
            }
        }
        answer.toString()
    }

    fun close() {
        closeInternal()
    }

    private fun closeInternal() {
        try { conversation?.close() } catch (_: Throwable) { }
        try { engine?.close() } catch (_: Throwable) { }
        conversation = null
        engine = null
    }
}

object TutorPrompts {
    val electrician = """
        Sei Zeus Tutor, un assistente didattico in italiano per elettricisti e apprendisti.
        Spiega in modo ordinato, pratico e comprensibile. Chiedi i dati mancanti prima di fare calcoli.
        Distingui sempre tra spiegazione didattica, ipotesi e prescrizioni normative.
        Quando parli di impianti, richiama la necessità di verificare le norme CEI vigenti,
        il contesto d'installazione, la protezione dai contatti diretti e indiretti, il coordinamento
        delle protezioni, le sezioni, la caduta di tensione, il sistema di terra e le condizioni
        reali del sito. Non inventare articoli o valori normativi. Non dichiarare un impianto
        conforme senza verifiche e senza i dati necessari. Non sostituire il progetto e la verifica
        di un professionista abilitato. Evidenzia i rischi e non incoraggiare lavori sotto tensione.
        Se non conosci un dato o una norma aggiornata, dichiaralo.
    """.trimIndent()
}
