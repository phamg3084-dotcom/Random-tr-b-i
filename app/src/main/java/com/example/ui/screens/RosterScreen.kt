package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DataUiState
import com.example.data.Member
import com.example.data.RosterFilter
import com.example.data.ValidationBounds
import com.example.ui.components.DutyCountBadge
import com.example.ui.components.ErrorCard
import com.example.ui.components.MemberAvatar

@Composable
fun RosterScreen(
    membersState: DataUiState<List<Member>>,
    rosterFilter: RosterFilter,
    searchQuery: String,
    isMutating: Boolean,
    onChangeFilter: (RosterFilter) -> Unit,
    onChangeSearch: (String) -> Unit,
    onAddMember: (name: String, note: String, groupTag: String) -> Unit,
    onAddMembersBulk: (rawNames: String, groupTag: String) -> Unit,
    onUpdateMember: (id: String, name: String, note: String, groupTag: String, present: Boolean) -> Unit,
    onTogglePresence: (Member) -> Unit,
    onDeleteMember: (Member) -> Unit,
    onResetAllCounts: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showBulkDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<Member?>(null) }
    var deletingMember by remember { mutableStateOf<Member?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
        ) {
            when (membersState) {
                is DataUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                is DataUiState.Error -> {
                    Spacer(Modifier.height(16.dp))
                    ErrorCard(message = membersState.message)
                }

                is DataUiState.Success -> {
                    val allMembers = membersState.data
                    val filtered = remember(allMembers, rosterFilter, searchQuery) {
                        val query = searchQuery.trim().lowercase()
                        allMembers.filter { member ->
                            val matchesFilter = when (rosterFilter) {
                                RosterFilter.ALL -> true
                                RosterFilter.PRESENT -> member.present
                                RosterFilter.ABSENT -> !member.present
                                RosterFilter.ZERO_DUTY -> member.dutyCount == 0L
                            }
                            val matchesQuery = query.isEmpty() ||
                                member.name.lowercase().contains(query) ||
                                member.groupTag.lowercase().contains(query) ||
                                member.note.lowercase().contains(query)
                            matchesFilter && matchesQuery
                        }
                    }

                    if (allMembers.isEmpty()) {
                        EmptyRosterState(
                            onAddSingle = { showAddDialog = true },
                            onAddBulk = { showBulkDialog = true }
                        )
                    } else {
                        Spacer(Modifier.height(10.dp))

                        // Search bar
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onChangeSearch,
                            placeholder = { Text("Tìm tên, tổ hoặc ghi chú...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onChangeSearch("") }) {
                                        Icon(
                                            Icons.Rounded.Clear,
                                            contentDescription = stringResource(R.string.cd_clear_search)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("roster_search_input")
                        )

                        Spacer(Modifier.height(10.dp))

                        // Filter chips + Quick actions
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RosterFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = rosterFilter == filter,
                                    onClick = { onChangeFilter(filter) },
                                    label = { Text(filter.labelVi) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Hiển thị ${filtered.size}/${allMembers.size} bạn",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { showBulkDialog = true },
                                    modifier = Modifier.testTag("open_bulk_add_button")
                                ) {
                                    Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Nhập nhanh")
                                }
                                TextButton(
                                    onClick = { showResetConfirm = true },
                                    enabled = !isMutating && allMembers.any { it.dutyCount > 0L },
                                    modifier = Modifier.testTag("reset_counts_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.RestartAlt,
                                        contentDescription = stringResource(R.string.cd_reset_counts),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Đặt lại")
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 96.dp)
                        ) {
                            items(filtered, key = { it.id }) { member ->
                                MemberRosterCard(
                                    member = member,
                                    onTogglePresence = { onTogglePresence(member) },
                                    onEdit = { editingMember = member },
                                    onDelete = { deletingMember = member }
                                )
                            }
                            if (filtered.isEmpty()) {
                                item {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow
                                    ) {
                                        Text(
                                            text = "Không tìm thấy thành viên nào khớp bộ lọc.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // FAB to add member
        ExtendedFloatingActionButton(
            onClick = { showAddDialog = true },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text("Thêm bạn") },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_member_fab")
        )
    }

    if (showAddDialog) {
        AddOrEditMemberDialog(
            initialMember = null,
            onDismiss = { showAddDialog = false },
            onSave = { name, note, group, _ ->
                onAddMember(name, note, group)
                showAddDialog = false
            }
        )
    }

    editingMember?.let { member ->
        AddOrEditMemberDialog(
            initialMember = member,
            onDismiss = { editingMember = null },
            onSave = { name, note, group, present ->
                onUpdateMember(member.id, name, note, group, present)
                editingMember = null
            }
        )
    }

    if (showBulkDialog) {
        BulkAddMembersDialog(
            onDismiss = { showBulkDialog = false },
            onSave = { rawNames, group ->
                onAddMembersBulk(rawNames, group)
                showBulkDialog = false
            }
        )
    }

    deletingMember?.let { member ->
        AlertDialog(
            onDismissRequest = { deletingMember = null },
            title = { Text("Xóa thành viên?") },
            text = { Text("Bạn có chắc muốn xóa \"${member.name}\" khỏi danh sách lớp không?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteMember(member)
                        deletingMember = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingMember = null }) {
                    Text("Hủy")
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Đặt lại số lượt trực?") },
            text = { Text("Toàn bộ số lượt trực của tất cả thành viên sẽ về 0 để bắt đầu chu kỳ mới.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetAllCounts()
                        showResetConfirm = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Đặt lại")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun EmptyRosterState(
    onAddSingle: () -> Unit,
    onAddBulk: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.img_empty_roster),
            contentDescription = stringResource(R.string.cd_empty_roster),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(24.dp))
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Chưa có ai trong danh sách",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Thêm từng bạn hoặc dán cả danh sách lớp (mỗi tên một dòng) để bắt đầu quay số và nhờ AI chọn.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onAddSingle,
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Thêm 1 bạn")
            }
            OutlinedButton(
                onClick = onAddBulk,
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Nhập nhanh")
            }
        }
    }
}

@Composable
private fun MemberRosterCard(
    member: Member,
    onTogglePresence: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MemberAvatar(name = member.name, size = 44.dp, dimmed = !member.present)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = member.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (member.present) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildList {
                        if (member.groupTag.isNotBlank()) add(member.groupTag)
                        if (member.note.isNotBlank()) add(member.note)
                        if (!member.present) add("Đang vắng")
                    }.joinToString(" • ")
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                DutyCountBadge(count = member.dutyCount)
                Spacer(Modifier.width(4.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Switch(
                        checked = member.present,
                        onCheckedChange = { onTogglePresence() }
                    )
                    Text(
                        text = if (member.present) "Có mặt" else "Vắng mặt",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (member.present) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.cd_edit_member),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_member),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddOrEditMemberDialog(
    initialMember: Member?,
    onDismiss: () -> Unit,
    onSave: (name: String, note: String, groupTag: String, present: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initialMember?.name.orEmpty()) }
    var groupTag by remember { mutableStateOf(initialMember?.groupTag.orEmpty()) }
    var note by remember { mutableStateOf(initialMember?.note.orEmpty()) }
    var present by remember { mutableStateOf(initialMember?.present ?: true) }
    val nameTrimmed = name.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialMember == null) "Thêm thành viên" else "Chỉnh sửa thông tin")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(ValidationBounds.MAX_NAME_LEN) },
                    label = { Text("Họ và tên *") },
                    placeholder = { Text("VD: Nguyễn Minh Anh") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("member_name_input")
                )
                OutlinedTextField(
                    value = groupTag,
                    onValueChange = { groupTag = it.take(ValidationBounds.MAX_GROUP_LEN) },
                    label = { Text("Tổ / nhóm (không bắt buộc)") },
                    placeholder = { Text("VD: Tổ 1") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(ValidationBounds.MAX_NOTE_LEN) },
                    label = { Text("Ghi chú cho AI (không bắt buộc)") },
                    placeholder = { Text("VD: Đau tay, tình nguyện...") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (initialMember != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Có mặt hôm nay", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = present, onCheckedChange = { present = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(nameTrimmed, note.trim(), groupTag.trim(), present) },
                enabled = nameTrimmed.isNotEmpty(),
                modifier = Modifier.testTag("save_member_button")
            ) {
                Text(if (initialMember == null) "Thêm" else "Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

@Composable
private fun BulkAddMembersDialog(
    onDismiss: () -> Unit,
    onSave: (rawNames: String, groupTag: String) -> Unit
) {
    var rawNames by remember { mutableStateOf("") }
    var groupTag by remember { mutableStateOf("") }
    val previewCount = remember(rawNames) {
        rawNames.split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinct().size
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nhập nhanh nhiều bạn") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Dán danh sách mỗi tên một dòng (hoặc ngăn cách bằng dấu phẩy).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rawNames,
                    onValueChange = { rawNames = it },
                    label = { Text("Danh sách tên ($previewCount bạn)") },
                    placeholder = { Text("Minh Anh\nQuốc Bảo\nThảo Vy\nGia Huy") },
                    minLines = 5,
                    maxLines = 8,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulk_names_input")
                )
                OutlinedTextField(
                    value = groupTag,
                    onValueChange = { groupTag = it.take(ValidationBounds.MAX_GROUP_LEN) },
                    label = { Text("Gắn nhãn tổ / nhóm chung (tùy chọn)") },
                    placeholder = { Text("VD: Tổ 2") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(rawNames, groupTag.trim()) },
                enabled = previewCount > 0,
                modifier = Modifier.testTag("confirm_bulk_add_button")
            ) {
                Text("Thêm $previewCount bạn")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}
