package com.blazify.innertube.models

import kotlinx.serialization.Serializable

@Serializable
data class Runs(
    val runs: List<Run>?,
)

@Serializable
data class Run(
    val text: String,
    val navigationEndpoint: NavigationEndpoint?,
)

fun List<Run>.splitBySeparator(): List<List<Run>> {
    val res = mutableListOf<List<Run>>()
    var tmp = mutableListOf<Run>()
    forEach { run ->
        if (run.text.trim() == "•") {
            res.add(tmp)
            tmp = mutableListOf()
        } else {
            tmp.add(run)
        }
    }
    res.add(tmp)
    return res
}

fun List<Run>.splitArtistsByConjunction(): List<Run> {
    val result = mutableListOf<Run>()
    val words = ArtistConjunctions.conjunctions
    val conjunctionPattern = Regex(
        if (words.isNotEmpty()) " (${words.joinToString("|") { Regex.escape(it) }}) | & "
        else " & ",
        RegexOption.IGNORE_CASE
    )
    forEach { run ->
        val text = run.text
        if (text.contains(conjunctionPattern)) {
            val parts = text.split(conjunctionPattern)
            parts.forEachIndexed { index, part ->
                if (part.isNotBlank()) {
                    result.add(Run(part.trim(), if (index == 0) run.navigationEndpoint else null))
                }
            }
        } else if (text.trim().equals("&", ignoreCase = true) ||
                text.trim().equals("•") ||
                words.any { text.trim().equals(it, ignoreCase = true) }
        ) {
        } else {
            result.add(run)
        }
    }
    // Names only: a ", " between names, or a line holding just a song's length ("Song • 4:41")
    // under a top search result, came through as artists called "," or "4:41".
    return result.filter { it.isArtistName() }
}

object ArtistConjunctions {
    var conjunctions: List<String> = listOf("and")
}

fun List<List<Run>>.clean(): List<List<Run>> {
    val firstGroup = getOrNull(0) ?: return this
    val hasArtistSignals = firstGroup.any { it.navigationEndpoint != null } ||
        firstGroup.any { it.text.contains(" & ") } ||
        ArtistConjunctions.conjunctions.any { conj ->
            firstGroup.any { it.text.trim().equals(conj, ignoreCase = true) }
        }
    return if (hasArtistSignals) this else drop(1)
}

/**
 * Whether [name] can be an artist's name rather than what YouTube puts between or after
 * names: a comma, an "&", an "and", a song's length ("4:41") or a year ("2026"). A name
 * has a letter in it, and it is not the word that joins the last two names.
 */
fun looksLikeArtistName(name: String): Boolean {
    val trimmed = name.trim()
    return trimmed.any { it.isLetter() } &&
        ArtistConjunctions.conjunctions.none { trimmed.equals(it, ignoreCase = true) } &&
        !isRowLabelNotArtist(trimmed)
}

private val spelledLength =
    Regex("""^(\d+\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)\.?[\s,]*)+$""", RegexOption.IGNORE_CASE)
private val playOrViewCount =
    Regex("""^[\d.,]+\s*[KMB]?\s+(views?|plays?)$""", RegexOption.IGNORE_CASE)

/**
 * Whether [name] is one of the words YouTube puts where a row's artists usually are, signed in: a
 * length spelled out ("4 min 53 sec"), "Played", or a count of plays or views. Those showed, and
 * were saved, as the artist of a music video on an artist's page.
 */
fun isRowLabelNotArtist(name: String): Boolean {
    val trimmed = name.trim()
    return trimmed.equals("Played", ignoreCase = true) ||
        spelledLength.matches(trimmed) ||
        playOrViewCount.matches(trimmed)
}

/**
 * The artists in a list row's second line: its first part, when one of the names in it links to a
 * channel. Signed in, a music video's row can start with its length ("4 min 53 sec") or "Played"
 * instead; then the names linking to a channel anywhere in the line. With no link at all, the
 * first part's names, but never a length or "Played": with nothing left, no artist (an artist's
 * page puts its own artist there).
 */
fun List<Run>.artistRunsOfRowLine(): List<Run> {
    fun Run.isChannel() = navigationEndpoint?.browseEndpoint?.browseId?.startsWith("UC") == true
    val firstGroup = splitBySeparator()
        .getOrNull(0)
        ?.splitArtistsByConjunction()
        ?.filter { it.text.isNotBlank() && it.text != "&" && it.text != "," }
        .orEmpty()
    val linked = filter { it.isChannel() }
    return when {
        firstGroup.any { it.isChannel() } -> firstGroup
        linked.isNotEmpty() -> linked
        else -> firstGroup
    }.filterNot { isRowLabelNotArtist(it.text) }
}

/** An artist run: a name, or anything linking to an artist's page, as a band called "112" does. */
fun Run.isArtistName(): Boolean =
    navigationEndpoint?.browseEndpoint != null || looksLikeArtistName(text)

/**
 * The artists in a line where names and separators take turns (name, ", ", name, " & ", name).
 * Every other piece is a name, and anything that is not one is left out: a line holding only
 * a length, as a song under a top search result does ("Song • 5:00"), gives no artist at all
 * instead of an artist called "5:00".
 */
fun List<Run>.oddElements() =
    filterIndexed { index, _ ->
        index % 2 == 0
    }.filter { it.isArtistName() }

/**
 * Seconds in a length spelled out ("4 min 53 sec", "1 hr 2 min"), or null for anything else.
 */
fun spelledLengthSeconds(text: String): Int? {
    val trimmed = text.trim()
    if (!spelledLength.matches(trimmed)) return null
    return Regex("""(\d+)\s*([a-z]+)""", RegexOption.IGNORE_CASE).findAll(trimmed).sumOf { match ->
        val n = match.groupValues[1].toInt()
        when (match.groupValues[2].lowercase().first()) {
            'h' -> n * 3600
            'm' -> n * 60
            else -> n
        }
    }
}

/**
 * Who a card's second line names, signed in, where YouTube can put "Played" or the length first
 * ("Played • Arijit Singh", "4 min 53 sec • Ankit Tiwari"): the first name linking to a channel,
 * else the first piece that is neither a separator nor one of those words.
 */
fun List<Run>.authorRunOfCardLine(): Run? =
    firstOrNull { it.navigationEndpoint?.browseEndpoint?.browseId?.startsWith("UC") == true }
        ?: firstOrNull { it.text.trim() != "•" && it.text.isNotBlank() && !isRowLabelNotArtist(it.text) }
