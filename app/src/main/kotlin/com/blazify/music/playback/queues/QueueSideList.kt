/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback.queues

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Songs fetched for one queue only — the "Similar content" an album page asks for — that must
 * not outlive it.
 *
 * The list used to stay (and was even saved to disk) after another queue started, and the
 * player adds its first song whenever the queue has nothing after the current one, which is
 * the case for a moment after every tap. So a song from the last album opened landed at
 * position 2 of a brand new queue: a Nepali album's mix after a tap on a Hindi song.
 *
 * [newQueue] empties [items]; a fetch takes a [ticket] when it starts, and [fill] refuses its
 * songs if another queue began meanwhile.
 */
class QueueSideList<T>(
    val items: MutableStateFlow<List<T>> = MutableStateFlow(emptyList()),
) {
    private var queueNumber = 0

    /** A new queue started: what was fetched for the old one goes. */
    fun newQueue() {
        queueNumber++
        items.value = emptyList()
    }

    /** Taken when a fetch for the current queue starts. */
    fun ticket(): Int = queueNumber

    /** Puts in what a fetch brought, unless a newer queue started since its [ticket]. */
    fun fill(
        ticket: Int,
        list: List<T>,
    ): Boolean {
        if (ticket != queueNumber) return false
        items.value = list
        return true
    }
}
