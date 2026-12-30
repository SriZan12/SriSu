package com.srisu.srisu.features.challenges.presentation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.srisu.srisu.features.challenges.data.*
import com.srisu.srisu.features.chat.matrix.*
import com.srisu.srisu.features.chat.matrix.presentation.songReply
import com.srisu.srisu.features.chat.matrix.presentation.songTitle
import com.srisu.srisu.features.couplechat.data.PreparedChatMedia
import com.srisu.srisu.theme.ChallengePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val SONG_SWAP = "gestures-2-v1"
internal const val PORTRAITS = "play-1-v1"

internal fun ChallengeState.drawPool() = home?.collections.orEmpty().flatMap { it.activities }
    .filter { (!apart || it.mode != "together") && (!quick || it.minutes <= 15) }

internal fun List<ChallengeActivity>.drawAnother(previous: String?) =
    filterNot { it.id == previous }.randomOrNull() ?: singleOrNull()

internal data class ChallengeSongs(
    val mine: String? = null, val partner: String? = null,
    val mineEvent: String? = null, val partnerEvent: String? = null,
)

// A confirmation never implies that a message exists. Ignore edited-away or deleted tracks.
internal fun MatrixChatRoomState.songsFor(session: ChallengeSession, account: Long?): ChallengeSongs {
    if (account == null || accountId != account || session.roomId != roomId ||
        availability !is MatrixChatAvailability.Ready || session.cardEventId.isBlank()) return ChallengeSongs()
    val card = session.cardEventId
    if (messages.none { it.id == card && !it.deleted && !it.unavailable &&
            it.challengeReference == ChallengeReference(session.id, session.couple) }) return ChallengeSongs()
    val mine = messages.songReply(card, true)
    val partner = messages.songReply(card, false)
    return ChallengeSongs(mine?.songTitle(), partner?.songTitle(), mine?.id, partner?.id)
}

internal data class PenLine(val ink: Int, val points: List<Offset>)

internal fun DrawScope.paintPortrait(lines: List<PenLine>) {
    drawRect(ChallengePalette.paper)
    val scale = size.width / 310f
    repeat(13) {
        val y = (21 * it + 20) * scale
        drawLine(ChallengePalette.ruled, Offset(0f, y), Offset(size.width, y), scale)
    }
    for ((ink, points) in lines) {
        val color = ChallengePalette.ink[ink]
        if (points.size == 1) drawCircle(color, 2f * scale, points.first() * scale)
        for (i in 1 until points.size) {
            drawLine(color, points[i - 1] * scale, points[i] * scale, 4f * scale, StrokeCap.Round)
        }
    }
}

internal expect fun ImageBitmap.portraitPng(): ByteArray

internal suspend fun List<PenLine>.portraitMedia(): PreparedChatMedia = withContext(Dispatchers.Default) {
    require(isNotEmpty())
    val bitmap = ImageBitmap(930, 870)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), androidx.compose.ui.geometry.Size(930f, 870f)) {
        paintPortrait(this@portraitMedia)
    }
    PreparedChatMedia(bitmap.portraitPng(), "photo", "image/png", bitmap.width, bitmap.height)
}
