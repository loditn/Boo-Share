package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CoupleSpace
import com.example.data.MemoryType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.widget.BooShareWidgetProvider
import com.example.widget.WidgetDisplaySnapshot
import com.example.widget.WidgetSnapshotStore

@Composable
fun VaultAndWidgetScreen(
    space: CoupleSpace,
    partnerName: String?,
    myDisplayName: String,
    safetyFingerprint: String,
    widgetSnapshot: WidgetDisplaySnapshot?,
    partnerOnlyWidget: Boolean,
    onTogglePartnerOnlyWidget: (Boolean) -> Unit,
    onNotify: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val widgetStore = remember(context) { WidgetSnapshotStore(context) }
    val previewBitmap = remember(widgetSnapshot?.memoryId, widgetSnapshot?.photoPath) {
        widgetStore.loadPhotoBitmap()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("vault_and_widget_screen"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "vault_header") {
            Column {
                Text(
                    text = "Vault & Widget",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Home screen widget & end-to-end encryption",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live Home Screen Widget Preview & Pinning Card
        item(key = "widget_section") {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(26.dp),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Widgets,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Home Screen Widget",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Displays the latest decrypted photo or love note right on your Android home screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(14.dp))

                    // Live Widget Preview Frame
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(168.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFFFAF6F1))
                            .border(1.dp, Color(0xFFE5D8CA), RoundedCornerShape(24.dp))
                    ) {
                        if (widgetSnapshot != null && widgetSnapshot.type == MemoryType.PHOTO && previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "Widget photo preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, Color(0xCC251D1A))
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    color = Color(0xCC251D1A),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = if (widgetSnapshot.fromPartner) {
                                            "FROM ${widgetSnapshot.senderName.uppercase()}"
                                        } else {
                                            "BOO SHARE"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFFFBF8),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = widgetSnapshot.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color(0xFFFFFBF8),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${widgetSnapshot.senderName} · ${widgetSnapshot.timeLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFE9DDD4)
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (widgetSnapshot != null) {
                                            "BOO SHARE · NOTE"
                                        } else {
                                            "BOO SHARE · PRIVATE"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFA8443A),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = widgetSnapshot?.timeLabel ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF7D6B63)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = widgetSnapshot?.title ?: stringResource(R.string.widget_empty_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color(0xFF251D1A),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = widgetSnapshot?.body ?: stringResource(R.string.widget_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF594A44),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (widgetSnapshot != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "— ${widgetSnapshot.senderName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFFA8443A)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Prioritize partner's latest",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Shows your partner's newest photo or note first",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = partnerOnlyWidget,
                            onCheckedChange = onTogglePartnerOnlyWidget,
                            modifier = Modifier.testTag("widget_partner_only_switch")
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Button(
                        onClick = {
                            val pinned = BooShareWidgetProvider.requestPinWidget(context)
                            if (pinned) {
                                onNotify("Confirm on your home screen to place the Boo Share widget.")
                            } else {
                                onNotify("Long-press your home screen -> Widgets -> Boo Share Moment to add.")
                            }
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("pin_home_widget_button")
                    ) {
                        Icon(Icons.Filled.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add Widget to Home Screen")
                    }
                }
            }
        }

        // Couple Pairing & Invite Card
        item(key = "pairing_section") {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(26.dp),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(text = space.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = if (partnerName != null) {
                                    "Paired: $myDisplayName & $partnerName"
                                } else {
                                    "$myDisplayName · Waiting for partner to join"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "INVITE CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = space.inviteCode,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    letterSpacing = 2.sp
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("invite_code_text")
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (partnerName == null) {
                                    "Share this code + your secret passphrase privately so your partner can pair."
                                } else {
                                    "Space is locked to 2 members. No one else can join."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (partnerName == null) {
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Boo Share Invite Code", space.inviteCode))
                                    onNotify("Invite code ${space.inviteCode} copied!")
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_invite_code_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.cd_copy), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Code")
                            }
                            Button(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join our private Boo Share space \"${space.name}\" using invite code: ${space.inviteCode} (ask me for our secret passphrase!)."
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Invite Code"))
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_invite_code_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.cd_share), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
                            }
                        }
                    }
                }
            }
        }

        // End-to-End Encryption & Safety Number Card
        item(key = "e2ee_card") {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "End-to-End Encryption Active",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Photos, notes, links, and calendar events are encrypted on-device using AES-256-GCM with a key derived via PBKDF2-SHA256 and wrapped in Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "SAFETY KEY FINGERPRINT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = safetyFingerprint,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sign Out Action
        item(key = "sign_out_section") {
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("vault_sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}
