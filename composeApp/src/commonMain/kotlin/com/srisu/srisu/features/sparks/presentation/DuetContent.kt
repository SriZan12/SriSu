package com.srisu.srisu.features.sparks.presentation

import com.srisu.srisu.features.sparks.data.*

internal const val INTIMACY = "intimacy"
internal fun SparkHome.promptText(round: SparkSession): String {
    if (round.deck != INTIMACY || intimacy?.available != true) return round.question
    return decks.find { it.id == INTIMACY }?.questions?.find { it.id == round.questionId }?.text ?: round.question
}

internal val SparkState.prompt get() = home?.decks?.flatMap { it.questions }?.find { it.id == session?.questionId }
internal val SparkState.picks: List<String> get() = when (val values = prompt?.choices.orEmpty()) {
    listOf("@members") -> home?.members.orEmpty().map { it.name }
    else -> values
}

// The entire selection stays inside the existing encrypted text field. The versioned
// ordinal is stable across nicknames and languages and readable by older clients.
private val markers = listOf("① ", "② ", "③ ")
internal fun SparkState.reply(): String? {
    val note = draft.text.trim()
    if (picks.isEmpty()) return note.takeIf { it.isNotEmpty() }
    val index = draft.pick ?: return null
    val label = if (prompt?.choices == listOf("@members")) {
        home?.members?.getOrNull(index)?.let { if (it.id == account) "Me" else "You" }
    } else picks.getOrNull(index)
    if (label == null || index !in markers.indices) return null
    return (markers[index] + label + if (note.isEmpty()) "" else "\n$note").takeIf { it.length <= SPARK_ANSWER_LIMIT }
}
internal fun SparkState.pickOf(answer: String): Int? =
    markers.indexOfFirst { answer.startsWith(it) }.takeIf { it in picks.indices }

internal fun SparkState.pretty(answer: String): String {
    val index = pickOf(answer) ?: return answer
    return picks[index] + answer.substringAfter('\n', "").let { if (it.isNotEmpty()) " · $it" else "" }
}

// Only the catalogue ID crosses navigation. These starters never include answers.
internal fun duetFollowUp(id: String): String? = when (id) {
    "playful-1-v2" -> "What would we come home with?"
    "playful-2-v2" -> "Who gets to choose the soundtrack?"
    "playful-3-v1" -> "What should we call our little shop?"
    "memories-1-v2", "memories-1-v1" -> "Can we do a little version of that again this weekend?"
    "memories-6-v1" -> "Want to listen to it with me tonight?"
    "memories-2-v2" -> "What do you notice about me now?"
    "romance-1-v2" -> "When did you last feel that way?"
    "romance-2-v2" -> "Can I try that next time?"
    "romance-3-v2" -> "What’s one tiny thing I can do for you tomorrow?"
    "deep-1-v2" -> "How can I tell which one you need?"
    "deep-2-v2" -> "What did I get right that day?"
    "deep-3-v2" -> "What could we change this week?"
    "future-1-v2" -> "Shall we pick a day to try it?"
    "future-2-v2" -> "What part of that could we try this week?"
    "future-3-v2" -> "What should I pack?"
    else -> when (id.substringBefore('-')) {
        "playful" -> "What would that look like for us?"
        "deep" -> "What would you like me to understand better?"
        "future" -> "What could we try this weekend?"
        "memories" -> "What else do you remember about that day?"
        else -> null
    }
}
