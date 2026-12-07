package com.rpideas.secretmessage.preview.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.chat.ChatTimerPolicy
import com.rpideas.secretmessage.preview.chat.MessageTicks
import com.rpideas.secretmessage.preview.model.EphemeralMessage
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageDeliveryState
import com.rpideas.secretmessage.preview.model.VectorStroke
import com.rpideas.secretmessage.preview.transport.MlsSessionStatus
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

/** Times are local first-observed times, not the other device's clock. */
internal data class ChatInlineTimelineItem(val key: String, val timelineMillis: Long)
private data class ChatTimelineRow(val key: String, val time: Long, val message: EphemeralMessage? = null,
                                   val inline: ChatInlineTimelineItem? = null)

@Composable
internal fun ChatScreen(
    messages: List<EphemeralMessage>,
    composer: List<InlineSegment>,
    canSend: Boolean,
    nowElapsedMillis: Long,
    sessionStatus: MlsSessionStatus,
    statusDescription: String,
    notice: String?,
    onReplaceTrailingText: (String) -> Boolean,
    onBackspace: () -> Unit,
    onInsertInlineGlyph: (List<VectorStroke>, Float) -> Unit,
    onSendInlineMessage: () -> Unit,
    onSendFullPicture: (List<VectorStroke>) -> Unit,
    onOpenSettings: () -> Unit,
    onChatVisibilityChanged: (Boolean) -> Unit,
    /** Delete one message on both phones. Defaulted so existing callers still compile. */
    onDeleteMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    wording: ChatWording = ChatWording.Preview,
    /** Shows an End button in the header when a build can end a live session. */
    onEndChat: (() -> Unit)? = null,
    headerActions: @Composable () -> Unit = {},
    chatControls: @Composable () -> Unit = {},
    inlineItemVisible: Boolean = false,
    inlineItem: @Composable () -> Unit = {},
    inlineItems: List<ChatInlineTimelineItem> = emptyList(),
    inlineItemContent: @Composable (ChatInlineTimelineItem) -> Unit = {},
    /** The "+" beside Send: files and the voice recorder, when this chat can send them. */
    plusMenu: @Composable () -> Unit = {},
    headerTitle: String = "Secret Message",
) {
    val listState = rememberLazyListState()
    val currentVisibilityCallback by rememberUpdatedState(onChatVisibilityChanged)

    DisposableEffect(Unit) {
        currentVisibilityCallback(true)
        onDispose { currentVisibilityCallback(false) }
    }

    // Leading items: notice, status, optional message, then messages (or the empty notice) and a footer.
    // A build may leave out the notice card, the badge and the footer by giving them blank wording.
    val showNoticeCard = wording.noticeTitle.isNotBlank() || wording.noticeBody.isNotBlank()
    val showFooter = wording.footer.isNotBlank()
    val leadingItems = (if (showNoticeCard) 1 else 0) + 1 + (if (notice != null) 1 else 0)
    val timeline = (messages.map { ChatTimelineRow("message:" + it.id, it.timelineMillis ?: 0L, message = it) } +
        inlineItems.map { ChatTimelineRow("attachment:" + it.key, it.timelineMillis, inline = it) }).sortedBy { it.time }
    val totalItems = leadingItems + (if (timeline.isEmpty() && !inlineItemVisible) 1 else timeline.size) +
        (if (inlineItemVisible) 1 else 0) + (if (showFooter) 1 else 0)
    LaunchedEffect(timeline.map { it.key }, inlineItemVisible) {
        if (timeline.isNotEmpty() || inlineItemVisible) listState.animateScrollToItem(totalItems - 1)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Short screens (for example landscape) keep a shorter composer so the controls stay visible.
        val compact = maxHeight < 600.dp
        // The drawing pad aims for about half of this screen's height (owner request after testing 0.2.0).
        val padSide = DrawingPadLayout.padSideDp(maxWidth.value, maxHeight.value).dp
        Column(
            // No outer vertical padding: the header, controls and list sit close together. The
            // owner circled the empty bands above and below the header twice — "the chat window
            // still has more space, remove gaps". Three small gaps stacked up here (this padding,
            // the list's content padding and the item spacing) and read as one wide band; the
            // other two are tightened at the list below, and this one is simply gone.
            modifier = Modifier.fillMaxSize(),
        ) {
            // The header and the messages are inset so they do not touch the screen edge. The
            // composer deliberately is not: the keyboard inside it is a full-width Android view,
            // and this horizontal padding was the strip of empty space the owner saw down both
            // sides of the keys.
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                PreviewHeader(wording = wording, onOpenSettings = onOpenSettings, onEndChat = onEndChat,
                    headerActions = headerActions, headerTitle = headerTitle)
                chatControls()
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showNoticeCard) {
                    item { LocalOnlyNotice(wording) }
                }
                item {
                    ConnectionStatusCard(
                        sessionStatus = sessionStatus,
                        statusDescription = statusDescription,
                        pairingLabel = wording.pairingLabel,
                        previewDisclosure = wording == ChatWording.Preview,
                    )
                }
                if (notice != null) {
                    item { Text(text = notice, color = Warm, fontSize = 12.sp) }
                }
                if (timeline.isEmpty() && !inlineItemVisible) {
                    item {
                        EmptyChatNotice(
                            wording,
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp),
                        )
                    }
                } else {
                    items(timeline, key = { it.key }) { row ->
                        if (row.message != null) MessageBubble(
                            message = row.message,
                            nowElapsedMillis = nowElapsedMillis,
                            onDelete = onDeleteMessage,
                        ) else row.inline?.let { inlineItemContent(it) }
                    }
                }
                if (inlineItemVisible) item(key = "inline-attachment") { inlineItem() }
                if (showFooter) {
                    item {
                        Text(
                            text = wording.footer,
                            modifier = Modifier.fillMaxWidth(),
                            color = Muted,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            CustomInputDeck(
                composerSegments = composer,
                canSend = canSend,
                onReplaceTrailingText = onReplaceTrailingText,
                onBackspace = onBackspace,
                onInsertInlineGlyph = onInsertInlineGlyph,
                onSendInlineMessage = onSendInlineMessage,
                onSendFullPicture = onSendFullPicture,
                padSide = padSide,
                compact = compact,
                plusMenu = plusMenu,
            )
        }
    }
}

@Composable
private fun PreviewHeader(wording: ChatWording, onOpenSettings: () -> Unit, onEndChat: (() -> Unit)?,
                          headerActions: @Composable () -> Unit, headerTitle: String) {
    Column(Modifier.fillMaxWidth()) {
        // Row one is the other phone's name, alone and across the full width. The name used to
        // share a row with six controls, so "சசிகலா" was cut to "சசிக" — a person's own name is the
        // one thing in this bar that must always be readable in full.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(12.dp),
                color = PanelRaised,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, tint = Accent)
                }
            }
            Text(
                headerTitle,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (wording.badge.isNotBlank()) {
                Surface(shape = CircleShape, color = Color(0xFF3A3026)) {
                    Text(
                        wording.badge,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        color = Warm,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (onEndChat != null) {
                TextButton(onClick = onEndChat) { Text(t("End"), color = Warm, fontWeight = FontWeight.Bold) }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = wording.settingsButtonDescription, tint = Accent)
            }
        }
        // Row two: the call, video and diagnostics controls, which are what crowded the name out.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                wording.subtitle,
                modifier = Modifier.weight(1f).padding(start = 2.dp),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Muted,
                maxLines = 1,
            )
            headerActions()
        }
    }
}

