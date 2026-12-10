package com.example.services

import android.util.Log
import com.example.domain.model.AiActionProposal
import com.example.domain.model.AssetRecord
import com.example.domain.model.ChainageEngine
import com.example.domain.model.CompanyProgressSummary
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.OverlapConflict
import com.example.domain.model.ProjectRecord
import com.example.domain.model.WorkItemSpec
import com.example.domain.model.WorkSectionRecord
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "AiAssistantService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class ProjectAiContextSnapshot(
    val activeProject: ProjectRecord?,
    val assets: List<AssetRecord>,
    val sections: List<WorkSectionRecord>,
    val requests: List<InspectionRequestRecord>,
    val overlaps: List<OverlapConflict>,
    val companySummaries: List<CompanyProgressSummary>,
    val overallWeightedPercent: Double,
    val workItems: List<WorkItemSpec>,
    val allProjectsCount: Int,
    val allowActionProposals: Boolean = true
)

/**
 * Full-context Engineering AI Assistant:
 * - Default: Built-in Firebase AI Logic (`gemini-4-hydrogen` ThinkingLevel.LOW + automatic failover to `gemini-3.5-flash-lite` ThinkingLevel.MINIMAL)
 * - Optional Custom Mode: When user supplies their own Gemini API key in Settings, executes structured Gemini REST call cleanly.
 * - Understands live project metrics, roads, companies, sections, overlaps, and executable requests ("ضيفلي القطاع دا...").
 */
class AiAssistantService {

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val proposalSchema = Schema.obj(
        properties = mapOf(
            "answerArabic" to Schema.string("إجابة هندسية واضحة ومختصرة باللغة العربية للمستخدم"),
            "actionType" to Schema.enumeration(
                listOf("none", "add_section", "add_request"),
                "اختر none للأسئلة، أو add_section لإضافة قطاع مستلم، أو add_request لطلب فحص"
            ),
            "impactLevel" to Schema.enumeration(
                listOf("minor", "major"),
                "minor للتعديلات البسيطة أو الإجابات، major للطلبات الكبيرة"
            ),
            "assetCode" to Schema.string("كود الطريق أو الأصل مثل SR10 أو MR2 أو BASIN"),
            "companyName" to Schema.string("اسم شركة المقاولات المطبّع مثل الخليج أو الأندلس أو ام تي ناشيونال"),
            "workItemKey" to Schema.string("مفتاح البند: form أو g1 أو g2 أو cut أو fill أو maint"),
            "fromM" to Schema.integer("المحطة الابتدائية بالأمتار مثل 500"),
            "toM" to Schema.integer("المحطة النهائية بالأمتار مثل 1200"),
            "status" to Schema.string("done أو needs_fix أو delivered_only أو maintenance"),
            "note" to Schema.string("ملاحظات إضافية إن وجدت")
        ),
        optionalProperties = listOf("assetCode", "companyName", "workItemKey", "fromM", "toM", "status", "note")
    )

