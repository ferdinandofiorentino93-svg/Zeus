package it.zeus.app

import android.content.Context
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.util.UUID
import kotlin.math.min

data class SchematicComponent(
    val id: String = UUID.randomUUID().toString(),
    val type: String,
    val label: String,
    val x: Float,
    val y: Float
)

data class SchematicWire(
    val id: String = UUID.randomUUID().toString(),
    val fromId: String,
    val toId: String
)

data class ElectricalSchematic(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Nuovo schema",
    val description: String = "",
    val components: List<SchematicComponent> = emptyList(),
    val wires: List<SchematicWire> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

object SymbolCatalog {
    val symbols = listOf(
        "lamp" to "Lampada",
        "switch" to "Interruttore",
        "socket" to "Presa",
        "breaker" to "Magnetotermico",
        "rcd" to "Differenziale",
        "supply" to "Alimentazione",
        "motor" to "Motore",
        "junction" to "Giunzione"
    )
    fun label(type: String): String = symbols.firstOrNull { it.first == type }?.second ?: type
}

object SchematicStore {
    private fun directory(context: Context) =
        File(context.filesDir, "schematics").apply { mkdirs() }

    fun loadAll(context: Context): List<ElectricalSchematic> {
        return directory(context).listFiles { file -> file.extension == "json" }
            ?.mapNotNull { file ->
                try { fromJson(JSONObject(file.readText())) } catch (_: Throwable) { null }
            }
            ?.sortedByDescending { it.updatedAt }
            ?: emptyList()
    }

    fun save(context: Context, schematic: ElectricalSchematic) {
        val updated = schematic.copy(updatedAt = System.currentTimeMillis())
        File(directory(context), "${updated.id}.json").writeText(toJson(updated).toString())
    }

    fun delete(context: Context, schematic: ElectricalSchematic) {
        File(directory(context), "${schematic.id}.json").delete()
    }

    private fun toJson(s: ElectricalSchematic) = JSONObject().apply {
        put("id", s.id)
        put("title", s.title)
        put("description", s.description)
        put("updatedAt", s.updatedAt)
        put("components", JSONArray().apply {
            s.components.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("type", c.type); put("label", c.label)
                    put("x", c.x.toDouble()); put("y", c.y.toDouble())
                })
            }
        })
        put("wires", JSONArray().apply {
            s.wires.forEach { w ->
                put(JSONObject().apply {
                    put("id", w.id); put("fromId", w.fromId); put("toId", w.toId)
                })
            }
        })
    }

    private fun fromJson(json: JSONObject): ElectricalSchematic {
        val components = buildList {
            val array = json.optJSONArray("components") ?: JSONArray()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(
                    SchematicComponent(
                        id = item.optString("id", UUID.randomUUID().toString()),
                        type = item.optString("type", "lamp"),
                        label = item.optString("label", "Componente"),
                        x = item.optDouble("x", 0.5).toFloat(),
                        y = item.optDouble("y", 0.5).toFloat()
                    )
                )
            }
        }
        val wires = buildList {
            val array = json.optJSONArray("wires") ?: JSONArray()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(
                    SchematicWire(
                        id = item.optString("id", UUID.randomUUID().toString()),
                        fromId = item.optString("fromId"),
                        toId = item.optString("toId")
                    )
                )
            }
        }
        return ElectricalSchematic(
            id = json.optString("id", UUID.randomUUID().toString()),
            title = json.optString("title", "Schema"),
            description = json.optString("description", ""),
            components = components,
            wires = wires,
            updatedAt = json.optLong("updatedAt", System.currentTimeMillis())
        )
    }
}

