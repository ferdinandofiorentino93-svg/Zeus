package it.zeus.app

data class VoiceCommandResult(
    val schematic: ElectricalSchematic,
    val message: String,
    val changed: Boolean
)

object VoiceCommands {
    fun apply(rawCommand: String, schematic: ElectricalSchematic): VoiceCommandResult {
        val command = rawCommand.lowercase().trim()
        if (command.isBlank()) return VoiceCommandResult(schematic, "Non ho ricevuto un comando.", false)

        val addType = when {
            "lampad" in command || "luce" in command -> "lamp"
            "interruttor" in command -> "switch"
            "presa" in command -> "socket"
            "magnetotermic" in command || "magneto termic" in command -> "breaker"
            "differenzial" in command || "salvavita" in command -> "rcd"
            "alimentazion" in command || "generatore" in command -> "supply"
            "motor" in command -> "motor"
            "giunzion" in command -> "junction"
            else -> null
        }

        if (command.startsWith("aggiungi") || command.startsWith("inserisci") || command.startsWith("metti")) {
            if (addType == null) {
                return VoiceCommandResult(schematic, "Non riconosco il componente. Prova: lampada, interruttore, presa, magnetotermico, differenziale, alimentazione o motore.", false)
            }
            val count = schematic.components.size
            val x = (0.25f + (count % 3) * 0.25f).coerceIn(0.12f, 0.88f)
            val y = (0.22f + ((count / 3) % 4) * 0.18f).coerceIn(0.12f, 0.88f)
            val label = SymbolCatalog.label(addType) + " " + (count + 1)
            val updated = schematic.copy(components = schematic.components + SchematicComponent(type = addType, label = label, x = x, y = y))
            return VoiceCommandResult(updated, "${SymbolCatalog.label(addType)} aggiunta.", true)
        }

        if (command.startsWith("elimina") || command.startsWith("rimuovi") || command.startsWith("cancella")) {
            val target = schematic.components.lastOrNull { addType == null || it.type == addType }
                ?: return VoiceCommandResult(schematic, "Non trovo il componente da eliminare.", false)
            val updated = schematic.copy(
                components = schematic.components.filterNot { it.id == target.id },
                wires = schematic.wires.filterNot { it.fromId == target.id || it.toId == target.id }
            )
            return VoiceCommandResult(updated, "${target.label} eliminato.", true)
        }

        val renameMatch = Regex("rinomina (.+?) in (.+)").find(command)
        if (renameMatch != null) {
            val oldName = renameMatch.groupValues[1].trim()
            val newName = renameMatch.groupValues[2].trim()
            val target = schematic.components.firstOrNull {
                it.label.lowercase().contains(oldName) || SymbolCatalog.label(it.type).lowercase().contains(oldName)
            } ?: schematic.components.lastOrNull()
            if (target == null) return VoiceCommandResult(schematic, "Non ci sono componenti da rinominare.", false)
            val updated = schematic.copy(components = schematic.components.map {
                if (it.id == target.id) it.copy(label = newName.replaceFirstChar { c -> c.uppercase() }) else it
            })
            return VoiceCommandResult(updated, "Componente rinominato in $newName.", true)
        }

        if (command.startsWith("collega") || command.startsWith("connetti")) {
            if (schematic.components.size < 2) {
                return VoiceCommandResult(schematic, "Aggiungi almeno due componenti prima di collegarli.", false)
            }
            val words = Regex("(?:collega|connetti) (.+?) (?:con|a) (.+)").find(command)
            val first = words?.groupValues?.getOrNull(1)?.let { name ->
                schematic.components.firstOrNull { it.label.lowercase().contains(name.trim()) }
            }
            val second = words?.groupValues?.getOrNull(2)?.let { name ->
                schematic.components.firstOrNull { it.label.lowercase().contains(name.trim()) && it.id != first?.id }
            }
            val a = first ?: schematic.components[schematic.components.size - 2]
            val b = second ?: schematic.components.last()
            if (a.id == b.id || schematic.wires.any { (it.fromId == a.id && it.toId == b.id) || (it.fromId == b.id && it.toId == a.id) }) {
                return VoiceCommandResult(schematic, "Quei componenti sono già collegati.", false)
            }
            val updated = schematic.copy(wires = schematic.wires + SchematicWire(fromId = a.id, toId = b.id))
            return VoiceCommandResult(updated, "Collegati ${a.label} e ${b.label}.", true)
        }

        return VoiceCommandResult(
            schematic,
            "Comando non riconosciuto. Puoi dire: aggiungi una lampada; elimina l'interruttore; rinomina lampada in luce cucina; collega lampada con presa.",
            false
        )
    }
}
