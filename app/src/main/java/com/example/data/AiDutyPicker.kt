package com.example.data

import android.util.Log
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

private const val TAG = "AiDutyPicker"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiSelectionOutput(
    val selectedIds: List<String>,
    val headline: String,
    val reason: String
)

class AiDutyPicker {

    private val pickSchema = Schema.obj(
        properties = mapOf(
            "selectedIds" to Schema.array(
                items = Schema.string(description = "ID chính xác của thành viên được chọn từ danh sách ứng viên"),
                description = "Danh sách đúng số lượng ID thành viên được chọn, không trùng lặp"
            ),
            "headline" to Schema.string(
                description = "Tiêu đề ngắn gọn, vui vẻ bằng tiếng Việt (tối đa 8 từ)"
            ),
            "reason" to Schema.string(
                description = "Lời giải thích công bằng, thân thiện hoặc hài hước bằng tiếng Việt (2-3 câu ngắn, tối đa 400 ký tự)"
            )
        )
    )

    private val systemInstructionContent = content {
        text(
            "Bạn là MC AI thân thiện và công bằng của lớp học Việt Nam, chuyên chọn người trực bảng (ng trb). " +
                "Chỉ được chọn từ danh sách ứng viên CÓ MẶT được cung cấp, dùng đúng trường 'id' của họ. " +
                "Hãy tôn trọng yêu cầu riêng của người dùng, ghi chú của từng bạn (ví dụ đau tay, tình nguyện, vừa trực hôm qua), " +
                "và ưu tiên công bằng dựa trên số lượt đã trực (dutyCount) và lần trực gần nhất nếu người dùng không yêu cầu khác. " +
                "Trả về kết quả tiếng Việt tự nhiên, vui vẻ, lịch sự, không chê bai hay xúc phạm ai."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = pickSchema
        maxOutputTokens = 4096
        temperature = 0.85f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW (rejects MINIMAL with HTTP 400)
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemInstructionContent
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemInstructionContent
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun pickDutyMembers(
        candidates: List<Member>,
        count: Int,
        userPrompt: String,
        recentHistory: List<DutyHistory>
    ): AiSelectionOutput {
        require(candidates.isNotEmpty()) { "Không có thành viên nào có mặt để AI chọn." }
        val targetCount = count.coerceIn(1, candidates.size)
        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN"))

        val candidateLines = candidates.joinToString("\n") { member ->
            val lastDate = member.lastDutyAt?.toDate()?.let { dateFormat.format(it) } ?: "chưa từng trực"
            val groupInfo = if (member.groupTag.isNotBlank()) " | tổ/nhóm: ${member.groupTag}" else ""
            val noteInfo = if (member.note.isNotBlank()) " | ghi chú: ${member.note}" else ""
            "- id=\"${member.id}\" | tên=\"${member.name}\" | đã trực: ${member.dutyCount} lần | gần nhất: $lastDate$groupInfo$noteInfo"
        }

        val historySummary = if (recentHistory.isEmpty()) {
            "Chưa có lịch sử trực bảng nào."
        } else {
            recentHistory.take(5).joinToString("\n") { rec ->
                val date = rec.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Gần đây"
                "- $date: ${rec.memberNames.joinToString(", ")} (${rec.resolvedPickMode.labelVi})"
            }
        }

        val cleanPrompt = userPrompt.trim().ifEmpty {
            "Chọn công bằng nhất, ưu tiên bạn ít lượt trực và lâu chưa trực bảng, kèm lời dẫn dí dỏm."
        }

        val promptText = buildString {
            appendLine("Số người cần chọn: $targetCount")
            appendLine("Yêu cầu từ người dùng: $cleanPrompt")
            appendLine()
            appendLine("Danh sách ứng viên CÓ MẶT:")
            appendLine(candidateLines)
            appendLine()
            appendLine("Lịch sử trực bảng gần đây:")
            appendLine(historySummary)
            appendLine()
            append("Hãy chọn đúng $targetCount id khác nhau từ danh sách trên và trả về JSON theo schema.")
        }

        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI trả về kết quả trống. Vui lòng thử lại.")
        }

        val json = JSONObject(rawJson)
        val idsArray = json.optJSONArray("selectedIds")
            ?: throw IllegalStateException("AI chưa chọn được danh sách hợp lệ.")

        val validIdSet = candidates.map { it.id }.toSet()
        val parsedIds = buildList {
            for (i in 0 until idsArray.length()) {
                val id = idsArray.optString(i).trim()
                if (id in validIdSet && id !in this) {
                    add(id)
                }
            }
        }.take(targetCount)

        if (parsedIds.isEmpty()) {
            throw IllegalStateException("AI trả về ID không khớp danh sách hiện tại. Vui lòng thử lại.")
        }

        val headline = json.optString("headline")
            .trim()
            .ifEmpty { "AI đã chọn xong!" }
            .take(80)

        val reason = json.optString("reason")
            .trim()
            .ifEmpty { "Đã cân nhắc công bằng số lượt trực và ghi chú của các bạn." }
            .take(ValidationBounds.MAX_AI_REASON_LEN)

        return AiSelectionOutput(
            selectedIds = parsedIds,
            headline = headline,
            reason = reason
        )
    }
}