@Composable
private fun LocalOnlyNotice(wording: ChatWording) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF342B20),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text(
                wording.noticeTitle,
                color = Warm,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                wording.noticeBody,
                modifier = Modifier.padding(top = 3.dp),
                color = Color(0xFFFFE6C7),
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun ConnectionStatusCard(sessionStatus: MlsSessionStatus, statusDescription: String, pairingLabel: String,
                                 previewDisclosure: Boolean) {
    // Owner request, 1.2.0: the chat must not be full of text. This was a two-line card with a
    // sentence under it; it is now a dot and one word. The sentence is still spoken to a screen
    // reader through the content description, so nothing is lost for someone who needs it.
    val label = when (sessionStatus) {
        MlsSessionStatus.DISCONNECTED -> if (previewDisclosure) t("Not connected") else t("Off")
        MlsSessionStatus.AWAITING_MLS_WELCOME_OR_KEYPACKAGE -> t("Connecting")
        MlsSessionStatus.VERIFYING_MLS_EPOCH_AUTHENTICATION -> t("Checking")
        MlsSessionStatus.CONNECTED_MLS_VERIFIED -> t("Live")
        MlsSessionStatus.ERROR -> t("Error")
    }
    val connected = sessionStatus == MlsSessionStatus.CONNECTED_MLS_VERIFIED
    val spoken = listOf(label, pairingLabel, statusDescription).filter { it.isNotBlank() }.joinToString(". ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(7.dp),
            shape = CircleShape,
            color = if (connected) SendGreen else Warm,
        ) {}
        Text(
            label,
            modifier = Modifier.padding(start = 6.dp),
            color = Muted,
            fontSize = 11.sp,
        )
        if (previewDisclosure) {
            Spacer(Modifier.weight(1f))
            Text(pairingLabel, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun EmptyChatNotice(wording: ChatWording, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 300.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(wording.emptyTitle, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                wording.emptyBody,
                modifier = Modifier.padding(top = 6.dp),
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(message: EphemeralMessage, nowElapsedMillis: Long, onDelete: (String) -> Unit = {}) {
    val alignment = if (message.isFromLocalUser) Arrangement.End else Arrangement.Start
    // Long press selects the message and reveals Delete; tapping Delete removes it on both phones.
    // Deleting straight from a long press was too easy to do by accident — the owner asked for the
    // two-step version, which is also how every other messenger behaves.
    var showDelete by remember(message.id) { mutableStateOf(false) }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = alignment) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .combinedClickable(
                    onClick = { if (showDelete) showDelete = false },
                    onLongClick = { showDelete = true },
                )
                .semantics {
                    contentDescription = if (showDelete) {
                        t("Delete this message")
                    } else if (message.isFromLocalUser) {
                        t("Your message. Long press for delete.")
                    } else {
                        t("Message received. Long press for delete.")
                    }
                }
                .clip(RoundedCornerShape(16.dp))
                .background(if (message.isFromLocalUser) PanelRaised else Panel)
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            val content = message.content
            if (content.fullPictureStrokes.isNotEmpty()) {
                VectorStrokeThumbnail(
                    strokes = content.fullPictureStrokes,
                    modifier = Modifier
                        .semantics { contentDescription = t("Drawn picture") }
                        .widthIn(min = 160.dp, max = 240.dp)
                        .aspectRatio(PICTURE_ASPECT_RATIO)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CanvasBackground),
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    content.inlineSegments.forEach { segment ->
                        when (segment) {
                            is InlineSegment.EnglishText -> Text(
                                text = segment.text,
                                color = Ink,
                                fontSize = 15.sp,
                                lineHeight = 21.sp,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                            is InlineSegment.DrawnGlyph -> InlineGlyph(segment)
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // WhatsApp-style ticks, next to the explanatory line rather than replacing it: the
                // line carries the countdown (which a tick cannot), the ticks carry the receipt.
                val ticks = MessageTicks.kind(message)
                if (ticks != MessageTicks.Kind.INCOMING) {
                    MessageTicksView(ticks)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = statusLine(message, nowElapsedMillis),
                    color = Muted,
                    fontSize = 10.sp,
                )
            }
            if (showDelete) {
                Row(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { showDelete = false }) {
                        Text(t("Cancel"), color = Muted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { showDelete = false; onDelete(message.id) }) {
                        Text(t("Delete"), color = Warm, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * One tick, two ticks, or two blue ticks. Drawn with paths rather than icon assets so the shape is
 * identical on every Android version and cannot silently change with an icon-set update.
 */
@Composable
private fun MessageTicksView(kind: MessageTicks.Kind) {
    val colour = if (kind == MessageTicks.Kind.READ) ReadTickBlue else Muted
    val label = MessageTicks.describe(kind)
    Row(Modifier.semantics { contentDescription = label }) {
        Tick(colour)
        if (kind != MessageTicks.Kind.SENT) {
            // The second tick overlaps the first, as in WhatsApp. A negative Spacer width would be a
            // runtime crash, so the overlap is a draw-time offset instead.
            Tick(colour, overlap = true)
        }
    }
}

@Composable
private fun Tick(colour: Color, overlap: Boolean = false) {
    // The second tick leans left so the pair reads as one glyph, as it does in WhatsApp. Doing it
    // with a translate keeps every measured width positive, which a negative Spacer would not.
    val shift = if (overlap) (-5).dp else 0.dp
    Canvas(Modifier.size(width = 12.dp, height = 10.dp).offset(x = shift)) {
        val path = Path().apply {
            moveTo(0f, size.height * 0.55f)
            lineTo(size.width * 0.35f, size.height * 0.92f)
            lineTo(size.width, size.height * 0.12f)
        }
        drawPath(
            path = path,
            color = colour,
            style = Stroke(width = size.height * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private val ReadTickBlue = Color(0xFF34B7F1)

private fun statusLine(message: EphemeralMessage, nowElapsedMillis: Long): String {
    val deadline = message.deadlineElapsedMillis
    val remaining = if (deadline == null) 0 else ChatTimerPolicy.remainingSeconds(nowElapsedMillis, deadline)
    return when (message.deliveryState) {
        MessageDeliveryState.SENDING_UNDELIVERED -> t("Not delivered · removed in {0}s", remaining)
        // Waiting is not a failure and must not read like one: the message is safe on this phone
        // and leaves by itself when the other phone is reachable again.
        MessageDeliveryState.QUEUED_FOR_PEER -> t("Waiting for a verified connection")
        MessageDeliveryState.DELIVERED_WAITING_VIEW ->
            if (message.isFromLocalUser) t("Delivered · waiting to be viewed") else t("New · countdown starts when viewed")
        MessageDeliveryState.VIEWED_COUNTING_DOWN -> t("Viewed · {0} left", formatClock(remaining))
    }
}

private fun formatClock(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
