package com.blazify.innertube.models

import com.blazify.innertube.pages.PageHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Artist lines as YouTube Music sends them (captured 2026-09-22), and the names read from them.
 */
class ArtistNamesTest {
    private fun name(text: String) = Run(text, null)

    private fun artist(text: String, id: String) =
        Run(text, NavigationEndpoint(browseEndpoint = BrowseEndpoint(browseId = id)))

    // "Aahun Aahun": Pritam, Neeraj Shridhar, Master Saleem & Suzi Q • Love Aaj Kal • 2009
    private val aahunAahun =
        listOf(
            artist("Pritam", "UCCTN01plFzn4npREHKT2_9Q"),
            name(", "),
            artist("Neeraj Shridhar", "UCjK4uCLdPYnIatZFB9Nvbrg"),
            name(", "),
            artist("Master Saleem", "UC-y6G86uA_xpTCdBB5xBBYg"),
            name(" & "),
            name("Suzi Q"),
            name(" • "),
            artist("Love Aaj Kal (Original Motion Picture Soundtrack)", "MPREb_9d9DnxMcqFu"),
            name(" • "),
            name("2009"),
        )

    @Test
    fun `a queue line gives the four artists`() {
        val names = aahunAahun.splitBySeparator().first().oddElements().map { it.text }
        assertEquals(listOf("Pritam", "Neeraj Shridhar", "Master Saleem", "Suzi Q"), names)
    }

    @Test
    fun `a playlist line gives the artists, not the commas and the ampersand between them`() {
        val names = PageHelper.extractArtists(aahunAahun.splitBySeparator().first()).map { it.name }
        assertEquals(listOf("Pritam", "Neeraj Shridhar", "Master Saleem", "Suzi Q"), names)
    }

    @Test
    fun `a song under a top search result has no artist, not an artist called 5 00`() {
        // "Zaalima" under the Arijit Singh card: the line is only "Song • 5:00".
        val line = listOf(name("Song"), name(" • "), name("5:00")).splitBySeparator()
        assertTrue(line.getOrNull(1)!!.oddElements().isEmpty())
    }

    @Test
    fun `a search song line with only a length gives no artist`() {
        // "Main Na Raha Mera" under the Arijit Singh card, read the way search songs are.
        val line = listOf(name("Song"), name(" • "), name("4:41")).splitBySeparator().clean()
        assertTrue(line.first().splitArtistsByConjunction().isEmpty())
    }

    @Test
    fun `a search song line keeps its artists and drops what is between them`() {
        val line = listOf(artist("Sonu Nigam", "UCsC4u-BJAd4OX1hJXtwXSOQ"), name(", "), name("Anu Malik & Javed Akhtar"))
        assertEquals(listOf("Sonu Nigam", "Anu Malik", "Javed Akhtar"), line.splitArtistsByConjunction().map { it.text })
    }

    @Test
    fun `a year after an album is not an artist`() {
        // "Arijit Forever": "Album • 2026"
        val line = listOf(name("Album"), name(" • "), name("2026")).splitBySeparator()
        assertTrue(line.getOrNull(1)!!.oddElements().isEmpty())
    }

    @Test
    fun `what sits between or after names is not a name`() {
        listOf(",", ", ", "&", " & ", "•", "and", "And", "4:41", "2026", "  ").forEach {
            assertFalse("\"$it\" read as a name", looksLikeArtistName(it))
        }
    }

    @Test
    fun `names in any script are names`() {
        listOf("Arijit Singh", "सोनू निगम", "宇多田ヒカル", "Sonu Nigam | Anuradha Paudwal", "50 Cent", "2Pac").forEach {
            assertTrue("\"$it\" not read as a name", looksLikeArtistName(it))
        }
    }

    @Test
    fun `a band whose name has no letters still counts when it links to its page`() {
        assertTrue(artist("112", "UCxxxxxxxxxxxxxxxxxxxxxx").isArtistName())
        assertFalse(name("112").isArtistName())
    }