object SchematicPdf {
    fun write(schematic: ElectricalSchematic, output: OutputStream) {
        val document = PdfDocument()
        val page = document.startPage(PdfDocument.PageInfo.Builder(842, 595, 1).create())
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 30, 48); textSize = 25f; typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(70, 82, 98); textSize = 11f
        }
        canvas.drawText(schematic.title, 38f, 42f, titlePaint)
        canvas.drawText("Zeus · schema elettrico di lavoro", 38f, 62f, bodyPaint)
        canvas.drawText("Componenti: ${schematic.components.size}    Collegamenti: ${schematic.wires.size}", 38f, 82f, bodyPaint)

        val left = 38f
        val top = 108f
        val width = 766f
        val height = 425f
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(232, 237, 243); strokeWidth = 0.8f
        }
        var gx = left
        while (gx <= left + width) {
            canvas.drawLine(gx, top, gx, top + height, gridPaint)
            gx += 20f
        }
        var gy = top
        while (gy <= top + height) {
            canvas.drawLine(left, gy, left + width, gy, gridPaint)
            gy += 20f
        }

        val byId = schematic.components.associateBy { it.id }
        val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 115, 150); strokeWidth = 2.4f; style = Paint.Style.STROKE
        }
        schematic.wires.forEach { wire ->
            val a = byId[wire.fromId]
            val b = byId[wire.toId]
            if (a != null && b != null) {
                val x1 = left + a.x.coerceIn(0f, 1f) * width
                val y1 = top + a.y.coerceIn(0f, 1f) * height
                val x2 = left + b.x.coerceIn(0f, 1f) * width
                val y2 = top + b.y.coerceIn(0f, 1f) * height
                val path = Path().apply {
                    moveTo(x1, y1); lineTo((x1 + x2) / 2f, y1); lineTo((x1 + x2) / 2f, y2); lineTo(x2, y2)
                }
                canvas.drawPath(path, wirePaint)
            }
        }
        schematic.components.forEach { component ->
            val x = left + component.x.coerceIn(0f, 1f) * width
            val y = top + component.y.coerceIn(0f, 1f) * height
            drawSymbol(canvas, x, y, component.type, component.label, min(width, height) / 42f)
        }

        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 9f }
        canvas.drawText("Documento di supporto: verificare progetto, dimensionamenti e norme CEI applicabili prima dell'esecuzione.", 38f, 570f, footer)
        document.finishPage(page)
        document.writeTo(output)
        document.close()
    }

    private fun drawSymbol(canvas: AndroidCanvas, x: Float, y: Float, type: String, label: String, scale: Float) {
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 42, 63); strokeWidth = 2.2f; style = Paint.Style.STROKE
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 42, 63); textSize = 11f; textAlign = Paint.Align.CENTER
        }
        val r = 11f * scale.coerceIn(0.8f, 1.4f)
        when (type) {
            "lamp" -> {
                canvas.drawCircle(x, y, r, line)
                canvas.drawLine(x - r * .55f, y - r * .55f, x + r * .55f, y + r * .55f, line)
                canvas.drawLine(x + r * .55f, y - r * .55f, x - r * .55f, y + r * .55f, line)
            }
            "switch" -> {
                canvas.drawCircle(x - r, y, 2.5f, line); canvas.drawCircle(x + r, y, 2.5f, line)
                canvas.drawLine(x - r, y, x + r * .55f, y - r, line)
            }
            "socket" -> {
                canvas.drawCircle(x, y, r, line)
                canvas.drawCircle(x - r * .3f, y, 2f, line); canvas.drawCircle(x + r * .3f, y, 2f, line)
            }
            "breaker", "rcd" -> {
                canvas.drawRect(x - r * 1.2f, y - r, x + r * 1.2f, y + r, line)
                canvas.drawLine(x - r * .5f, y + r * .35f, x + r * .5f, y - r * .35f, line)
            }
            "supply" -> {
                canvas.drawCircle(x, y, r, line)
                canvas.drawLine(x - r * .4f, y, x + r * .4f, y, line)
                canvas.drawLine(x, y - r * .4f, x, y + r * .4f, line)
            }
            "motor" -> {
                canvas.drawCircle(x, y, r, line)
                canvas.drawText("M", x, y + 4f, text)
            }
            else -> canvas.drawCircle(x, y, 4f, line)
        }
        canvas.drawText(label.take(24), x, y + r + 15f, text)
    }
}