    private fun structuredConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = proposalSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            """
            أنت المساعد الهندسي الذكي لمنصة "الريف المصري" المخصصة لإدارة استلامات الطرق والمدقات والأحواض.
            تمتلك رؤية كاملة لحالة المشروع الحالي المرفقة بالأسفل.
            - أجب دائماً بالعربية المهنية الواضحة بناءً على الأرقام الحقيقية المرفقة فقط.
            - إذا طلب المستخدم إضافة قطاع أو تسجيل استلام أو طلب فحص (مثلاً: "ضيفلي القطاع دا على طريق SR10 من 0+500 لـ 1+200 لشركة الخليج فرمة")،
              فاختر actionType="add_section" (أو "add_request" لطلب فحص) واملأ الحقول بدقة ليتم معاينتها وتنفيذها فوراً.
            - إذا كان السؤال للاستعلام أو التحليل فقط، اجعل actionType="none".
            """.trimIndent()
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary AI transient error; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun askOrPropose(
        userPrompt: String,
        contextSnapshot: ProjectAiContextSnapshot,
        customApiKey: String?,
        useCustomKey: Boolean
    ): Result<AiActionProposal> {
        val fullPrompt = buildPromptWithContext(userPrompt, contextSnapshot)
        return try {
            val rawJson = if (useCustomKey && !customApiKey.isNullOrBlank()) {
                callWithCustomApiKey(customApiKey.trim(), fullPrompt)
            } else {
                runWithFallback { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(fullPrompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }
            }

            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("أعاد نموذج الذكاء الاصطناعي استجابة فارغة"))
            }
            val parsed = parseProposalJson(rawJson)
            val safeProposal = if (contextSnapshot.allowActionProposals) {
                parsed
            } else {
                parsed.copy(actionType = "none")
            }
            Result.success(safeProposal)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI timed out after fallback", e)
            Result.failure(Exception("انتهت مهلة الاتصال بالذكاء الاصطناعي، يرجى المحاولة مرة أخرى."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI request failed", e)
            Result.failure(e)
        }
    }

    private suspend fun callWithCustomApiKey(apiKey: String, fullPrompt: String): String =
        withContext(Dispatchers.IO) {
            val reqJson = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().put("text", fullPrompt)))
                }))
                put("generationConfig", JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("maxOutputTokens", 4096)
                })
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text",
                        "أنت مساعد منصة الريف المصري الهندسي. أجب بـ JSON يحتوي: answerArabic, actionType (none|add_section|add_request), impactLevel (minor|major), assetCode, companyName, workItemKey, fromM (int), toM (int), status (done|needs_fix|delivered_only|maintenance), note."
                    )))
                })
            }.toString()

            val candidateModels = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")
            var lastError: IllegalStateException? = null
            for (modelId in candidateModels) {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
                val request = Request.Builder()
                    .url(url)
                    .post(reqJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                okHttp.newCall(request).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val root = JSONObject(bodyStr)
                        val candidates = root.optJSONArray("candidates") ?: JSONArray()
                        return@withContext candidates.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts")
                            ?.optJSONObject(0)
                            ?.optString("text")
                            .orEmpty()
                    }
                    val err = IllegalStateException("خطأ من مفتاح Gemini API (${resp.code}): ${bodyStr.take(180)}")
                    lastError = err
                    if (resp.code != 404 && resp.code != 400) {
                        throw err
                    }
                }
            }
            throw (lastError ?: IllegalStateException("تعذر الاتصال بنموذج Gemini عبر المفتاح المخصص"))
        }

    private fun parseProposalJson(rawJson: String): AiActionProposal {
        val clean = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(clean)
        return AiActionProposal(
            answerArabic = obj.optString("answerArabic").ifBlank { "تم تحليل طلبك بنجاح." },
            actionType = obj.optString("actionType", "none").ifBlank { "none" },
            impactLevel = obj.optString("impactLevel", "minor").ifBlank { "minor" },
            assetCode = ChainageEngine.normalizeRoadCode(obj.optString("assetCode")),
            companyName = obj.optString("companyName").let {
                if (it.isBlank()) "عام" else ChainageEngine.normalizeCompanyName(it)
            },
            workItemKey = obj.optString("workItemKey", "form").ifBlank { "form" },
            fromM = obj.optInt("fromM", 0).coerceAtLeast(0),
            toM = obj.optInt("toM", 0).coerceAtLeast(0),
            status = obj.optString("status", "done").ifBlank { "done" },
            note = obj.optString("note", "")
        )
    }

    private fun buildPromptWithContext(userPrompt: String, ctx: ProjectAiContextSnapshot): String {
        val proj = ctx.activeProject
        val companiesTxt = ctx.companySummaries.joinToString("\n") { c ->
            val layers = c.coveredByWorkItemMeters.entries.joinToString(", ") { "${it.key}:${it.value}م" }
            "- ${c.companyName}: ${"%.1f".format(Locale.US, c.weightedPercent)}% | أهداف=${c.totalTargetMeters}م | ($layers)"
        }.ifBlank { "لا توجد شركات بعد." }

        val assetsTxt = ctx.assets.take(25).joinToString(", ") { "${it.code}(${it.targetLengthM}م)" }
            .ifBlank { "لا توجد طرق مسجلة." }

        val recentSections = ctx.sections.take(20).joinToString("\n") { s ->
            "* ${s.assetCode} | ${s.companyName} | ${s.workItemKey} | ${s.fromM}..${s.toM}م | ${s.status}"
        }.ifBlank { "لا توجد قطاعات." }

        return """
            === سياق التطبيق الحي ===
            إجمالي المشاريع بالمنصة: ${ctx.allProjectsCount}
            المشروع النشط: ${proj?.name ?: "لم يُنشأ مشروع بعد"}
            نظام الإحداثيات: ${proj?.crsEpsg ?: "EPSG:32636"}
            نسبة التنفيذ الكلية الموزونة: ${"%.2f".format(Locale.US, ctx.overallWeightedPercent)}%
            عدد التداخلات المكتشفة: ${ctx.overlaps.size}
            عدد طلبات الفحص المعلقة: ${ctx.requests.count { it.status == "pending" }}
            الأصول / الطرق (${ctx.assets.size}): $assetsTxt
            الشركات والأوزان:
            $companiesTxt
            أحدث القطاعات (${ctx.sections.size}):
            $recentSections
            ${if (!ctx.allowActionProposals) "تنبيه صلاحيات: هذا الحساب للعرض/المقاول فقط؛ أجب عن الاستعلامات واجعل actionType=\"none\" دائماً." else ""}

            === طلب المستخدم ===
            $userPrompt
        """.trimIndent()
    }
}