    @Test
    fun `a signed-in video row that starts with its length or Played gives the linked artist`() {
        val arijit = artist("Arijit Singh", "UC0RhatS1pyxInC00YKjjBqQ")
        val byLength = listOf(name("4 min 53 sec"), name(" • "), arijit, name(" • "), name("12M views"))
        assertEquals(listOf("Arijit Singh"), byLength.artistRunsOfRowLine().map { it.text })
        val played = listOf(name("Played"), name(" • "), arijit)
        assertEquals(listOf("Arijit Singh"), played.artistRunsOfRowLine().map { it.text })
    }

    @Test
    fun `a row with only a length or Played gives no artist`() {
        assertTrue(listOf(name("4 min 30 sec")).artistRunsOfRowLine().isEmpty())
        assertTrue(listOf(name("Played"), name(" • "), name("3 min 2 sec")).artistRunsOfRowLine().isEmpty())
    }

    @Test
    fun `names that are not linked still count when nothing in the line is`() {
        val line = listOf(name("Suzi Q"), name(" • "), name("3:12"))
        assertEquals(listOf("Suzi Q"), line.artistRunsOfRowLine().map { it.text })
    }

    @Test
    fun `lengths, Played and counts are not names, real names with numbers are`() {
        listOf("4 min 53 sec", "1 hr 2 min", "53 sec", "Played", "1.2B views", "12M plays").forEach {
            assertTrue(it, isRowLabelNotArtist(it))
        }
        listOf("5 Seconds of Summer", "50 Cent", "2 Chainz", "Arijit Singh", "10 Years").forEach {
            assertFalse(it, isRowLabelNotArtist(it))
        }
    }

    @Test
    fun `a signed-in video card names who made it, not Played or its length`() {
        val played = listOf(name("Played"), name(" • "), artist("Arijit Singh", "UCDxKh1gFWeYsqePvgVzmPoQ"))
        assertEquals("Arijit Singh", played.authorRunOfCardLine()?.text)
        val length = listOf(name("4 min 53 sec"), name(" • "), artist("Ankit Tiwari", "UC3xhOiFwndOYc57JV1iHCuw"))
        assertEquals("Ankit Tiwari", length.authorRunOfCardLine()?.text)
        assertEquals(293, spelledLengthSeconds("4 min 53 sec"))
        assertEquals(3720, spelledLengthSeconds("1 hr 2 min"))
        assertEquals(null, spelledLengthSeconds("Ankit Tiwari"))
    }

    @Test
    fun `a saved artist page with Played or a length as a card's maker reads them away`() {
        val page =
            com.blazify.innertube.pages.ArtistPage(
                artist = ArtistItem(id = "UCDxKh1gFWeYsqePvgVzmPoQ", title = "Arijit Singh", thumbnail = null, shuffleEndpoint = null, radioEndpoint = null),
                sections =
                    listOf(
                        com.blazify.innertube.pages.ArtistSection(
                            title = "Videos",
                            items =
                                listOf(
                                    EpisodeItem(id = "a", title = "Mangal Rang", author = Artist("Played", null), publishDateText = "Arijit Singh", thumbnail = ""),
                                    EpisodeItem(id = "b", title = "Ishq Mubarak", author = Artist("4 min 53 sec", null), publishDateText = "Ankit Tiwari", thumbnail = ""),
                                    SongItem(id = "c", title = "Tu Mil Jaaye", artists = listOf(Artist("Played", null)), thumbnail = ""),
                                ),
                            moreEndpoint = null,
                        ),
                    ),
                description = null,
                subscriberCountText = null,
            ).withPageArtistOnUncredited()
        val items = page.sections.single().items
        assertEquals("Arijit Singh", (items[0] as EpisodeItem).author?.name)
        assertEquals("Ankit Tiwari", (items[1] as EpisodeItem).author?.name)
        assertEquals(listOf("Arijit Singh"), (items[2] as SongItem).artists.map { it.name })
    }
}
