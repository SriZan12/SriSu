package com.srisu.srisu.features.coupleprofile.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import kotlin.time.Instant

@Serializable internal data class LittleDetail(val text: String, val shared: Boolean)
@Serializable internal data class PersonalSide(
    val details: Map<String, LittleDetail> = emptyMap(),
    val note: String = "", val duration: String = "", val expires: String? = null
) {
    fun currentNote(now: Instant): String = note.takeIf {
        expires != null && runCatching { Instant.parse(expires.orEmpty()) > now }.getOrDefault(false)
    }.orEmpty()
}
@Serializable internal data class PersonalLetter(val id: String, val text: String)
@Serializable internal data class OurPhrase(
    val id: String, val author: Long, val title: String, val meaning: String, val origin: String, val art: Int
)
@Serializable internal data class LivingProfile(
    val account: Long, val revision: Long, val audience: String, val name: String, val username: String,
    val album: List<String> = emptyList(),
    val portrait: String? = null, val bio: String = "", val interests: List<String> = emptyList(),
    @SerialName("find_details") val findDetails: Boolean = false,
    val me: PersonalSide, val partner: PersonalSide? = null, val room: String? = null,
    @SerialName("partner_handle") val partnerHandle: String = "",
    @SerialName("partner_bio") val partnerBio: String = "",
    val couple: CoupleProfile? = null, val received: PersonalLetter? = null, val sent: String = "",
    val phrases: List<OurPhrase> = emptyList(),
    @SerialName("round_id") val roundId: Long = 0,
    val sealed: Boolean = false, val resolved: Boolean = false, val matches: List<String> = emptyList()
) {
    val other get() = couple?.members?.singleOrNull { it.id != account }
    val self get() = couple?.members?.singleOrNull { it.id == account }
    fun edit(action: String, values: JsonObject) = buildJsonObject {
        put("action", action)
        put("values", values)
        put("revision", revision)
        put("audience", audience)
        put("round_id", roundId)
    }
}

internal fun OurPhrase.asQuestion() = if (title.lastOrNull() in listOf('?','!','.')) title else "$title?"

// Reconstruct from the published allowlist. Owner counts include private Moments.
internal fun CoupleProfile.forVisitorPreview(): CoupleProfile = CoupleProfile(
    id = id, viewer = "visitor", publishedSections = publishedSections,
    members = members.takeIf { "identity" in publishedSections },
    story = story.takeIf { "story" in publishedSections },
    song = song.takeIf { "song" in publishedSections },
    interests = interests?.takeIf { "interests" in publishedSections }?.let { CoupleInterests(shared=it.shared) },
    cover = cover.takeIf { "cover" in publishedSections },
    anniversaryDate = anniversaryDate.takeIf { "date" in publishedSections }
)
