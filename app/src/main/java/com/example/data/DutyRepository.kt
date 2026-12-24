package com.example.data

import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DutyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        require(!uid.isNullOrBlank()) { "Vui lòng đăng nhập Google trước khi truy cập dữ liệu." }
        return uid
    }

    private fun membersCol(uid: String) =
        db.collection("users").document(uid).collection("members")

    private fun historyCol(uid: String) =
        db.collection("users").document(uid).collection("history")

    fun observeMembers(): Flow<List<Member>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/members"
        emitAll(
            membersCol(uid)
                .orderBy("name", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Member::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeHistory(): Flow<List<DutyHistory>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/history"
        emitAll(
            historyCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DutyHistory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addMember(
        name: String,
        note: String = "",
        groupTag: String = ""
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/members"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(ValidationBounds.MAX_NAME_LEN)
            val cleanNote = note.trim().take(ValidationBounds.MAX_NOTE_LEN)
            val cleanGroup = groupTag.trim().take(ValidationBounds.MAX_GROUP_LEN)
            require(cleanName.isNotEmpty()) { "Tên thành viên không được để trống." }

            val docRef = membersCol(uid).document()
            docPath = docRef.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("name", cleanName)
                if (cleanNote.isNotEmpty()) put("note", cleanNote)
                if (cleanGroup.isNotEmpty()) put("groupTag", cleanGroup)
                put("present", true)
                put("dutyCount", 0L)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMembersBulk(rawNames: String, groupTag: String = ""): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/members"
        return try {
            val uid = requireUserId()
            val cleanGroup = groupTag.trim().take(ValidationBounds.MAX_GROUP_LEN)
            val names = rawNames
                .split('\n', ',', ';')
                .map { it.trim().take(ValidationBounds.MAX_NAME_LEN) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(100)
            require(names.isNotEmpty()) { "Hãy nhập ít nhất một tên hợp lệ." }

            path = membersCol(uid).path
            val batch = db.batch()
            for (memberName in names) {
                val docRef = membersCol(uid).document()
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("name", memberName)
                    if (cleanGroup.isNotEmpty()) put("groupTag", cleanGroup)
                    put("present", true)
                    put("dutyCount", 0L)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(names.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMember(
        memberId: String,
        name: String,
        note: String,
        groupTag: String,
        present: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/members/$memberId"
        return try {
            val uid = requireUserId()
            require(memberId.isNotBlank()) { "Thiếu mã thành viên." }
            val cleanName = name.trim().take(ValidationBounds.MAX_NAME_LEN)
            val cleanNote = note.trim().take(ValidationBounds.MAX_NOTE_LEN)
            val cleanGroup = groupTag.trim().take(ValidationBounds.MAX_GROUP_LEN)
            require(cleanName.isNotEmpty()) { "Tên thành viên không được để trống." }

            val docRef = membersCol(uid).document(memberId)
            docPath = docRef.path
            val updates = mapOf<String, Any>(
                "name" to cleanName,
                "note" to cleanNote,
                "groupTag" to cleanGroup,
                "present" to present,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleMemberPresence(memberId: String, present: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/members/$memberId"
        return try {
            val uid = requireUserId()
            require(memberId.isNotBlank()) { "Thiếu mã thành viên." }
            val docRef = membersCol(uid).document(memberId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "present" to present,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMember(memberId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/members/$memberId"
        return try {
            val uid = requireUserId()
            require(memberId.isNotBlank()) { "Thiếu mã thành viên." }
            val docRef = membersCol(uid).document(memberId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun confirmSelection(selection: SelectionResult): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/history"
        return try {
            val uid = requireUserId()
            val chosen = selection.members.take(10)
            require(chosen.isNotEmpty()) { "Chưa có thành viên nào được chọn." }

            val batch = db.batch()

            val historyRef = historyCol(uid).document()
            path = historyRef.path
            val historyPayload = buildMap<String, Any> {
                put("userId", uid)
                put("memberIds", chosen.map { it.id })
                put("memberNames", chosen.map { it.name.take(128) })
                put("pickMode", selection.pickMode.wireValue)
                val cleanPrompt = selection.aiPrompt.trim().take(ValidationBounds.MAX_AI_PROMPT_LEN)
                val cleanReason = selection.reason.trim().take(ValidationBounds.MAX_AI_REASON_LEN)
                if (cleanPrompt.isNotEmpty()) put("aiPrompt", cleanPrompt)
                if (cleanReason.isNotEmpty()) put("aiReason", cleanReason)
                put("createdAt", FieldValue.serverTimestamp())
            }
            batch.set(historyRef, historyPayload)

            for (member in chosen) {
                val memberRef = membersCol(uid).document(member.id)
                batch.update(
                    memberRef,
                    mapOf(
                        "dutyCount" to FieldValue.increment(1L),
                        "lastDutyAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun resetAllDutyCounts(members: List<Member>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/members"
        return try {
            val uid = requireUserId()
            if (members.isEmpty()) return Result.success(Unit)
            path = membersCol(uid).path
            // Firestore WriteBatch supports up to 500 ops; chunk safely at 400
            members.chunked(400).forEach { chunk ->
                val batch = db.batch()
                for (member in chunk) {
                    val memberRef = membersCol(uid).document(member.id)
                    batch.update(
                        memberRef,
                        mapOf(
                            "dutyCount" to 0L,
                            "lastDutyAt" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHistoryRecord(recordId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/history/$recordId"
        return try {
            val uid = requireUserId()
            require(recordId.isNotBlank()) { "Thiếu mã bản ghi." }
            val docRef = historyCol(uid).document(recordId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
