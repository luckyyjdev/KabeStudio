package com.bgstudio.app.ui.projects

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bgstudio.app.data.HistoryEntry
import com.bgstudio.app.ui.theme.StudioError
import com.bgstudio.app.ui.theme.StudioObsidian
import com.bgstudio.app.ui.theme.StudioOutline
import com.bgstudio.app.ui.theme.StudioPrimary
import com.bgstudio.app.ui.theme.StudioPrimaryContainer
import com.bgstudio.app.ui.theme.StudioSecondary
import com.bgstudio.app.ui.theme.StudioSurface
import com.bgstudio.app.ui.theme.StudioSurfaceElevated
import com.bgstudio.app.ui.theme.StudioTextPrimary
import com.bgstudio.app.ui.theme.StudioTextSecondary
import com.bgstudio.app.ui.util.ThumbnailCache

private enum class ProjectFilter(val label: String) {
    ALL("全部"),
    PINNED("已置顶"),
    STYLED("已调色")
}

@Composable
fun ProjectsScreen(
    projects: List<HistoryEntry>,
    onBack: () -> Unit,
    onCreateNew: () -> Unit,
    onOpenProject: (HistoryEntry) -> Unit,
    onRenameProject: (HistoryEntry, String) -> Unit,
    onTogglePin: (HistoryEntry) -> Unit,
    onDuplicateProject: (HistoryEntry) -> Unit,
    onDeleteProject: (HistoryEntry) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(ProjectFilter.ALL) }
    var renamingTarget by remember { mutableStateOf<HistoryEntry?>(null) }
    var deletingTarget by remember { mutableStateOf<HistoryEntry?>(null) }

    val filteredProjects = remember(projects, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        projects.filter { entry ->
            val matchesFilter = when (activeFilter) {
                ProjectFilter.ALL -> true
                ProjectFilter.PINNED -> entry.isPinned
                ProjectFilter.STYLED -> !entry.adjustments.isDefault
            }
            val matchesSearch = q.isEmpty() ||
                entry.displayName.lowercase().contains(q) ||
                entry.styleLabel.lowercase().contains(q)
            matchesFilter && matchesSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = StudioTextPrimary
                    )
                }
                Column {
                    Text(
                        text = "全部壁纸项目",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = StudioTextPrimary
                    )
                    Text(
                        text = "共 ${projects.size} 个项目",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(StudioPrimary)
                    .clickable(onClick = onCreateNew)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "新建项目",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Search Box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("搜索项目名称或风格...", color = StudioTextSecondary, fontSize = 14.sp) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = StudioTextSecondary)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "清除", tint = StudioTextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = StudioSurface,
                unfocusedContainerColor = StudioSurface,
                focusedBorderColor = StudioPrimary,
                unfocusedBorderColor = StudioOutline.copy(alpha = 0.5f),
                focusedTextColor = StudioTextPrimary,
                unfocusedTextColor = StudioTextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProjectFilter.entries.forEach { filter ->
                val selected = activeFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { activeFilter = filter },
                    label = { Text(filter.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioPrimaryContainer,
                        selectedLabelColor = StudioTextPrimary,
                        containerColor = StudioSurfaceElevated,
                        labelColor = StudioTextSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filteredProjects.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = StudioTextSecondary.copy(alpha = 0.6f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (projects.isEmpty()) "还没有壁纸项目，点击右上角新建吧" else "没有找到匹配的项目",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextSecondary
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredProjects, key = { it.id }) { entry ->
                    ProjectGridCard(
                        entry = entry,
                        onOpen = { onOpenProject(entry) },
                        onRename = { renamingTarget = entry },
                        onTogglePin = { onTogglePin(entry) },
                        onDuplicate = { onDuplicateProject(entry) },
                        onDelete = { deletingTarget = entry }
                    )
                }
            }
        }
    }

    val target = renamingTarget
    if (target != null) {
        var draftName by remember(target.id) { mutableStateOf(target.displayName) }
        AlertDialog(
            onDismissRequest = { renamingTarget = null },
            title = { Text("重命名壁纸项目") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameProject(target, draftName)
                        renamingTarget = null
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTarget = null }) {
                    Text("取消")
                }
            }
        )
    }

    val deleteCandidate = deletingTarget
    if (deleteCandidate != null) {
        AlertDialog(
            onDismissRequest = { deletingTarget = null },
            containerColor = StudioSurfaceElevated,
            title = { Text("删除项目", color = StudioTextPrimary) },
            text = {
                Text(
                    "确定要删除「${deleteCandidate.displayName}」吗？原图、超分缓存与编辑参数将被永久清除。",
                    color = StudioTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingTarget = null
                        onDeleteProject(deleteCandidate)
                    }
                ) {
                    Text("删除", color = StudioError, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTarget = null }) {
                    Text("取消", color = StudioTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ProjectGridCard(
    entry: HistoryEntry,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onTogglePin: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val thumbBitmap = produceState<ImageBitmap?>(
        initialValue = ThumbnailCache.getCached(entry.thumbPath, entry.updatedAt),
        key1 = entry.thumbPath,
        key2 = entry.updatedAt
    ) {
        if (value == null) {
            value = ThumbnailCache.load(entry.thumbPath, entry.updatedAt)
        }
    }

    val timeText = remember(entry.updatedAt) { HistoryEntry.formatTimestamp(entry.updatedAt) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(StudioSurfaceElevated)
            .border(
                width = if (entry.isPinned) 1.5.dp else 1.dp,
                color = if (entry.isPinned) StudioPrimary.copy(alpha = 0.7f) else StudioOutline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onOpen)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.76f)
                .background(Color(0xFF101218))
        ) {
            val bmp = thumbBitmap.value
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = entry.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Pin indicator badge
            if (entry.isPinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(StudioPrimary.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "已置顶",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            // Overflow Action Menu
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f))
                        .clickable { menuExpanded = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "项目操作",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = StudioSurface
                ) {
                    DropdownMenuItem(
                        text = { Text("重命名", color = StudioTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = StudioTextSecondary) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (entry.isPinned) "取消置顶" else "置顶收藏", color = StudioTextPrimary) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.PushPin,
                                null,
                                tint = if (entry.isPinned) StudioPrimary else StudioTextSecondary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onTogglePin()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("复制副本", color = StudioTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = StudioTextSecondary) },
                        onClick = {
                            menuExpanded = false
                            onDuplicate()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("删除项目", color = StudioError) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = StudioError) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }

            // Bottom style badge + resolution
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.styleLabel,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
                if (entry.isUpscaled) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = entry.upscaleLabel ?: "已超分",
                        color = Color(0xFF34D399),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                text = entry.displayName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = StudioTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (entry.isUpscaled && entry.upscaledWidth > 0 && entry.upscaledHeight > 0) {
                        "${entry.upscaledWidth}×${entry.upscaledHeight}"
                    } else {
                        "${entry.width}×${entry.height}"
                    },
                    fontSize = 10.sp,
                    color = if (entry.isUpscaled) Color(0xFF34D399) else StudioSecondary
                )
                Text(
                    text = timeText,
                    fontSize = 10.sp,
                    color = StudioTextSecondary
                )
            }
        }
    }
}
