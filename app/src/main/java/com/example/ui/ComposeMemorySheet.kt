package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.MemoryType
import com.example.data.sanitizeWebUrl
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val NOTE_MOOD_TAGS = listOf("Love Note", "Thinking of You", "Gratitude", "Little Reminder", "Inside Joke")
private val QUICK_HOURS = listOf(9 to "9:00 AM", 12 to "12:00 PM", 15 to "3:00 PM", 18 to "6:00 PM", 19 to "7:00 PM", 20 to "8:00 PM")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeMemorySheet(
    initialType: MemoryType = MemoryType.NOTE,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSendPhoto: (Uri, String, String) -> Unit,
    onSendNote: (String, String, String) -> Unit,
    onSendLink: (String, String, String) -> Unit,
    onSendEvent: (String, Long, Long, String, String, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeType by remember { mutableStateOf(initialType) }

    // Photo state (zero-permission Android Photo Picker)
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var photoCaption by remember { mutableStateOf("") }
    var photoLocation by remember { mutableStateOf("") }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
        }
    }

    // Note state
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var noteMood by remember { mutableStateOf(NOTE_MOOD_TAGS.first()) }

    // Link state
    var linkTitle by remember { mutableStateOf("") }
    var linkUrl by remember { mutableStateOf("") }
    var linkComment by remember { mutableStateOf("") }

    // Event state
    var eventTitle by remember { mutableStateOf("") }
    var eventLocation by remember { mutableStateOf("") }
    var eventNotes by remember { mutableStateOf("") }
    var eventAllDay by remember { mutableStateOf(false) }
    var selectedDateMillis by remember {
        mutableLongStateOf(
            Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 19)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }.timeInMillis
        )
    }
    var selectedHour by remember { mutableIntStateOf(19) }
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Share a Memory",
                    style = MaterialTheme.typography.headlineSmall
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Encrypted",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // Type selector pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ComposeTypePill(
                    label = "Photo",
                    icon = Icons.Filled.PhotoCamera,
                    selected = activeType == MemoryType.PHOTO,
                    onClick = { activeType = MemoryType.PHOTO },
                    modifier = Modifier.weight(1f).testTag("compose_tab_photo")
                )
                ComposeTypePill(
                    label = "Note",
                    icon = Icons.Filled.EditNote,
                    selected = activeType == MemoryType.NOTE,
                    onClick = { activeType = MemoryType.NOTE },
                    modifier = Modifier.weight(1f).testTag("compose_tab_note")
                )
                ComposeTypePill(
                    label = "Link",
                    icon = Icons.Filled.Link,
                    selected = activeType == MemoryType.LINK,
                    onClick = { activeType = MemoryType.LINK },
                    modifier = Modifier.weight(1f).testTag("compose_tab_link")
                )
                ComposeTypePill(
                    label = "Event",
                    icon = Icons.Filled.CalendarMonth,
                    selected = activeType == MemoryType.EVENT,
                    onClick = { activeType = MemoryType.EVENT },
                    modifier = Modifier.weight(1f).testTag("compose_tab_event")
                )
            }

            when (activeType) {
                MemoryType.PHOTO -> {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .testTag("pick_photo_button")
                    ) {
                        Icon(
                            imageVector = if (pickedPhotoUri != null) Icons.Filled.CheckCircle else Icons.Filled.AddPhotoAlternate,
                            contentDescription = null,
                            tint = if (pickedPhotoUri != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (pickedPhotoUri != null) "Photo selected — tap to change" else "Choose Photo from Library"
                        )
                    }

                    OutlinedTextField(
                        value = photoCaption,
                        onValueChange = { photoCaption = it },
                        label = { Text("Caption") },
                        placeholder = { Text("Add a sweet note about this photo...") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("photo_caption_input")
                    )

                    OutlinedTextField(
                        value = photoLocation,
                        onValueChange = { photoLocation = it },
                        label = { Text("Place (optional)") },
                        placeholder = { Text("e.g., Sunday Coffee Shop") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            pickedPhotoUri?.let { uri ->
                                onSendPhoto(uri, photoCaption, photoLocation)
                                onDismiss()
                            }
                        },
                        enabled = !isBusy && pickedPhotoUri != null,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("send_photo_button")
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(20.dp))
                        else Text("Encrypt & Share Photo")
                    }
                }

                MemoryType.NOTE -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(NOTE_MOOD_TAGS) { tag ->
                            FilterChip(
                                selected = noteMood == tag,
                                onClick = { noteMood = tag },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Title") },
                        placeholder = { Text("e.g., Good morning, love") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("note_title_input")
                    )

                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("Your Note") },
                        placeholder = { Text("Write something only the two of you can read...") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("note_body_input")
                    )

                    Button(
                        onClick = {
                            onSendNote(noteTitle, noteBody, noteMood)
                            onDismiss()
                        },
                        enabled = !isBusy && noteBody.trim().isNotEmpty(),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("send_note_button")
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(20.dp))
                        else Text("Encrypt & Send Note")
                    }
                }

                MemoryType.LINK -> {
                    val urlValid = remember(linkUrl) { sanitizeWebUrl(linkUrl) != null }
                    OutlinedTextField(
                        value = linkUrl,
                        onValueChange = { linkUrl = it },
                        label = { Text("Web Link (https://...)") },
                        placeholder = { Text("https://example.com/date-spot") },
                        isError = linkUrl.isNotBlank() && !urlValid,
                        supportingText = {
                            if (linkUrl.isNotBlank() && !urlValid) {
                                Text("Enter a valid http:// or https:// web address")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_url_input")
                    )

                    OutlinedTextField(
                        value = linkTitle,
                        onValueChange = { linkTitle = it },
                        label = { Text("Title") },
                        placeholder = { Text("e.g., Cozy Italian spot for Friday") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_title_input")
                    )

                    OutlinedTextField(
                        value = linkComment,
                        onValueChange = { linkComment = it },
                        label = { Text("Comment (optional)") },
                        placeholder = { Text("Why you saved this...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSendLink(linkTitle, linkUrl, linkComment)
                            onDismiss()
                        },
                        enabled = !isBusy && urlValid,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("send_link_button")
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(20.dp))
                        else Text("Encrypt & Share Link")
                    }
                }

                MemoryType.EVENT -> {
                    val dateFmt = remember { SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault()) }

                    OutlinedTextField(
                        value = eventTitle,
                        onValueChange = { eventTitle = it },
                        label = { Text("Event Title") },
                        placeholder = { Text("e.g., Sunset Picnic or Anniversary Dinner") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("event_title_input")
                    )

                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("event_date_button")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(dateFmt.format(Date(selectedDateMillis)))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("All-day event", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = eventAllDay, onCheckedChange = { eventAllDay = it })
                    }

                    if (!eventAllDay) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(QUICK_HOURS) { (hour, label) ->
                                FilterChip(
                                    selected = selectedHour == hour,
                                    onClick = { selectedHour = hour },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = eventLocation,
                        onValueChange = { eventLocation = it },
                        label = { Text("Location (optional)") },
                        placeholder = { Text("e.g., Botanical Gardens") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = eventNotes,
                        onValueChange = { eventNotes = it },
                        label = { Text("Details (optional)") },
                        placeholder = { Text("What to bring or plan...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val cal = Calendar.getInstance().apply {
                                timeInMillis = selectedDateMillis
                                set(Calendar.HOUR_OF_DAY, if (eventAllDay) 0 else selectedHour)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            val startMs = cal.timeInMillis
                            val endMs = if (eventAllDay) startMs + 86_400_000L else startMs + 7_200_000L
                            onSendEvent(eventTitle, startMs, endMs, eventLocation, eventNotes, eventAllDay)
                            onDismiss()
                        },
                        enabled = !isBusy && eventTitle.trim().isNotEmpty(),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("send_event_button")
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(20.dp))
                        else Text("Encrypt & Add to Calendar")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMillis ->
                            // Adjust UTC midnight to local calendar day cleanly
                            val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = utcMillis
                            }
                            val localCal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                            }
                            selectedDateMillis = localCal.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Done")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun ComposeTypePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
