package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PickMode(val wireValue: String, val labelVi: String) {
    RANDOM("RANDOM", "Ngẫu nhiên"),
    AI("AI", "AI chọn");

    companion object {
        fun fromRaw(raw: String?): PickMode =
            entries.firstOrNull { it.wireValue == raw || it.name == raw } ?: RANDOM
    }
}

enum class AppTab {
    PICKER,
    ROSTER,
    HISTORY
}

enum class RosterFilter(val labelVi: String) {
    ALL("Tất cả"),
    PRESENT("Có mặt"),
    ABSENT("Vắng"),
    ZERO_DUTY("Chưa trực")
}

@Keep
@IgnoreExtraProperties
data class Member(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val note: String = "",
    val groupTag: String = "",
    // Intentionally named "present" (not "isPresent") to match Firestore serialization 1:1
    val present: Boolean = true,
    val dutyCount: Long = 0L,
    val lastDutyAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DutyHistory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberIds: List<String> = emptyList(),
    val memberNames: List<String> = emptyList(),
    val pickMode: String = PickMode.RANDOM.wireValue,
    val aiPrompt: String = "",
    val aiReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val resolvedPickMode: PickMode
        get() = PickMode.fromRaw(pickMode)
}

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

data class SelectionResult(
    val members: List<Member>,
    val pickMode: PickMode,
    val aiPrompt: String = "",
    val headline: String = "",
    val reason: String = "",
    val confirmed: Boolean = false
)

sealed interface PickerStageState {
    data object Idle : PickerStageState
    data class Spinning(val previewName: String) : PickerStageState
    data object ThinkingAi : PickerStageState
    data class Revealed(val result: SelectionResult) : PickerStageState
    data class Error(val message: String) : PickerStageState
}

object ValidationBounds {
    const val MAX_NAME_LEN = 80
    const val MAX_NOTE_LEN = 160
    const val MAX_GROUP_LEN = 40
    const val MAX_DUTY_COUNT = 10_000L
    const val MAX_AI_PROMPT_LEN = 300
    const val MAX_AI_REASON_LEN = 600
    const val MAX_PICK_COUNT = 5
}
