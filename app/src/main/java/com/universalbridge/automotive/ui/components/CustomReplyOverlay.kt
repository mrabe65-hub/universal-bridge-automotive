package com.universalbridge.automotive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalbridge.automotive.core.model.QuickMessage
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette
import com.universalbridge.automotive.ui.theme.PlatformStyle
import com.universalbridge.automotive.ui.widgets.PRESET_QUICK_REPLIES

/**
 * Parked-only custom text reply composer overlay.
 * Enforces NHTSA parked safety (automatically dismissed if vehicle begins moving),
 * adapts cleanly to landscape soft keyboards via [imePadding], and lets drivers
 * pick any active conversation thread or tap expanded presets.
 */
@Composable
fun CustomReplyOverlay(
    messages: List<QuickMessage>,
    selectedMessageId: String?,
    draft: String,
    isMotionLocked: Boolean,
    platformStyle: PlatformStyle,
    onSelectTarget: (String) -> Unit,
    onDraftChange: (String) -> Unit,
    onSendCustom: () -> Unit,
    onSendPreset: (String, String?, String?) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val selectedMessage = messages.firstOrNull { it.id == selectedMessageId }
        ?: messages.firstOrNull { it.canReply }
        ?: messages.firstOrNull()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(onClick = onClose)
            .imePadding()
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clickable(enabled = false) {},
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = platformStyle.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = if (selectedMessage != null) {
                                    "Reply to ${selectedMessage.sender}"
                                } else {
                                    "Custom Reply (Parked Only)"
                                },
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = selectedMessage?.preview ?: "Type a message while parked or choose a preset below.",
                                color = palette.muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable(onClick = onClose),
                    ) {
                        Text(
                            text = "Close",
                            color = palette.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                // Thread switcher pills if multiple distinct senders exist
                val distinctTargets = messages.distinctBy { it.notificationKey ?: it.sender }.take(6)
                if (distinctTargets.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        distinctTargets.forEach { candidate ->
                            val isSelected = candidate.id == selectedMessage?.id ||
                                (candidate.notificationKey != null && candidate.notificationKey == selectedMessage?.notificationKey)
                            Surface(
                                color = if (isSelected) platformStyle.accent else palette.surfaceAlt,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.clickable { onSelectTarget(candidate.id) },
                            ) {
                                Text(
                                    text = candidate.sender,
                                    color = if (isSelected) Color.White else palette.text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.border)

                if (isMotionLocked) {
                    Surface(
                        color = Color(0x28F59E0B),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0x88F59E0B)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Vehicle in motion — custom keyboard reply is locked until shifted to Park (P). Use quick presets below.",
                            color = palette.text,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = onDraftChange,
                            placeholder = { Text("Type your custom reply...", fontSize = 13.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { if (draft.isNotBlank()) onSendCustom() }),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = onSendCustom,
                            enabled = draft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = platformStyle.accent),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(50.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send custom reply",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("Send", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Text(
                    text = "QUICK PRESETS (1-TAP SEND)",
                    color = palette.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PRESET_QUICK_REPLIES.forEach { preset ->
                        Surface(
                            color = palette.surfaceAlt,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.clickable {
                                onSendPreset(preset, selectedMessage?.notificationKey, selectedMessage?.sender)
                                onClose()
                            },
                        ) {
                            Text(
                                text = preset,
                                color = palette.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
