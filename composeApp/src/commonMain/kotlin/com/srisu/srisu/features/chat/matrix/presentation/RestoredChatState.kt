package com.srisu.srisu.features.chat.matrix.presentation

import com.srisu.srisu.features.chat.matrix.*
import com.srisu.srisu.features.couplechat.data.*
import com.srisu.srisu.features.couplechat.presentation.*
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.time.Duration.Companion.seconds

/** Local display identity only; all authorization remains in the Matrix repository. */
internal const val PARTNER_DISPLAY_ID = -1L

/** Own sends from another device are arrivals, not an instruction to leave the reading position. */
internal fun shouldFollowNewMessage(message: MatrixChatMessage, wasAtLatest: Boolean): Boolean =
    wasAtLatest || (message.mine && message.transactionId != null)

internal fun MatrixChatMessage.toDisplay(room: MatrixChatRoomState, thumbnails: Map<String, String>): LocalChatMessage {
    val self = room.accountId ?: 0L
    val quote = replyTo?.let { id ->
        val original = room.messages.firstOrNull { it.id == id }
        ChatQuote(id, if (original?.mine == true) self else PARTNER_DISPLAY_ID,
            original?.takeUnless { it.deleted || it.unavailable }?.let { it.body.ifBlank { it.attachment?.kind ?: "Message" } } ?: "Original message unavailable")
    }
    val content = planReference?.takeUnless { deleted || unavailable }?.let { ChatContent.Plan(body, it) } ?: challengeReference?.takeUnless { deleted || unavailable }?.let { ChatContent.Challenge(body, it) } ?: sparkReference?.takeUnless { deleted || unavailable }?.let { ChatContent.Spark(body, it) } ?: momentReference?.takeUnless { deleted || unavailable }?.let { ChatContent.Moment(body, it) } ?: attachment?.let { media ->
        ChatContent.Media(listOf(ChatMedia(AttachmentDescriptor(id, room.roomId, id), media.kind, media.mime,
            media.width, media.height, media.durationMs, thumbnails[id], media.waveform)), body, quote)
    } ?: ChatContent.Text(body, quote)
    return LocalChatMessage(id, room.roomId, if (mine) self else PARTNER_DISPLAY_ID,
        Instant.fromEpochMilliseconds(timestampMillis).toString(), content,
        transport = when (delivery) { MatrixMessageDelivery.SENDING -> ChatTransport.SENDING; MatrixMessageDelivery.FAILED -> ChatTransport.FAILED; MatrixMessageDelivery.SENT -> ChatTransport.SENT },
        deleted = deleted, edited = edited, unavailable = unavailable, read = read, delivered = read,
        reactions = reactions.mapKeys { if (it.key == senderMatrixId && mine || it.key != senderMatrixId && !mine) self else PARTNER_DISPLAY_ID },
        timelineKey = stableKey)
}

/** History, pagination, receipt changes and duplicate acknowledgements cannot start an effect. */
internal class RomanticArrivalTracker(
    private val openedAt: Long = kotlin.time.Clock.System.now().toEpochMilliseconds(),
    private val clock: TimeSource = TimeSource.Monotonic,
) {
    private var room: String? = null
    private var accountId: Long? = null
    private var baseline: Long? = null
    private val confirmed = mutableSetOf<String>()
    // Matrix may deliver an event just before its room key. Retain only its ID and deadline.
    private val waiting = mutableMapOf<String, TimeMark>()

    fun accept(state: MatrixChatRoomState, prefs: GlowPrefs = GlowPrefs()): List<RomanticEffect> {
        if (accountId != state.accountId || room != state.roomId || state.availability !is MatrixChatAvailability.Ready) {
            accountId = state.accountId
            room = state.roomId
            baseline = null
            confirmed.clear()
            waiting.clear()
        }
        if (state.availability !is MatrixChatAvailability.Ready) return emptyList()
        val account = state.accountId ?: return emptyList()
        val start = baseline
        if (start == null) {
            baseline = state.messages.asSequence().filter { it.delivery == MatrixMessageDelivery.SENT }
                .fold(openedAt) { time, item ->
                    confirmed.add(item.stableKey)
                    maxOf(time, item.timestampMillis)
                }
            return emptyList()
        }
        if (prefs.mode == GlowMode.Off) waiting.clear()
        else waiting.entries.removeAll { it.value.hasPassedNow() }
        return buildList {
            for (message in state.messages) {
                if (message.delivery != MatrixMessageDelivery.SENT || message.timestampMillis <= start) continue
                val key = message.stableKey
                val fresh = confirmed.add(key)
                if (!fresh && key !in waiting) continue
                if (message.deleted || message.edited || prefs.mode == GlowMode.Off) {
                    waiting.remove(key)
                    continue
                }
                if (message.unavailable) {
                    if (fresh) waiting[key] = clock.markNow() + 5.seconds
                    continue
                }
                waiting.remove(key)
                message.glow(prefs)?.let {
                    add(RomanticEffect(account, state.roomId, message.id, RomanticIntensity.DEEP, it))
                }
            }
        }
    }
}

internal fun MatrixChatMessage.glow(prefs: GlowPrefs): GlowKind? = when {
    prefs.mode == GlowMode.Off || edited || deleted || unavailable || delivery != MatrixMessageDelivery.SENT -> null
    attachment != null || sparkReference != null || planReference != null || challengeReference != null -> null
    momentReference != null -> GlowKind.KISS.takeUnless { momentReference.publicShare }
    else -> prefs.match(body)
}
