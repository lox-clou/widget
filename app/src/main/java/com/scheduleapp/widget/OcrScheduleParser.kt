package com.scheduleapp.widget

import com.google.mlkit.vision.text.Text
import kotlin.math.abs

/**
 * Очень простой эвристический разбор таблицы расписания с фото:
 * - ищем в тексте названия/сокращения дней недели -> это заголовки колонок
 * - ищем шаблон "ЧЧ:ММ-ЧЧ:ММ" -> это строки (время урока)
 * - весь остальной текст приписываем ближайшей колонке/строке по координатам
 *
 * Это не идеальный OCR таблиц, а практичный помощник: он должен правильно
 * разобрать чёткое прямое фото табличного расписания, а неточности потом
 * можно поправить вручную в списке уроков.
 */
object OcrScheduleParser {

    private data class Line(val text: String, val cx: Float, val cy: Float, val top: Float)

    private val dayPatterns = listOf(
        1 to listOf("понедельник", "пн"),
        2 to listOf("вторник", "вт"),
        3 to listOf("среда", "ср"),
        4 to listOf("четверг", "чт"),
        5 to listOf("пятница", "пт"),
        6 to listOf("суббота", "сб"),
        7 to listOf("воскресенье", "вс")
    )

    private val timeRegex = Regex("(\\d{1,2})[:.](\\d{2})\\s*[-–—]\\s*(\\d{1,2})[:.](\\d{2})")
    private val pureNumberRegex = Regex("^\\d{1,2}$")
    private val skipWords = setOf("завтрак", "обед", "перемена", "расписание", "время")

    fun parse(visionText: Text): List<Lesson> {
        val lines = mutableListOf<Line>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                lines.add(
                    Line(
                        text = line.text.trim(),
                        cx = box.exactCenterX(),
                        cy = box.exactCenterY(),
                        top = box.top.toFloat()
                    )
                )
            }
        }
        if (lines.isEmpty()) return emptyList()

        // 1. Колонки (дни недели)
        data class Column(val day: Int, val cx: Float)
        val columns = mutableListOf<Column>()
        val usedAsColumnHeader = mutableSetOf<Line>()
        for (line in lines) {
            val normalized = line.text.lowercase().trim(' ', '.', ',')
            for ((day, variants) in dayPatterns) {
                if (variants.any { normalized == it || normalized.startsWith(it) }) {
                    // игнорируем короткие случайные совпадения (например "пт." где это не день)
                    if (normalized.length in 2..14) {
                        columns.add(Column(day, line.cx))
                        usedAsColumnHeader.add(line)
                        break
                    }
                }
            }
        }
        if (columns.isEmpty()) return emptyList()
        columns.sortBy { it.cx }

        // 2. Строки (время урока)
        data class Row(val start: String, val end: String, val cy: Float)
        val rows = mutableListOf<Row>()
        val usedAsTimeRow = mutableSetOf<Line>()
        for (line in lines) {
            val match = timeRegex.find(line.text) ?: continue
            val (h1, m1, h2, m2) = match.destructured
            val start = String.format("%02d:%02d", h1.toInt(), m1.toInt())
            val end = String.format("%02d:%02d", h2.toInt(), m2.toInt())
            rows.add(Row(start, end, line.cy))
            usedAsTimeRow.add(line)
        }
        if (rows.isEmpty()) return emptyList()
        rows.sortBy { it.cy }

        val avgColGap = if (columns.size > 1)
            (columns.last().cx - columns.first().cx) / (columns.size - 1) else 300f
        val avgRowGap = if (rows.size > 1)
            (rows.last().cy - rows.first().cy) / (rows.size - 1) else 300f

        val colThreshold = avgColGap * 0.65f
        val rowThreshold = avgRowGap * 0.65f

        // 3. Остальной текст раскладываем по ячейкам (колонка, строка)
        val cells = linkedMapOf<Pair<Int, Int>, MutableList<Line>>()
        for (line in lines) {
            if (line in usedAsColumnHeader || line in usedAsTimeRow) continue
            val normalized = line.text.lowercase().trim()
            if (normalized.isEmpty()) continue
            if (pureNumberRegex.matches(normalized)) continue
            if (skipWords.any { normalized == it || normalized.startsWith(it) }) continue

            val nearestCol = columns.minByOrNull { abs(it.cx - line.cx) } ?: continue
            if (abs(nearestCol.cx - line.cx) > colThreshold) continue

            val nearestRowIdx = rows.indices.minByOrNull { abs(rows[it].cy - line.cy) } ?: continue
            if (abs(rows[nearestRowIdx].cy - line.cy) > rowThreshold) continue

            val key = columns.indexOf(nearestCol) to nearestRowIdx
            cells.getOrPut(key) { mutableListOf() }.add(line)
        }

        val result = mutableListOf<Lesson>()
        for ((key, cellLines) in cells) {
            val (colIdx, rowIdx) = key
            val name = cellLines.sortedBy { it.top }.joinToString(" ") { it.text }.trim()
            if (name.isEmpty()) continue
            val column = columns[colIdx]
            val row = rows[rowIdx]
            result.add(Lesson(name = name, startTime = row.start, endTime = row.end, day = column.day))
        }
        return result
    }
}
