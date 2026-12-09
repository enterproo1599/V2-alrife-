package com.example.domain.parser

import com.example.domain.model.ChainageEngine
import com.example.domain.model.RequestStatus
import com.example.domain.model.SectionStatus
import java.util.Locale

data class ParsedWhatsAppEntry(
    val sender: String,
    val workDate: String,
    val companyName: String,
    val assetCode: String,
    val workItemKey: String,
    val fromM: Long,
    val toM: Long,
    val isBasin: Boolean = false,
    val zone: String = "",
    val basinNumbers: List<String> = emptyList(),
    val status: String,
    val requestStatus: String,
    val note: String,
    val confidence: String,
    val rawMessage: String
)

/**
 * Parses exported WhatsApp .txt chats (Arabic & English dates) matching real site receipts:
 * - "٢٦‏/٩‏/٢٠٢٦، ٧:٥٠ م - م كريم: استلام قطاع زلطية أولي SR10 / من 500+0 ل 000+1 / الخليج"
 * - "٢٨‏/٩‏/٢٠٢٦، ٨:٢٢ م - En Amr Hussine: شركة الخليج / استلام قطاع (-0.25) / 0+940 إلى 1+020 / طريق MR2"
 * - "٢٧‏/٩‏/٢٠٢٦، ١١:١٢ م - م كريم: تم استلام احواض 1-2-3 zone293 / العلا"
 */
object WhatsAppChatParser {

    // Match start of a WhatsApp message line (Arabic or English digits, date + time + " - Sender: ")
    private val MSG_HEADER_REGEX = Regex(
        """^[\u200E\u200F]*([0-9٠-٩]{1,2}[/\-][0-9٠-٩]{1,2}[/\-][0-9٠-٩]{2,4})[,،\s]+([0-9٠-٩]{1,2}:[0-9٠-٩]{2}(?:\s*[صمAPap][Mm]?)?)\s*-\s*([^:]+):\s*(.*)$"""
    )

