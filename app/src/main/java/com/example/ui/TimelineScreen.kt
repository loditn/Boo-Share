package com.example.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.crypto.PhotoEncoder
import com.example.data.CoupleSpace
import com.example.data.DecryptedMemory
import com.example.data.MemoryPayload
import com.example.data.MemoryType
import com.example.data.extractDisplayDomain
import com.example.ui.theme.MemoryEventAccent
import com.example.ui.theme.MemoryLinkAccent
import com.example.ui.theme.MemoryNoteAccent
import com.example.ui.theme.MemoryPhotoAccent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

val COUPLE_REACTION_EMOJIS = listOf("❤️", "🥰", "😂", "✨", "🔥", "🥹", "💋", "🎉")

@Composable
fun TimelineScreen(
    space: CoupleSpace,
    partnerName: String?,
    currentUserId: String,
    memories: List<DecryptedMemory>,
    selectedFilter: MemoryType?,
    onSelectFilter: (MemoryType?) -> Unit,
    onOpenMemory: (DecryptedMemory) -> Unit,
    onReact: (DecryptedMemory, String) -> Unit,
    onGoToVaultInvite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredMemories = remember(memories, selectedFilter) {
        if (selectedFilter == null) memories else memories.filter { it.type == selectedFilter }
    }

    val groupedByDate = remember(filteredMemories) {
        filteredMemories.groupBy { formatDateSectionHeader(it.sortTimeMs) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("shared_memories_timeline"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Editorial Space Header
        item(key = "header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Shared Memories",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = space.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = stringResource(R.string.cd_encrypted_badge),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "E2EE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                // Partner pairing banner when waiting for partner
                if (partnerName == null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onGoToVaultInvite)
                            .testTag("invite_partner_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GroupAdd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Waiting for your boo to join",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Tap to view invite code ${space.inviteCode} in Vault & Widget",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Chronological Filter Pills
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        TimelineFilterChip(
                            label = "All (${memories.size})",
                            selected = selectedFilter == null,
                            onClick = { onSelectFilter(null) },
                            tag = "filter_all"
                        )
                    }
                    item {
                        TimelineFilterChip(
                            label = "Photos",
                            selected = selectedFilter == MemoryType.PHOTO,
                            onClick = { onSelectFilter(MemoryType.PHOTO) },
                            tag = "filter_photos"
                        )
                    }
                    item {
                        TimelineFilterChip(
                            label = "Notes",
                            selected = selectedFilter == MemoryType.NOTE,
                            onClick = { onSelectFilter(MemoryType.NOTE) },
                            tag = "filter_notes"
                        )
                    }
                    item {
                        TimelineFilterChip(
                            label = "Links",
                            selected = selectedFilter == MemoryType.LINK,
                            onClick = { onSelectFilter(MemoryType.LINK) },
                            tag = "filter_links"
                        )
                    }
                    item {
                        TimelineFilterChip(
                            label = "Events",
                            selected = selectedFilter == MemoryType.EVENT,
                            onClick = { onSelectFilter(MemoryType.EVENT) },
                            tag = "filter_events"
                        )
                    }
                }
            }
        }

        if (filteredMemories.isEmpty()) {
            item(key = "empty") {
                EmptyTimelineCard(selectedFilter = selectedFilter)
            }
        } else {
            groupedByDate.forEach { (dateHeader, dayMemories) ->
                item(key = "date_$dateHeader") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp)
                    ) {
                        Text(
                            text = dateHeader.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                }

                items(dayMemories, key = { it.id }) { memory ->
                    TimelineEntryRow(
                        memory = memory,
                        isMine = memory.senderUid == currentUserId,
                        onOpen = { onOpenMemory(memory) },
                        onReact = { emoji -> onReact(memory, emoji) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        ),
        shape = RoundedCornerShape(50),
        modifier = Modifier.testTag(tag)
    )
}

@Composable
private fun TimelineEntryRow(
    memory: DecryptedMemory,
    isMine: Boolean,
    onOpen: () -> Unit,
    onReact: (String) -> Unit
) {
    val accentColor = memoryAccentColor(memory.type)
    var showQuickPicker by remember(memory.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        // Left Chronological Timeline Rail & Node Dot
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(24.dp)
                .padding(top = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(accentColor)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
            )
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(92.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
            )
        }

        Spacer(Modifier.width(10.dp))

        // Main Memory Card
        Column(modifier = Modifier.weight(1f)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(22.dp),
                tonalElevation = 1.dp,
                shadowElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpen)
                    .testTag("memory_card_${memory.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    // Metadata Header Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = memoryTypeIcon(memory.type),
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isMine) "You" else memory.senderName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = " · ${formatTimeOfDay(memory.sortTimeMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (memory.pinned) {
                            Icon(
                                imageVector = Icons.Filled.PushPin,
                                contentDescription = stringResource(R.string.cd_pin),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Type-Specific Card Content
                    when (val payload = memory.payload) {
                        is MemoryPayload.Photo -> PhotoTimelineContent(memory.id, payload)
                        is MemoryPayload.Note -> NoteTimelineContent(payload)
                        is MemoryPayload.Link -> LinkTimelineContent(payload)
                        is MemoryPayload.Event -> EventTimelineContent(payload)
                    }

                    Spacer(Modifier.height(10.dp))

                    // Footer: Emoji Reaction Pill + Quick React Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!memory.reaction.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .clickable { showQuickPicker = !showQuickPicker }
                                        .testTag("reaction_badge_${memory.id}")
                                ) {
                                    Text(
                                        text = memory.reaction,
                                        fontSize = 15.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .clickable { showQuickPicker = !showQuickPicker }
                                    .testTag("react_button_${memory.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AddReaction,
                                        contentDescription = "Add emoji reaction",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (memory.reaction.isNullOrBlank()) "React" else "Change",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Tap for details",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    AnimatedVisibility(visible = showQuickPicker) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(COUPLE_REACTION_EMOJIS) { emoji ->
                                val isSelected = memory.reaction == emoji
                                Surface(
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .clickable {
                                            onReact(emoji)
                                            showQuickPicker = false
                                        }
                                        .testTag("quick_emoji_${memory.id}_$emoji")
                                ) {
                                    Text(
                                        text = emoji,
                                        fontSize = 18.sp,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoTimelineContent(memoryId: String, payload: MemoryPayload.Photo) {
    val bitmap = remember(memoryId, payload.photoBase64) {
        PhotoEncoder.decodeBase64Bitmap(memoryId, payload.photoBase64)
    }
    Column {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = payload.caption.ifBlank { "Shared photo" },
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
        }
        if (payload.caption.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = payload.caption,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (payload.locationLabel.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = payload.locationLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NoteTimelineContent(payload: MemoryPayload.Note) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = payload.moodTag.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MemoryNoteAccent,
                letterSpacing = 0.8.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = payload.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = payload.body,
                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Normal),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LinkTimelineContent(payload: MemoryPayload.Link) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = extractDisplayDomain(payload.url).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MemoryLinkAccent,
                letterSpacing = 0.6.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = payload.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (payload.comment.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = payload.comment,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EventTimelineContent(payload: MemoryPayload.Event) {
    val monthFmt = remember { SimpleDateFormat("MMM", Locale.getDefault()) }
    val dayFmt = remember { SimpleDateFormat("d", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()) }
    val startDate = remember(payload.startEpochMs) { Date(payload.startEpochMs) }

    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Calendar date stub
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(width = 54.dp, height = 58.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Text(
                        text = monthFmt.format(startDate).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MemoryEventAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = dayFmt.format(startDate),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = payload.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (payload.allDay) {
                        SimpleDateFormat("EEE, MMM d · All Day", Locale.getDefault()).format(startDate)
                    } else {
                        timeFmt.format(startDate)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (payload.location.isNotBlank()) {
                    Text(
                        text = payload.location,
                        style = MaterialTheme.typography.bodySmall,
                        color = MemoryEventAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyTimelineCard(selectedFilter: MemoryType?) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(26.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_moments_1796406280453),
                contentDescription = stringResource(R.string.cd_empty_memories),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = when (selectedFilter) {
                    MemoryType.PHOTO -> "No encrypted photos yet"
                    MemoryType.NOTE -> "No love notes yet"
                    MemoryType.LINK -> "No shared links yet"
                    MemoryType.EVENT -> "No shared dates planned yet"
                    null -> "Start your Shared Memories timeline"
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Tap the + Share button below to send a private photo, note, link, or calendar event—your latest photo or note also updates your home screen widget.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun memoryAccentColor(type: MemoryType): Color = when (type) {
    MemoryType.PHOTO -> MemoryPhotoAccent
    MemoryType.NOTE -> MemoryNoteAccent
    MemoryType.LINK -> MemoryLinkAccent
    MemoryType.EVENT -> MemoryEventAccent
}

fun memoryTypeIcon(type: MemoryType) = when (type) {
    MemoryType.PHOTO -> Icons.Filled.PhotoCamera
    MemoryType.NOTE -> Icons.Filled.EditNote
    MemoryType.LINK -> Icons.Filled.Link
    MemoryType.EVENT -> Icons.Filled.CalendarMonth
}

fun formatDateSectionHeader(epochMs: Long): String {
    if (epochMs <= 0L) return "Just Now"
    val target = Calendar.getInstance().apply { timeInMillis = epochMs }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        sameDay(target, today) -> "Today"
        sameDay(target, yesterday) -> "Yesterday"
        else -> SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault()).format(Date(epochMs))
    }
}

fun formatTimeOfDay(epochMs: Long): String {
    if (epochMs <= 0L) return "Now"
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochMs))
}

private fun sameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
