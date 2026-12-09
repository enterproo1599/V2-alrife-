package com.example.domain.model

import java.security.MessageDigest
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin engineering engine for:
 * - Chainage parsing ("7+280", "7280", Arabic-Indic, RTL-flipped "500+0")
 * - Interval union (prevents double counting overlapping sections)
 * - Overlap detection & 1-tap merge / split
 * - Arabic normalization & Company alias canonicalization
 * - Weighted progress calculation (independent of Excel #REF! errors)
 */
object ChainageEngine {

    private val ARABIC_DIGITS = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9'
    )

    val DEFAULT_ROAD_WORK_ITEMS = listOf(
        WorkItemSpec("survey_handover", "تسليم مساحة", "linear_m", 5.0, "#64748B"),
        WorkItemSpec("natural_ground", "تسليم أرض طبيعية", "linear_m", 5.0, "#0EA5E9"),
        WorkItemSpec("cut", "حفر (م3)", "volume_m3", 30.0, "#8B5CF6"),
        WorkItemSpec("fill", "ردم (م3)", "volume_m3", 30.0, "#F97316"),
        WorkItemSpec("form", "فرمة (Subgrade)", "linear_m", 10.0, "#2563EB"),
        WorkItemSpec("g1", "زلطية أولى (G1)", "linear_m", 5.0, "#D97706"),
        WorkItemSpec("g2", "زلطية ثانية (G2)", "linear_m", 10.0, "#059669"),
        WorkItemSpec("maint", "صيانة الطبقات", "linear_m", 5.0, "#7C3AED")
    )

    val DEFAULT_COMPANY_ALIASES: Map<String, List<String>> = mapOf(
        "ام تي ناشيونال" to listOf("ام تي", "ام تى", "ام تى ناشيونال", "إم بي ناشيونال", "إم إن ناشيونال", "م ت ناشيونال", "أبناء سرور", "ابناء سرور", "ام بى", "mt"),
        "الأندلس" to listOf("الاندلس", "الأندلس للمقاولات", "شركة الاندلس", "شركة الأندلس للمقاولات العمومية والتوريدات"),
        "فادماك" to listOf("فادماج", "شركة فادماك", "شركة فادماج"),
        "الفرماوي" to listOf("الفراماوي", "الفرماوى", "الفراماوى", "شركة الفرماوى"),
        "الخليج" to listOf("شركة الخليج", "خليج"),
        "سيفن ستار" to listOf("7 ستار", "7star", "سيفين ستار"),
        "المصرية" to listOf("المصريه", "الشركة المصرية"),
        "الفتح" to listOf("شركة الفتح"),
        "العلا" to listOf("شركة العلا", "العلى"),
        "جمعة بدر" to listOf("جمعه بدر", "جمعة")
    )

    fun toWesternDigits(input: String): String = buildString(input.length) {
        for (ch in input) append(ARABIC_DIGITS[ch] ?: ch)
    }

    fun formatDigits(input: String, pref: DigitPreference): String {
        if (pref == DigitPreference.WESTERN) return toWesternDigits(input)
        val reverseMap = mapOf(
            '0' to '٠', '1' to '١', '2' to '٢', '3' to '٣', '4' to '٤',
            '5' to '٥', '6' to '٦', '7' to '٧', '8' to '٨', '9' to '٩'
        )
        return buildString(input.length) {
            for (ch in input) append(reverseMap[ch] ?: ch)
        }
    }

    fun normalizeArabicText(raw: String): String {
        return toWesternDigits(raw)
            .trim()
            .replace(Regex("[\\u200E\\u200F\\u064B-\\u065F\\u0670]"), "") // strip BiDi & tashkeel
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace(Regex("\\s+"), " ")
            .lowercase(Locale.US)
    }

    /**
     * Parses chainages cleanly including:
     * - Standard: "7+280" -> 7280, "0+000" -> 0
     * - Bare meters: "1500" -> 1500
     * - RTL WhatsApp reversed: "500+0" -> 500, "000+1" -> 1000, "020+2" -> 2020, "00+0" -> 0
     */
    fun parseChainageToMeters(raw: String): Long? {
        val cleaned = toWesternDigits(raw).trim()
            .replace("،", "")
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isBlank()) return null

        val plusMatch = Regex("""^(\d+)\+(\d+(?:\.\d+)?)$""").find(cleaned)
        if (plusMatch != null) {
            val leftStr = plusMatch.groupValues[1]
            val rightStr = plusMatch.groupValues[2]
            val leftVal = leftStr.toDoubleOrNull() ?: return null
            val rightVal = rightStr.toDoubleOrNull() ?: return null

            // Detect WhatsApp RTL visual inversion like "500+0" or "000+1" or "00+0" or "060+4"
            val isRtlFlipped = (leftStr.length >= 2 && rightStr.length <= 2 && leftVal >= 20 && rightVal <= 50) ||
                (leftStr == "000" && rightStr.length <= 2) ||
                (leftStr == "00" && rightStr.length == 1)
            return if (isRtlFlipped) {
                (rightVal * 1000.0 + leftVal).toLong()
            } else {
                (leftVal * 1000.0 + rightVal).toLong()
            }
        }

        val num = cleaned.toDoubleOrNull() ?: return null
        return num.toLong()
    }

    fun formatMetersToChainage(meters: Long, pref: DigitPreference = DigitPreference.WESTERN): String {
        val safe = max(0L, meters)
        val km = safe / 1000L
        val m = safe % 1000L
        val formatted = String.format(Locale.US, "%d+%03d", km, m)
        return formatDigits(formatted, pref)
    }

    fun normalizeRoadCode(raw: String): String {
        val w = toWesternDigits(raw)
            .uppercase(Locale.US)
            .replace(Regex("[\\u200E\\u200F]"), "")
            .replace(Regex("\\b(SR|MR|RD)[\\s-]+(\\d+)"), "$1$2")
            .replace(Regex("\\s+"), " ")
            .trim()
        return w
    }

    fun assetIdFor(code: String): String {
        val norm = normalizeRoadCode(code)
        val hasNonAscii = norm.any { it.code > 127 }
        val asciiSlug = norm
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(80)
        if (!hasNonAscii && asciiSlug.isNotBlank()) {
            return "asset_$asciiSlug"
        }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(normalizeArabicText(norm).ifBlank { code }.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.US, it) }
            .take(10)
        return if (asciiSlug.isNotBlank()) "asset_${asciiSlug}_$hash" else "asset_ar_$hash"
    }

    fun normalizeCompanyName(raw: String, extraAliases: Map<String, List<String>> = emptyMap()): String {
        val normInput = normalizeArabicText(raw)
            .removePrefix("شركه ")
            .removePrefix("شركة ")
            .trim()
        if (normInput.isBlank()) return "غير محدد"

        val mergedAliases = DEFAULT_COMPANY_ALIASES.toMutableMap()
        extraAliases.forEach { (canon, list) ->
            mergedAliases[canon] = (mergedAliases[canon].orEmpty() + list).distinct()
        }

        for ((canonical, aliases) in mergedAliases) {
            if (normalizeArabicText(canonical) == normInput) return canonical
            if (aliases.any { alias ->
                    val na = normalizeArabicText(alias).removePrefix("شركه ").trim()
                    normInput == na || normInput.contains(na)
                }
            ) {
                return canonical
            }
        }
        return raw.trim().ifBlank { "غير محدد" }
    }

    fun mergeIntervals(intervals: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
        if (intervals.isEmpty()) return emptyList()
        val normalized = intervals
            .map { (a, b) -> min(a, b) to max(a, b) }
            .filter { (a, b) -> b > a }
            .sortedWith(compareBy({ it.first }, { it.second }))
        if (normalized.isEmpty()) return emptyList()

        val result = mutableListOf<Pair<Long, Long>>()
        var current = normalized.first()
        for (i in 1 until normalized.size) {
            val next = normalized[i]
            if (next.first <= current.second) {
                current = current.first to max(current.second, next.second)
            } else {
                result.add(current)
                current = next
            }
        }
        result.add(current)
        return result
    }

    fun unionLength(intervals: List<Pair<Long, Long>>): Long =
        mergeIntervals(intervals).sumOf { it.second - it.first }

    fun detectOverlaps(sections: List<WorkSectionRecord>): List<OverlapConflict> {
        val conflicts = mutableListOf<OverlapConflict>()
        val grouped = sections
            .filter { it.status == SectionStatus.DONE.key }
            .groupBy { Triple(it.assetCode.uppercase(), it.companyName, it.workItemKey) }

        for ((key, list) in grouped) {
            val sorted = list.sortedBy { min(it.fromM, it.toM) }
            for (i in 0 until sorted.size - 1) {
                val a = sorted[i]
                val aEnd = max(a.fromM, a.toM)
                for (j in i + 1 until sorted.size) {
                    val b = sorted[j]
                    val bStart = min(b.fromM, b.toM)
                    if (bStart >= aEnd) break
                    val overlap = min(aEnd, max(b.fromM, b.toM)) - max(min(a.fromM, a.toM), bStart)
                    if (overlap > 0L && a.id != b.id) {
                        conflicts.add(
                            OverlapConflict(
                                assetCode = key.first,
                                companyName = key.second,
                                workItemKey = key.third,
                                sectionA = a,
                                sectionB = b,
                                overlapMeters = overlap
                            )
                        )
                    }
                }
            }
        }
        return conflicts
    }

    fun computeDedupHash(
        projectId: String,
        company: String,
        assetCode: String,
        workItemKey: String,
        fromM: Long,
        toM: Long,
        workDate: String
    ): String {
        val raw = "$projectId|${normalizeCompanyName(company)}|${normalizeRoadCode(assetCode)}|$workItemKey|$fromM|$toM|$workDate"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { String.format(Locale.US, "%02x", it) }
    }

    fun computeWeightedProgress(
        assets: List<AssetRecord>,
        sections: List<WorkSectionRecord>,
        workItems: List<WorkItemSpec>
    ): Pair<Double, List<CompanyProgressSummary>> {
        val validItems = workItems.ifEmpty { DEFAULT_ROAD_WORK_ITEMS }
        val totalWeight = validItems.sumOf { it.weightPercent }.takeIf { it > 0.0 } ?: 100.0
        val doneSections = sections.filter { it.status == SectionStatus.DONE.key }

        val companies = (doneSections.map { it.companyName } + sections.map { it.companyName })
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("عام") }

        val assetTargetMap = assets.associate { normalizeRoadCode(it.code) to max(it.targetLengthM, 1L) }

        val summaries = companies.map { co ->
            val coSecs = doneSections.filter { it.companyName == co }
            val coAssets = coSecs.map { normalizeRoadCode(it.assetCode) }.distinct()
            val coTargetM = coAssets.sumOf { assetTargetMap[it] ?: 0L }
                .takeIf { it > 0L }
                ?: assets.sumOf { it.targetLengthM }.coerceAtLeast(1L)

            val byItemMeters = mutableMapOf<String, Long>()
            var weightedSum = 0.0
            for (item in validItems) {
                val itemSecs = coSecs.filter { it.workItemKey == item.key }
                val coveredM = itemSecs
                    .groupBy { normalizeRoadCode(it.assetCode) }
                    .values
                    .sumOf { roadSecs ->
                        unionLength(roadSecs.map { it.fromM to it.toM })
                    }
                byItemMeters[item.key] = coveredM
                val itemRatio = (coveredM.toDouble() / coTargetM.toDouble()).coerceIn(0.0, 1.0)
                weightedSum += itemRatio * (item.weightPercent / totalWeight) * 100.0
            }
            CompanyProgressSummary(
                companyName = co,
                assetCount = coAssets.size,
                totalTargetMeters = coTargetM,
                coveredByWorkItemMeters = byItemMeters,
                weightedPercent = weightedSum.coerceIn(0.0, 100.0)
            )
        }

        val totalProjectTarget = assets.sumOf { it.targetLengthM }.coerceAtLeast(1L)
        var projectWeighted = 0.0
        for (item in validItems) {
            val itemSecs = doneSections.filter { it.workItemKey == item.key }
            val coveredM = itemSecs
                .groupBy { normalizeRoadCode(it.assetCode) }
                .values
                .sumOf { roadSecs -> unionLength(roadSecs.map { it.fromM to it.toM }) }
            val ratio = (coveredM.toDouble() / totalProjectTarget.toDouble()).coerceIn(0.0, 1.0)
            projectWeighted += ratio * (item.weightPercent / totalWeight) * 100.0
        }
        return projectWeighted.coerceIn(0.0, 100.0) to summaries
    }
}
