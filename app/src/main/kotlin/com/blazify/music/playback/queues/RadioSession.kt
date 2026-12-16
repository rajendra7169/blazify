/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback.queues

/**
 * What a queue grew from, so that more songs come from the song the listener chose and not from
 * whatever happens to sit at the end of the queue.
 *
 * Every refill used to start a radio of the queue's last song. Each radio drifts a little from
 * its seed, so each refill stepped further away: a tap on an old Hindi song went on to a Nepali
 * sad song, then romance, a bhajan, an instrumental. YouTube's own radio of the tapped song
 * stays in its language for page after page; the walk away came from re-seeding at the tail.
 *
 * A session starts with the [seedId] (the song that was tapped). Songs played through (to the
 * end, or for 30 seconds before moving on) and songs liked while the queue plays become anchors.
 * A new radio is only ever started from the seed or an anchor, and among anchors the ones that
 * are the fewest radios away from the seed come first ([generationOf]), so a long session stays
 * near the song it started from instead of walking off one hop at a time.
 *
 * Main thread only.
 */
class RadioSession(
    val seedId: String,
    /** Length of the seed in seconds; 0 or less when unknown. */
    val seedDurationSec: Int = -1,
) {
    private data class Anchor(
        val id: String,
        val liked: Boolean,
        val lastPlayed: Long,
    )

    /** How many radios away from the seed a song came in: 0 = the seed or a song the listener chose. */
    private val generation = HashMap<String, Int>()
    private val anchors = LinkedHashMap<String, Anchor>()

    /** Songs whose radio was already started, with when. */
    private val radiosStarted = LinkedHashMap<String, Long>()
    private var clock = 0L

    init {
        generation[seedId] = 0
    }

    fun generationOf(id: String): Int = generation[id] ?: UNKNOWN_GENERATION

    /**
     * Songs that joined the queue. [fromRadioOf] is the song whose radio (or other list Blazify
     * picked) brought them, or null for songs the listener chose themselves (a playlist, Liked).
     * A song keeps the first generation it was seen with.
     */
    fun noteQueued(
        ids: Iterable<String>,
        fromRadioOf: String?,
    ) {
        val gen = if (fromRadioOf == null) 0 else generationOf(fromRadioOf) + 1
        for (id in ids) generation.putIfAbsent(id, gen)
    }

    /** The song was heard through: to its end, or for at least half a minute before moving on. */
    fun notePlayed(id: String) {
        val tick = ++clock
        anchors[id] = anchors[id]?.copy(lastPlayed = tick) ?: Anchor(id, liked = false, lastPlayed = tick)
    }

    fun noteLiked(id: String) {
        val tick = ++clock
        anchors[id] = anchors[id]?.copy(liked = true) ?: Anchor(id, liked = true, lastPlayed = tick)
    }

    fun noteRadioStarted(id: String) {
        radiosStarted[id] = ++clock
    }

    fun radioStarted(id: String): Boolean = id in radiosStarted

    /** What to keep across a restart; generations only for [keep] (the songs still queued). */
    fun save(keep: Set<String>): SavedRadioSession =
        SavedRadioSession(
            seedId = seedId,
            seedDurationSec = seedDurationSec,
            generations = generation.filterKeys { it in keep || it == seedId || it in anchors || it in radiosStarted },
            anchors = anchors.values.sortedBy { it.lastPlayed }.takeLast(MAX_SAVED_ANCHORS).map { SavedAnchor(it.id, it.liked, it.lastPlayed) },
            radiosStarted = radiosStarted.entries.sortedBy { it.value }.map { it.key }.takeLast(MAX_SAVED_ANCHORS),
        )

    /**
     * Songs to start the next radio from, best first. Never a song in [exclude] (the one playing
     * and the last one queued), except the seed: that is the song that was asked for.
     *
     * Songs whose radio has not been started yet come first: fewest radios from the seed, then
     * liked, then most recently heard. Songs whose radio already ran come last, oldest first,
     * because their first page is mostly songs already queued.
     */
    fun anchorsToTry(exclude: Set<String> = emptySet()): List<String> {
        val pool = LinkedHashMap<String, Anchor>()
        pool[seedId] = anchors[seedId] ?: Anchor(seedId, liked = false, lastPlayed = 0)
        for ((id, anchor) in anchors) {
            if (id != seedId && id !in exclude) pool[id] = anchor
        }
        val (fresh, used) = pool.values.partition { it.id !in radiosStarted }
        val freshFirst =
            fresh.sortedWith(
                compareBy<Anchor> { generationOf(it.id) }
                    .thenByDescending { it.liked }
                    .thenByDescending { it.lastPlayed },
            )
        val usedLast = used.sortedBy { radiosStarted[it.id] ?: 0L }
        return (freshFirst + usedLast).map { it.id }
    }

    companion object {
        /** A song the session never saw being queued, e.g. after a restart: treated as one radio away. */
        const val UNKNOWN_GENERATION = 1

        /** Songs heard through and radios started that are kept across a restart. */
        const val MAX_SAVED_ANCHORS = 200

        fun restore(saved: SavedRadioSession): RadioSession =
            RadioSession(saved.seedId, saved.seedDurationSec).apply {
                generation.putAll(saved.generations)
                generation[seedId] = 0
                saved.anchors.forEach { anchors[it.id] = Anchor(it.id, it.liked, it.lastPlayed) }
                clock = saved.anchors.maxOfOrNull { it.lastPlayed } ?: 0L
                saved.radiosStarted.forEach { radiosStarted[it] = ++clock }
            }
    }
}
