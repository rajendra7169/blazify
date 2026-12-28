/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month

/**
 * Which year Wrapped looks back on, and when it is offered.
 *
 * The year used to be fixed to 2025, so once that season ended Wrapped never came back. Now
 * December looks back on the year that is ending, and every other month on the last full year.
 * The Home card is offered through January 4, then disappears on January 5.
 */
object WrappedConstants {
    fun year(today: LocalDate = LocalDate.now()): Int =
        if (today.month == Month.DECEMBER) today.year else today.year - 1

    fun isSeason(today: LocalDate = LocalDate.now()): Boolean =
        today.month == Month.DECEMBER || (today.month == Month.JANUARY && today.dayOfMonth < 5)

    /**
     * When Home's greeting card offers the year video: all of December and the first two days of
     * January, whether or not the Wrapped card was closed.
     */
    fun isVideoSeason(today: LocalDate = LocalDate.now()): Boolean =
        today.month == Month.DECEMBER || (today.month == Month.JANUARY && today.dayOfMonth <= 2)

    fun playlistName(year: Int): String = "Blazify $year"

    fun start(year: Int): LocalDateTime = LocalDateTime.of(year, 1, 1, 0, 0, 0)

    fun end(year: Int): LocalDateTime = LocalDateTime.of(year, 12, 31, 23, 59, 59)
}
