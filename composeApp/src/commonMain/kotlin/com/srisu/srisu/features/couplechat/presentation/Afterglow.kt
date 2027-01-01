package com.srisu.srisu.features.couplechat.presentation

import kotlinx.serialization.Serializable

internal enum class GlowMode { Auto, Gentle, Off }

internal enum class ChatPaper(val title: String) {
    PURE("Pure"), ROSE("Rose valley"), MOON("Moon garden"), PEACH("Peach lake"),
    ALPINE("Alpine air"), RAIN("Monsoon"), LANTERNS("Lanterns"), PARTY("Celebration"),
    NOTES("Love notes"), PHOTO("Our photo")
}

internal enum class GlowKind(val title: String, val phrase: String, val count: Int) {
    LOVE("Heart glow", "I love you ❤️", 29),
    MISS("Meet halfway", "I miss you", 14),
    NIGHT("Starlight", "Good night, love", 41),
    KISS("Rose petals", "Kiss me 😘", 27),
    PROUD("Golden hour", "I’m proud of you", 44),
    SONG("Love song", "Our song 🎶", 14),
    YEAR("Sky lanterns", "Happy anniversary", 15),
    HUG("Two birds", "Sending you a hug", 8)
}

@Serializable
internal data class GlowPrefs(
    val paper: ChatPaper = ChatPaper.ROSE,
    val strength: Float = .72f,
    val mode: GlowMode = GlowMode.Auto,
    val phrase: String = "",
    val custom: GlowKind = GlowKind.MISS,
) {
    fun match(body: String): GlowKind? {
        if (mode == GlowMode.Off || body.length > 128) return null
        val text = body.trim()
        if (phrase.isNotBlank() && text.equals(phrase, ignoreCase = true)) return custom
        if ('?' in text || '？' in text) return null
        val words = punctuation.replace(text.lowercase(), "")
        when (words) {
            "❤", "💕", "♥", "🤍" -> return GlowKind.LOVE
            "😘", "💋" -> return GlowKind.KISS
            "🎶" -> return GlowKind.SONG
            "🫂", "🤗" -> return GlowKind.HUG
        }
        return when (val plain = spaces.replace(emoji.replace(words, " ").trim(), " ")) {
            "i love you", "i love u", "love you", "love u", "ily", "i love you too", "love you too",
            "i love you so much", "ma timilai maya garchu", "म तिमीलाई माया गर्छु" -> GlowKind.LOVE

            "i miss you", "miss you", "i miss u", "i miss you too", "miss you too",
            "i miss you so much", "timro yaad aayo" -> GlowKind.MISS

            "kiss me", "kisses", "mwah", "muaah" -> GlowKind.KISS
            "im proud of you", "i am proud of you", "so proud of you", "proud of you" -> GlowKind.PROUD
            "our song" -> GlowKind.SONG
            "happy anniversary", "happy anniversary love" -> GlowKind.YEAR
            "sending you a hug", "hug me", "big hug", "hugs" -> GlowKind.HUG
            else -> GlowKind.NIGHT.takeIf { night.matches(plain) }
        }
    }

    companion object {
        val night = Regex("(good ?night|sweet dreams)( love| my love| baby| maya)?")
        val punctuation = Regex("[’',.!…।️]")
        val emoji = Regex("❤|♥|💕|💗|💖|🥰|😍|💋|😘|🌙|🎶|🎵|🤍|✨|🤗|🫂")
        val spaces = Regex("\\s+")
    }
}
