/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.artist

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.icu.util.ULocale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.blazify.innertube.models.AlbumItem
import com.blazify.innertube.models.ArtistItem
import com.blazify.music.R
import com.blazify.music.ui.utils.resize
import com.blazify.music.viewmodels.YouAndArtist
import java.text.NumberFormat
import java.util.Locale

/** One of the chips that jump to a part of the artist page. */
@Immutable
data class ArtistChip(val id: String, val label: String)

/** How tall the chip row is, in the list and in the pinned bar. */
val ArtistChipRowHeight = 52.dp

/** How tall the bar over the picture is, under the status bar. */
val ArtistBarHeight = 56.dp

/**
 * A round button on the photo. It carries its own dark scrim so it shows on a pale picture
 * as well as a dark one, in light and dark theme alike.
 */
@Composable
fun ArtistOverlayButton(
    icon: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.38f))
                .combinedClickableCompat(onClick = onClick, onLongClick = onLongClick),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit, onLongClick: (() -> Unit)?) =
    if (onLongClick == null) clickable(onClick = onClick) else combinedClickable(onClick = onClick, onLongClick = onLongClick)

/** The Follow / Following pill beside the name. */
@Composable
fun ArtistFollowPill(
    following: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (following) primary.copy(alpha = 0.16f) else primary,
        contentColor = if (following) primary else MaterialTheme.colorScheme.onPrimary,
        border = if (following) BorderStroke(1.5.dp, primary) else null,
        modifier = modifier.heightIn(min = 36.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Icon(
                painter = painterResource(if (following) R.drawable.check else R.drawable.add),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(if (following) R.string.artist_following else R.string.artist_follow),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * YouTube's counts come as one phrase ("1.34M subscribers", "595K monthly audience", or the
 * number last in some languages). Splits it into the number and the words around it, so the
 * number can be bold. Without a digit in it, the whole phrase is the number.
 */
fun splitCount(text: String): Pair<String, String> {
    val words = text.trim().split(' ')
    val at = words.indexOfFirst { word -> word.any { it.isDigit() } }
    if (at < 0) return text.trim() to ""
    return words[at] to (words.take(at) + words.drop(at + 1)).joinToString(" ")
}

/** "1.34M subscribers · 595K monthly audience", the numbers in bold. Null parts are left out. */
@Composable
fun ArtistStatsLine(
    subscribers: String?,
    monthly: String?,
    modifier: Modifier = Modifier,
) {
    val parts = listOfNotNull(subscribers?.takeIf { it.isNotBlank() }, monthly?.takeIf { it.isNotBlank() })
    if (parts.isEmpty()) return
    val strong = MaterialTheme.colorScheme.onBackground
    val text =
        remember(parts, strong) {
            buildAnnotatedString {
                parts.forEachIndexed { index, part ->
                    if (index > 0) append(" · ")
                    val number = splitCount(part).first
                    val start = part.trim().indexOf(number)
                    if (start < 0) {
                        append(part.trim())
                    } else {
                        append(part.trim().substring(0, start))
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = strong)) { append(number) }
                        append(part.trim().substring(start + number.length))
                    }
                }
            }
        }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** The wide Play pill in the theme's colours, then round Shuffle and Radio. Any of them may be missing. */
@Composable
fun ArtistActionRow(
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
    onRadio: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (onPlay == null && onShuffle == null && onRadio == null) return
    val scheme = MaterialTheme.colorScheme
    val gradient =
        remember(scheme.primary, scheme.tertiary) {
            Brush.horizontalGradient(listOf(scheme.primary, lerp(scheme.primary, scheme.tertiary, 0.55f)))
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (onPlay != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(CircleShape)
                        .background(gradient)
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.play),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        onShuffle?.let { ArtistRoundButton(R.drawable.shuffle, stringResource(R.string.shuffle), it) }
        onRadio?.let { ArtistRoundButton(R.drawable.radio, stringResource(R.string.radio), it) }
    }
}

@Composable
fun ArtistRoundButton(
    icon: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 52,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable(onClick = onClick),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** "7h 12m", "45m", in the phone's language. */
fun formatListened(ms: Long, locale: Locale): String {
    val totalMinutes = (ms / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return runCatching {
        val format = MeasureFormat.getInstance(ULocale.forLocale(locale), MeasureFormat.FormatWidth.NARROW)
        when {
            hours == 0L -> format.formatMeasures(Measure(minutes, MeasureUnit.MINUTE))
            minutes == 0L -> format.formatMeasures(Measure(hours, MeasureUnit.HOUR))
            else -> format.formatMeasures(Measure(hours, MeasureUnit.HOUR), Measure(minutes, MeasureUnit.MINUTE))
        }
    }.getOrElse { if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m" }
}

/** The "You and <artist>" card: plays, time listened, place this year, and the song played most. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouAndArtistCard(
    artistName: String,
    you: YouAndArtist,
    onPlayFavourites: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val background =
        remember(scheme.primary, scheme.surfaceContainer) {
            Brush.linearGradient(listOf(lerp(scheme.surfaceContainer, scheme.primary, 0.20f), scheme.surfaceContainer))
        }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(background)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Text(
            text = stringResource(R.string.artist_you_and, artistName).uppercase(locale),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = scheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
        ) {
            YouStat(numbers.format(you.plays), pluralStringResource(R.plurals.artist_stat_plays, you.plays))
            YouStat(formatListened(you.playTimeMs, locale), stringResource(R.string.artist_stat_listened))
            you.yearRank?.let { YouStat("#" + numbers.format(it), stringResource(R.string.artist_stat_this_year)) }
        }
        val top = you.topSong
        if (top != null) {
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            // The favourites button sits beside the song, or under it when the screen (or the
            // text size) leaves no room for both on one line.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.widthIn(min = 180.dp).weight(1f),
                ) {
                    AsyncImage(
                        model = top.song.thumbnailUrl?.resize(144, 144),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.artist_your_most_played),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = top.song.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (onPlayFavourites != null) {
                    Surface(
                        onClick = onPlayFavourites,
                        shape = CircleShape,
                        color = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ) {
                        Text(
                            text = stringResource(R.string.artist_play_favourites),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YouStat(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** The newest single or album: a bigger cover, its year, and a round play button. */
@Composable
fun LatestReleaseCard(
    release: AlbumItem,
    onClick: () -> Unit,
    onPlay: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainer)
                .clickable(onClick = onClick)
                .padding(10.dp),
    ) {
        AsyncImage(
            model = release.thumbnail.resize(216, 216),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.artist_latest_release).uppercase(LocalConfiguration.current.locales[0] ?: Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = release.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            release.year?.let {
                Text(
                    text = it.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        if (onPlay != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(scheme.onSurface)
                        .clickable(onClick = onPlay),
            ) {
                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = stringResource(R.string.play),
                    tint = scheme.surface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** The chips that jump to each part of the page. Scrolls sideways when they do not fit. */
@Composable
fun ArtistSectionChips(
    chips: List<ArtistChip>,
    selected: String?,
    onClick: (ArtistChip) -> Unit,
    state: LazyListState,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(ArtistChipRowHeight),
    ) {
        itemsIndexed(chips, key = { _, chip -> chip.id }) { _, chip ->
            val on = chip.id == selected
            val scheme = MaterialTheme.colorScheme
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .heightIn(min = 34.dp)
                        .clip(CircleShape)
                        .background(if (on) scheme.onSurface else scheme.surfaceContainerHighest)
                        .clickable { onClick(chip) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = chip.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) scheme.surface else scheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The two-way switch between Albums and Singles & EPs, each with its count. */
@Composable
fun DiscographySwitch(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier =
            modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHighest)
                    .padding(3.dp),
        ) {
            labels.forEachIndexed { index, label ->
                val on = index == selected
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .heightIn(min = 32.dp)
                            .clip(CircleShape)
                            .background(if (on) scheme.onSurface else Color.Transparent)
                            .clickable { onSelect(index) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) scheme.surface else scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** A similar artist: round picture, name, and a small Follow button under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SimilarArtistTile(
    artist: ArtistItem,
    following: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            modifier
                .width(112.dp)
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        AsyncImage(
            model = artist.thumbnail?.resize(288, 288),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(96.dp).clip(CircleShape).background(scheme.surfaceContainerHighest),
        )
        Text(
            text = artist.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
        Surface(
            onClick = onFollow,
            shape = CircleShape,
            color = if (following) scheme.primary.copy(alpha = 0.16f) else Color.Transparent,
            contentColor = if (following) scheme.primary else scheme.onSurfaceVariant,
            border = BorderStroke(1.dp, if (following) scheme.primary else scheme.outlineVariant),
            modifier = Modifier.padding(top = 4.dp).heightIn(min = 28.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Icon(
                    painter = painterResource(if (following) R.drawable.check else R.drawable.add),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = stringResource(if (following) R.string.artist_following else R.string.artist_follow),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A number and what it counts, as a tile in the About card. */
@Composable
fun AboutStatTile(
    text: String,
    modifier: Modifier = Modifier,
) {
    val (number, words) = remember(text) { splitCount(text) }
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = number,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (words.isNotEmpty()) {
            Text(
                text = words,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A small rounded link under the About card: YouTube channel, Copy link, Share artist. */
@Composable
fun ArtistLinkChip(
    icon: Int,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .heightIn(min = 36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Splits an artist description into the text and its "From Wikipedia …" credit, which
 * YouTube appends at the end. The credit keeps its links. Null credit when there is none.
 */
fun splitAttribution(text: AnnotatedString): Pair<AnnotatedString, AnnotatedString?> {
    val at = text.text.lastIndexOf("From Wikipedia")
    if (at < 0) return text to null
    val body = text.subSequence(0, at)
    var end = body.length
    while (end > 0 && body.text[end - 1].isWhitespace()) end--
    return body.subSequence(0, end) to text.subSequence(at, text.length)
}

/** A music video as a wide 16:9 card: picture with its length, title, and who it is by. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistVideoCard(
    video: com.blazify.innertube.models.SongItem,
    isActive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier =
            modifier
                .width(220.dp)
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(bottom = 4.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerHighest),
        ) {
            AsyncImage(
                model = video.thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            if (isActive) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    Icon(painterResource(R.drawable.play), contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
            video.duration?.takeIf { it > 0 }?.let { seconds ->
                Text(
                    text = com.blazify.music.utils.makeTimeString(seconds * 1000L),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.75f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
        Text(
            text = video.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
        )
        Text(
            text = video.artists.joinToString { it.name },
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