    private val ROAD_REGEX = Regex(
        """\b((?:MR|SR|RD)\s*-?\s*\d+(?:\s*LINK\s*\d+)?|LINK\s*\d+)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CHAINAGE_RANGE_REGEX = Regex(
        """(?:من\s*)?([0-9٠-٩]+(?:\+[0-9٠-٩]+)?)\s*(?:إلى|الى|لـ|ل|-|–|to)\s*([0-9٠-٩]+(?:\+[0-9٠-٩]+)?)""",
        RegexOption.IGNORE_CASE
    )

    private val BASIN_REGEX = Regex(
        """(?:احواض|أحواض|حوض)\s*([0-9٠-٩\-،,\s]+).*?(zone\s*[0-9٠-٩]+)?""",
        RegexOption.IGNORE_CASE
    )

    fun parseChatText(rawText: String): List<ParsedWhatsAppEntry> {
        val grouped = mutableListOf<Triple<String, String, StringBuilder>>()
        for (rawLine in rawText.lines()) {
            val cleanLine = rawLine.replace("\u200E", "").replace("\u200F", "").trim()
            if (cleanLine.isBlank()) continue
            val m = MSG_HEADER_REGEX.find(cleanLine)
            if (m != null) {
                val dateStr = normalizeDate(m.groupValues[1])
                val sender = m.groupValues[3].trim()
                val body = m.groupValues[4].trim()
                grouped.add(Triple(dateStr, sender, StringBuilder(body)))
            } else if (grouped.isNotEmpty()) {
                grouped.last().third.append("\n").append(cleanLine)
            } else {
                // Direct single pasted message without timestamp header
                grouped.add(Triple(todayFallback(), "رسالة مباشرة", StringBuilder(cleanLine)))
            }
        }

        return grouped.mapNotNull { (dateStr, sender, sb) ->
            parseSingleMessage(dateStr, sender, sb.toString().trim())
        }
    }

    private fun parseSingleMessage(dateStr: String, sender: String, body: String): ParsedWhatsAppEntry? {
        if (body.isBlank() || body.contains("لقد حذفت") || body.contains("الرسائل والمكالمات مشفرة")) {
            return null
        }
        val norm = ChainageEngine.normalizeArabicText(body)
        val hasReceiptKeywords = norm.contains("استلام") || norm.contains("قطاع") ||
            norm.contains("فرمه") || norm.contains("زلط") || norm.contains("حوض") ||
            norm.contains("احواض") || ROAD_REGEX.containsMatchIn(body)
        if (!hasReceiptKeywords) return null

        val isRejected = norm.contains("عدم استلام") || norm.contains("تم الرفض") ||
            norm.contains("مرفوض") || norm.contains("تعديل")
        val isMaint = norm.contains("صيانه")
        val isDeliveredOnly = norm.contains("تشوين") || norm.contains("توريد")

        val status = when {
            isRejected -> SectionStatus.NEEDS_FIX.key
            isMaint -> SectionStatus.MAINTENANCE.key
            isDeliveredOnly -> SectionStatus.DELIVERED_ONLY.key
            else -> SectionStatus.DONE.key
        }
        val reqStatus = when {
            isRejected -> RequestStatus.REJECTED.key
            else -> RequestStatus.ACCEPTED.key
        }

        val workItemKey = detectWorkItemKey(body, norm)
        val company = detectCompany(body)
        val note = extractNotes(body)

        // Check Basin message first
        val basinMatch = BASIN_REGEX.find(body)
        if (basinMatch != null && !ROAD_REGEX.containsMatchIn(body)) {
            val nums = ChainageEngine.toWesternDigits(basinMatch.groupValues[1])
                .split(Regex("[-،,\\s]+"))
                .filter { it.isNotBlank() }
            val zone = ChainageEngine.toWesternDigits(basinMatch.groupValues[2]).trim().uppercase()
            val count = nums.size.coerceAtLeast(1)
            return ParsedWhatsAppEntry(
                sender = sender,
                workDate = dateStr,
                companyName = company,
                assetCode = if (zone.isNotBlank()) "BASIN-$zone" else "BASINS",
                workItemKey = "cut",
                fromM = 0L,
                toM = count.toLong(),
                isBasin = true,
                zone = zone,
                basinNumbers = nums,
                status = status,
                requestStatus = reqStatus,
                note = note.ifBlank { "أحواض: ${nums.joinToString(",")} $zone" },
                confidence = if (company != "غير محدد") "high" else "medium",
                rawMessage = body
            )
        }

        // Road & Chainage message
        val roadMatch = ROAD_REGEX.find(body) ?: return null
        val assetCode = ChainageEngine.normalizeRoadCode(roadMatch.groupValues[1])

        val rangeMatch = CHAINAGE_RANGE_REGEX.find(body) ?: return null
        val m1 = ChainageEngine.parseChainageToMeters(rangeMatch.groupValues[1]) ?: return null
        val m2 = ChainageEngine.parseChainageToMeters(rangeMatch.groupValues[2]) ?: return null
        val fromM = minOf(m1, m2)
        val toM = maxOf(m1, m2)
        if (toM <= fromM) return null

        val confidence = when {
            company == "غير محدد" -> "review_company"
            workItemKey == "other" -> "review_layer"
            else -> "high"
        }

        return ParsedWhatsAppEntry(
            sender = sender,
            workDate = dateStr,
            companyName = company,
            assetCode = assetCode,
            workItemKey = workItemKey,
            fromM = fromM,
            toM = toM,
            isBasin = false,
            status = status,
            requestStatus = reqStatus,
            note = note,
            confidence = confidence,
            rawMessage = body
        )
    }

    private fun detectWorkItemKey(raw: String, norm: String): String {
        val negMatch = Regex("""\(-\s*\d+(?:\.\d+)?\)""").find(ChainageEngine.toWesternDigits(raw))
        if (negMatch != null || norm.contains("ردم")) return "fill"
        return when {
            norm.contains("زلطيه ثان") || norm.contains("زلطية ثان") || norm.contains("g2") -> "g2"
            norm.contains("زلطيه اول") || norm.contains("زلطية اول") || norm.contains("g1") -> "g1"
            norm.contains("فرمه") || norm.contains("5.-") || norm.contains("form") -> "form"
            norm.contains("قطع") || norm.contains("حفر") -> "cut"
            norm.contains("مساحه") -> "survey_handover"
            norm.contains("صيانه") -> "maint"
            else -> "form"
        }
    }

    private fun detectCompany(body: String): String {
        val lines = body.lines().map { it.trim() }.filter { it.isNotBlank() }
        for (line in lines) {
            val resolved = ChainageEngine.normalizeCompanyName(line)
            if (resolved != line && resolved != "غير محدد") return resolved
        }
        for (line in lines.reversed()) {
            if (line.contains("شركة") || line.contains("شركه")) {
                return ChainageEngine.normalizeCompanyName(line)
            }
        }
        return ChainageEngine.normalizeCompanyName(lines.lastOrNull().orEmpty())
    }

    private fun extractNotes(body: String): String {
        val noteLines = body.lines().filter {
            it.contains("ملاحظ") || it.contains("الرفض") || it.contains("قطع على")
        }
        return noteLines.joinToString(" | ") {
            it.replace("📌", "").replace("ملاحظات:", "").trim()
        }
    }

    private fun normalizeDate(rawDate: String): String {
        val western = ChainageEngine.toWesternDigits(rawDate).trim()
        val parts = western.split("/", "-").mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) return western
        val (p1, p2, p3) = parts
        val year = if (p3 < 100) 2000 + p3 else p3
        // Handle both DD/MM/YYYY (Arabic WhatsApp) and M/D/YY (English WhatsApp)
        val (day, month) = if (p2 > 12) p2 to p1 else p1 to p2
        return String.format(Locale.US, "%04d-%02d-%02d", year, month.coerceIn(1, 12), day.coerceIn(1, 31))
    }

    private fun todayFallback(): String {
        val cal = java.util.Calendar.getInstance()
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }
}
