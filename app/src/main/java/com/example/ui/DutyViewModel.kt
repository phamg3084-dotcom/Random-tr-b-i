package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiDutyPicker
import com.example.data.DataUiState
import com.example.data.DutyHistory
import com.example.data.DutyRepository
import com.example.data.Member
import com.example.data.PickMode
import com.example.data.PickerStageState
import com.example.data.RosterFilter
import com.example.data.SelectionResult
import com.example.data.ValidationBounds
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

private const val TAG = "DutyViewModel"

class DutyViewModel(
    private val repository: DutyRepository,
    private val aiPicker: AiDutyPicker = AiDutyPicker()
) : ViewModel() {

    val membersState: StateFlow<DataUiState<List<Member>>> = repository.observeMembers()
        .map<List<Member>, DataUiState<List<Member>>> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(DataUiState.Error(rootError.localizedMessage ?: "Không thể tải danh sách thành viên."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DataUiState.Loading
        )

    val historyState: StateFlow<DataUiState<List<DutyHistory>>> = repository.observeHistory()
        .map<List<DutyHistory>, DataUiState<List<DutyHistory>>> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(DataUiState.Error(rootError.localizedMessage ?: "Không thể tải lịch sử trực bảng."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DataUiState.Loading
        )

    private val _pickMode = MutableStateFlow(PickMode.RANDOM)
    val pickMode: StateFlow<PickMode> = _pickMode.asStateFlow()

    private val _pickCount = MutableStateFlow(1)
    val pickCount: StateFlow<Int> = _pickCount.asStateFlow()

    private val _fairnessBoost = MutableStateFlow(true)
    val fairnessBoost: StateFlow<Boolean> = _fairnessBoost.asStateFlow()

    private val _aiPrompt = MutableStateFlow("")
    val aiPrompt: StateFlow<String> = _aiPrompt.asStateFlow()

    private val _selectedGroupFilter = MutableStateFlow<String?>(null)
    val selectedGroupFilter: StateFlow<String?> = _selectedGroupFilter.asStateFlow()

    private val _rosterFilter = MutableStateFlow(RosterFilter.ALL)
    val rosterFilter: StateFlow<RosterFilter> = _rosterFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _pickerStage = MutableStateFlow<PickerStageState>(PickerStageState.Idle)
    val pickerStage: StateFlow<PickerStageState> = _pickerStage.asStateFlow()

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val skippedIdsToday = mutableSetOf<String>()
    private var activePickJob: Job? = null

    fun setPickMode(mode: PickMode) {
        if (_pickMode.value == mode) return
        _pickMode.value = mode
        if (_pickerStage.value is PickerStageState.Error) {
            _pickerStage.value = PickerStageState.Idle
        }
    }

    fun setPickCount(count: Int) {
        _pickCount.value = count.coerceIn(1, ValidationBounds.MAX_PICK_COUNT)
    }

    fun setFairnessBoost(enabled: Boolean) {
        _fairnessBoost.value = enabled
    }

    fun setAiPrompt(prompt: String) {
        _aiPrompt.value = prompt.take(ValidationBounds.MAX_AI_PROMPT_LEN)
    }

    fun setSelectedGroupFilter(group: String?) {
        _selectedGroupFilter.value = group
    }

    fun setRosterFilter(filter: RosterFilter) {
        _rosterFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun resetPickerStage() {
        activePickJob?.cancel()
        skippedIdsToday.clear()
        _pickerStage.value = PickerStageState.Idle
    }

    private fun eligibleCandidates(excludeSkipped: Boolean = true): List<Member> {
        val all = (membersState.value as? DataUiState.Success)?.data.orEmpty()
        val group = _selectedGroupFilter.value
        val presentInGroup = all.filter { member ->
            member.present && (group == null || member.groupTag == group)
        }
        if (!excludeSkipped || skippedIdsToday.isEmpty()) return presentInGroup
        val withoutSkipped = presentInGroup.filter { it.id !in skippedIdsToday }
        return if (withoutSkipped.size >= _pickCount.value.coerceAtMost(presentInGroup.size)) {
            withoutSkipped
        } else {
            // Reset skip pool once everyone has been skipped
            skippedIdsToday.clear()
            presentInGroup
        }
    }

    fun startPick(skipCurrent: Boolean = false) {
        if (skipCurrent) {
            val current = (_pickerStage.value as? PickerStageState.Revealed)?.result
            current?.members?.forEach { skippedIdsToday.add(it.id) }
        }
        when (_pickMode.value) {
            PickMode.RANDOM -> spinRandom()
            PickMode.AI -> pickWithAi()
        }
    }

    private fun spinRandom() {
        val candidates = eligibleCandidates(excludeSkipped = true)
        if (candidates.isEmpty()) {
            _pickerStage.value = PickerStageState.Error(
                "Chưa có thành viên nào có mặt để quay. Hãy thêm hoặc bật trạng thái Có mặt trong tab Danh sách."
            )
            return
        }

        activePickJob?.cancel()
        activePickJob = viewModelScope.launch {
            val count = _pickCount.value.coerceIn(1, candidates.size)
            val totalTicks = 16
            for (tick in 0 until totalTicks) {
                val preview = candidates.random().name
                _pickerStage.value = PickerStageState.Spinning(preview)
                val progress = tick.toFloat() / totalTicks
                val stepDelay = (55L + (progress * progress * 190L)).toLong()
                delay(stepDelay)
            }

            val winners = selectRandomMembers(
                candidates = candidates,
                count = count,
                fairnessBoost = _fairnessBoost.value
            )
            val headline = if (winners.size == 1) {
                "Xin chúc mừng bạn trực bảng!"
            } else {
                "Biệt đội trực bảng hôm nay!"
            }
            val reason = if (_fairnessBoost.value) {
                val maxDuty = candidates.maxOfOrNull { it.dutyCount } ?: 0L
                val minDuty = candidates.minOfOrNull { it.dutyCount } ?: 0L
                if (maxDuty > minDuty) {
                    "Đã ưu tiên ngẫu nhiên có trọng số cho các bạn có số lượt trực thấp hơn."
                } else {
                    "Mọi người đang có số lượt trực ngang nhau — hoàn toàn ngẫu nhiên 100%!"
                }
            } else {
                "Đã quay ngẫu nhiên hoàn toàn từ ${candidates.size} bạn đang có mặt."
            }

            _pickerStage.value = PickerStageState.Revealed(
                SelectionResult(
                    members = winners,
                    pickMode = PickMode.RANDOM,
                    headline = headline,
                    reason = reason,
                    confirmed = false
                )
            )
        }
    }

    private fun selectRandomMembers(
        candidates: List<Member>,
        count: Int,
        fairnessBoost: Boolean
    ): List<Member> {
        if (count >= candidates.size) return candidates.shuffled()
        if (!fairnessBoost) return candidates.shuffled().take(count)

        val remaining = candidates.toMutableList()
        val chosen = mutableListOf<Member>()
        val maxDuty = remaining.maxOfOrNull { it.dutyCount } ?: 0L

        repeat(count) {
            val weights = remaining.map { member ->
                val gap = (maxDuty - member.dutyCount).coerceAtLeast(0L)
                // Weight favors members with fewer duties while still keeping randomness lively
                1.0 + gap * 1.5
            }
            val totalWeight = weights.sum()
            var pick = Random.nextDouble(totalWeight)
            var chosenIndex = 0
            for (i in weights.indices) {
                pick -= weights[i]
                if (pick <= 0.0) {
                    chosenIndex = i
                    break
                }
            }
            chosen.add(remaining.removeAt(chosenIndex))
        }
        return chosen
    }

    private fun pickWithAi() {
        val candidates = eligibleCandidates(excludeSkipped = true)
        if (candidates.isEmpty()) {
            _pickerStage.value = PickerStageState.Error(
                "Chưa có thành viên nào có mặt để AI chọn. Hãy thêm hoặc bật trạng thái Có mặt trong tab Danh sách."
            )
            return
        }

        val count = _pickCount.value.coerceIn(1, candidates.size)
        val prompt = _aiPrompt.value.trim()
        val recentHistory = (historyState.value as? DataUiState.Success)?.data.orEmpty()

        activePickJob?.cancel()
        activePickJob = viewModelScope.launch {
            _pickerStage.value = PickerStageState.ThinkingAi
            try {
                val aiOutput = aiPicker.pickDutyMembers(
                    candidates = candidates,
                    count = count,
                    userPrompt = prompt,
                    recentHistory = recentHistory
                )
                val memberById = candidates.associateBy { it.id }
                val selectedMembers = aiOutput.selectedIds.mapNotNull { memberById[it] }
                if (selectedMembers.isEmpty()) {
                    _pickerStage.value = PickerStageState.Error(
                        "AI chưa chọn được ứng viên hợp lệ. Vui lòng thử lại."
                    )
                    return@launch
                }

                _pickerStage.value = PickerStageState.Revealed(
                    SelectionResult(
                        members = selectedMembers,
                        pickMode = PickMode.AI,
                        aiPrompt = prompt,
                        headline = aiOutput.headline,
                        reason = aiOutput.reason,
                        confirmed = false
                    )
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI selection timed out", e)
                _pickerStage.value = PickerStageState.Error(
                    "AI phản hồi quá lâu. Vui lòng kiểm tra kết nối mạng và thử lại."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI selection failed", e)
                _pickerStage.value = PickerStageState.Error(
                    e.localizedMessage ?: "Không thể kết nối AI lúc này. Vui lòng thử lại."
                )
            }
        }
    }

    fun confirmCurrentSelection() {
        val current = (_pickerStage.value as? PickerStageState.Revealed)?.result ?: return
        if (current.confirmed || _isMutating.value) return

        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.confirmSelection(current)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    skippedIdsToday.clear()
                    _pickerStage.value = PickerStageState.Revealed(current.copy(confirmed = true))
                    val names = current.members.joinToString(", ") { it.name }
                    _snackbarMessage.value = "Đã lưu lượt trực bảng của $names!"
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Lưu lượt trực thất bại."
                }
            )
        }
    }

    fun addMember(name: String, note: String, groupTag: String) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.addMember(name, note, groupTag)
            _isMutating.value = false
            result.fold(
                onSuccess = { _snackbarMessage.value = "Đã thêm \"$name\" vào danh sách." },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Thêm thành viên thất bại."
                }
            )
        }
    }

    fun addMembersBulk(rawNames: String, groupTag: String) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.addMembersBulk(rawNames, groupTag)
            _isMutating.value = false
            result.fold(
                onSuccess = { count ->
                    _snackbarMessage.value = "Đã thêm nhanh $count thành viên!"
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Nhập nhanh thất bại."
                }
            )
        }
    }

    fun updateMember(memberId: String, name: String, note: String, groupTag: String, present: Boolean) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateMember(memberId, name, note, groupTag, present)
            _isMutating.value = false
            result.fold(
                onSuccess = { _snackbarMessage.value = "Đã cập nhật thông tin \"$name\"." },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Cập nhật thất bại."
                }
            )
        }
    }

    fun togglePresence(member: Member) {
        viewModelScope.launch {
            val result = repository.toggleMemberPresence(member.id, !member.present)
            result.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Không thể cập nhật trạng thái."
            }
        }
    }

    fun deleteMember(member: Member) {
        viewModelScope.launch {
            val result = repository.deleteMember(member.id)
            result.fold(
                onSuccess = { _snackbarMessage.value = "Đã xóa \"${member.name}\"." },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Không thể xóa thành viên."
                }
            )
        }
    }

    fun resetAllDutyCounts() {
        val members = (membersState.value as? DataUiState.Success)?.data.orEmpty()
        if (members.isEmpty()) return
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.resetAllDutyCounts(members)
            _isMutating.value = false
            result.fold(
                onSuccess = { _snackbarMessage.value = "Đã đặt lại tất cả lượt trực về 0." },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Đặt lại lượt trực thất bại."
                }
            )
        }
    }

    fun deleteHistoryRecord(record: DutyHistory) {
        viewModelScope.launch {
            val result = repository.deleteHistoryRecord(record.id)
            result.fold(
                onSuccess = { _snackbarMessage.value = "Đã xóa bản ghi lịch sử." },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Không thể xóa lịch sử."
                }
            )
        }
    }
}
