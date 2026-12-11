package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.AgronomyAdvisor
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.TempUnit
import com.example.localization.AppStrings
import com.example.localization.EnglishStrings
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SoilReportExporter {

    fun buildCsvContent(plot: SoilPlot?, readings: List<SensorReading>): String {
        val sb = StringBuilder()
        sb.appendLine("Timestamp,Plot,Source,Humidity(%),Temperature(C),pH,Nitrogen(mg/kg),Phosphorus(mg/kg),Potassium(mg/kg),Note")
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        readings.forEach { r ->
            val dateStr = r.createdAt?.toDate()?.let { fmt.format(it) } ?: ""
            val safeNote = (r.note ?: "").replace("\"", "\"\"")
            val safePlot = (plot?.name ?: r.plotId).replace("\"", "\"\"")
            sb.appendLine(
                "\"$dateStr\",\"$safePlot\",\"${r.resolvedSource().label}\"," +
                    "${String.format(Locale.US, "%.1f", r.moisturePercent)}," +
                    "${String.format(Locale.US, "%.1f", r.temperatureC)}," +
                    "${String.format(Locale.US, "%.2f", r.ph)}," +
                    "${r.nitrogenPpm.toInt()},${r.phosphorusPpm.toInt()},${r.potassiumPpm.toInt()},\"$safeNote\""
            )
        }
        return sb.toString()
    }

    fun exportCsv(
        context: Context,
        plot: SoilPlot?,
        readings: List<SensorReading>
    ): Result<Uri> = runCatching {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "soilsense_${plot?.id ?: "all"}_${System.currentTimeMillis()}.csv")
        file.writeText(buildCsvContent(plot, readings))
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun exportSoilHealthPdf(
        context: Context,
        farmName: String,
        plot: SoilPlot,
        readings: List<SensorReading>,
        tempUnit: TempUnit,
        strings: AppStrings = EnglishStrings
    ): Result<Uri> = runCatching {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val headerPaint = Paint().apply {
            color = Color.rgb(46, 125, 79)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, 595f, 110f, headerPaint)

        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 24f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(231, 244, 234)
            textSize = 13f
            isAntiAlias = true
        }
        canvas.drawText("SoilSense — Soil Health Report", 36f, 48f, titlePaint)
        val dateLabel = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(Date())
        canvas.drawText("${farmName.ifBlank { "SoilSense Farm" }}  |  $dateLabel", 36f, 78f, subtitlePaint)

        val sectionPaint = Paint().apply {
            color = Color.rgb(24, 39, 29)
            textSize = 16f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(55, 71, 61)
            textSize = 12.5f
            isAntiAlias = true
        }

        var y = 148f
        canvas.drawText("Plot: ${plot.name} (${plot.cropType})", 36f, y, sectionPaint)
        y += 22f
        canvas.drawText("Soil: ${plot.resolvedSoilType().label}  •  Area: ${plot.areaSqm.toInt()} m²  •  Targets: ${plot.moistureMin.toInt()}-${plot.moistureMax.toInt()}% humidity, pH ${plot.phMin}-${plot.phMax}", 36f, y, bodyPaint)
        y += 32f

        val latest = readings.firstOrNull()
        if (latest != null) {
            val health = AgronomyAdvisor.overallHealth(plot, latest, strings)
            canvas.drawText("Overall Soil Condition: ${health.grade} — ${health.summary}", 36f, y, sectionPaint)
            y += 26f
            canvas.drawText("Latest Reading (${latest.resolvedSource().label}):", 36f, y, bodyPaint)
            y += 20f
            canvas.drawText("  • Soil Humidity: ${String.format(Locale.US, "%.1f", latest.moisturePercent)}%", 36f, y, bodyPaint)
            y += 18f
            canvas.drawText("  • Soil pH: ${String.format(Locale.US, "%.2f", latest.ph)}", 36f, y, bodyPaint)
            y += 18f
            canvas.drawText("  • Soil Temperature: ${tempUnit.format(latest.temperatureC)}", 36f, y, bodyPaint)
            y += 18f
            canvas.drawText("  • Nutrients (NPK): N ${latest.nitrogenPpm.toInt()}  |  P ${latest.phosphorusPpm.toInt()}  |  K ${latest.potassiumPpm.toInt()} mg/kg", 36f, y, bodyPaint)
            y += 32f

            canvas.drawText("Summary across ${readings.size} reading(s):", 36f, y, sectionPaint)
            y += 22f
            val avgPh = readings.map { it.ph }.average()
            val avgHum = readings.map { it.moisturePercent }.average()
            val avgTemp = readings.map { it.temperatureC }.average()
            canvas.drawText("  • Avg pH: ${String.format(Locale.US, "%.2f", avgPh)}   • Avg Humidity: ${avgHum.toInt()}%   • Avg Temp: ${tempUnit.format(avgTemp)}", 36f, y, bodyPaint)
            y += 32f

            canvas.drawText("Agronomy Recommendations:", 36f, y, sectionPaint)
            y += 22f
            AgronomyAdvisor.evaluate(plot, latest, strings).forEach { tip ->
                if (y < 780f) {
                    canvas.drawText("• ${tip.title}: ${tip.detail.take(88)}", 36f, y, bodyPaint)
                    y += 18f
                    if (tip.detail.length > 88) {
                        canvas.drawText("  ${tip.detail.drop(88).take(88)}", 36f, y, bodyPaint)
                        y += 18f
                    }
                }
            }
        } else {
            canvas.drawText("No sensor readings recorded yet for this plot.", 36f, y, bodyPaint)
        }

        document.finishPage(page)
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val pdfFile = File(exportDir, "soilsense_report_${plot.id}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(pdfFile).use { out -> document.writeTo(out) }
        document.close()
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
    }

    fun shareFile(context: Context, uri: Uri, mimeType: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
