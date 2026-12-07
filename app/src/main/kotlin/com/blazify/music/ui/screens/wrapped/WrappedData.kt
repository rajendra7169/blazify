/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped

import androidx.annotation.StringRes
import com.blazify.music.R

/**
 * The two lines around the year's minutes: [tease] before the number, [reveal] after it. Both are
 * string resources so they follow the app language; [reveal] takes the minutes as its %d.
 */
data class MessagePair(
    val range: LongRange,
    @StringRes val tease: Int,
    @StringRes val reveal: Int,
)

object WrappedRepository {
    private val messages =
        listOf(
            MessagePair(0L..999L, R.string.wrapped_msg_1_tease, R.string.wrapped_msg_1_reveal),
            MessagePair(0L..999L, R.string.wrapped_msg_2_tease, R.string.wrapped_msg_2_reveal),
            MessagePair(0L..999L, R.string.wrapped_msg_3_tease, R.string.wrapped_msg_3_reveal),
            MessagePair(0L..999L, R.string.wrapped_msg_4_tease, R.string.wrapped_msg_4_reveal),
            MessagePair(1000L..4999L, R.string.wrapped_msg_5_tease, R.string.wrapped_msg_5_reveal),
            MessagePair(1000L..4999L, R.string.wrapped_msg_6_tease, R.string.wrapped_msg_6_reveal),
            MessagePair(1000L..4999L, R.string.wrapped_msg_7_tease, R.string.wrapped_msg_7_reveal),
            MessagePair(1000L..4999L, R.string.wrapped_msg_8_tease, R.string.wrapped_msg_8_reveal),
            MessagePair(5000L..14999L, R.string.wrapped_msg_9_tease, R.string.wrapped_msg_9_reveal),
            MessagePair(5000L..14999L, R.string.wrapped_msg_10_tease, R.string.wrapped_msg_10_reveal),
            MessagePair(5000L..14999L, R.string.wrapped_msg_11_tease, R.string.wrapped_msg_11_reveal),
            MessagePair(5000L..14999L, R.string.wrapped_msg_12_tease, R.string.wrapped_msg_12_reveal),
            MessagePair(15000L..39999L, R.string.wrapped_msg_13_tease, R.string.wrapped_msg_13_reveal),
            MessagePair(15000L..39999L, R.string.wrapped_msg_14_tease, R.string.wrapped_msg_14_reveal),
            MessagePair(15000L..39999L, R.string.wrapped_msg_15_tease, R.string.wrapped_msg_15_reveal),
            MessagePair(15000L..39999L, R.string.wrapped_msg_16_tease, R.string.wrapped_msg_16_reveal),
            MessagePair(40000L..Long.MAX_VALUE, R.string.wrapped_msg_17_tease, R.string.wrapped_msg_17_reveal),
            MessagePair(40000L..Long.MAX_VALUE, R.string.wrapped_msg_18_tease, R.string.wrapped_msg_18_reveal),
            MessagePair(40000L..Long.MAX_VALUE, R.string.wrapped_msg_19_tease, R.string.wrapped_msg_19_reveal),
            MessagePair(40000L..Long.MAX_VALUE, R.string.wrapped_msg_20_tease, R.string.wrapped_msg_20_reveal),
        )

    private val fallback = MessagePair(0L..Long.MAX_VALUE, R.string.wrapped_msg_fallback_tease, R.string.wrapped_msg_fallback_reveal)

    fun getMessage(minutes: Long): MessagePair = messages.filter { minutes in it.range }.randomOrNull() ?: fallback
}
