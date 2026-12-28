# 🔥 Blazify Roadmap

What's coming next, what's being considered, how you can decide what gets
built, and everything that has shipped so far, version by version. Blazify is
shaped by the people who use it, so your votes and ideas really do change the order.

**Jump to:** [Have your say](#️-have-your-say) ·
[Next release](#-coming-in-the-next-release) · [Planned](#-planned) ·
[Considering](#-considering) ·
[Every version so far](#-every-version-so-far)

---

## 🗳️ Have your say

- **Vote.** Every idea below has its own post in
  [Discussions › Ideas](https://github.com/rajendra7169/blazify/discussions/categories/ideas).
  Press the ⬆️ upvote arrow on the ones you want most. The most wanted get built first.
- **Suggest.** Something missing? Open a
  [feature request](https://github.com/rajendra7169/blazify/issues/new?template=feature_request.yml)
  or a [UI/UX suggestion](https://github.com/rajendra7169/blazify/issues/new?template=ui_ux_suggestion.yml).
- **Try betas.** Switch on **Get beta updates** in **Settings › Updater** to get
  new versions before everyone else, and tell us what breaks.
- **Report.** Found something broken? A
  [bug report](https://github.com/rajendra7169/blazify/issues/new?template=bug_report.yml)
  takes a minute, and only one box is required. **Settings › About › Report a
  problem › Copy everything** gives us what we need to fix it.

---

## 🚧 Coming in the next release

Nothing announced yet. Finished work is listed here once the next version is
ready; until then, switch on **Get beta updates** in **Settings › Updater** to try it first.

---

## 📋 Planned

Decided, and waiting their turn.

| Idea | What it means | |
| --- | --- | --- |
| **New release alerts** | A notification when an artist you follow releases something new | [Vote](https://github.com/rajendra7169/blazify/discussions/9) |
| **Search inside the lyrics** | Find a word or line in the lyrics and jump straight to it | [Vote](https://github.com/rajendra7169/blazify/discussions/14) |

---

## 💡 Considering

Not decided yet. Enough votes move an idea up to Planned.

| Idea | What it means | |
| --- | --- | --- |
| **Animated album art** | Moving artwork in the player, like Apple Music's | [Vote](https://github.com/rajendra7169/blazify/discussions/8) · [#53](https://github.com/rajendra7169/blazify/issues/53) |
| **Save downloads to phone storage** | Downloads as normal music files that other apps can play | [#25](https://github.com/rajendra7169/blazify/issues/25) |
| **Import liked songs from YouTube Music** | Bring your YouTube Music likes in at once | [Discuss](https://github.com/rajendra7169/blazify/discussions/45) |
| **A new player theme** | Another player design to choose from | [Vote](https://github.com/rajendra7169/blazify/discussions/55) |
| **Your own music server** | Play from Jellyfin, Navidrome or any Subsonic server | [Vote](https://github.com/rajendra7169/blazify/discussions/6) |
| **Android TV layout** | Big-screen, remote-friendly Blazify | [Vote](https://github.com/rajendra7169/blazify/discussions/7) |

---

## 📜 Every version so far

Newest first. Each version's page has the downloads and the full notes:
[all releases](https://github.com/rajendra7169/blazify/releases).

---

### 9.22.0 · 28 December 2026

- **Make a video from any lyrics**, including lyrics with no timing, and adjust the selected part to match the singing.
- **Open Wrapped from the Home greeting card** and confirm before hiding its card.
- **Connection settings:** HTTP or SOCKS proxy support and Secure DNS through Cloudflare or Google.
- **Redesigned artist pages** with play, shuffle, radio, top songs, releases, videos and your listening history.
- **Android Auto improvements** for search, voice requests, queue state and audio focus.
- **Playback fallback** when YouTube Music refuses the first request, signed in or out ([#72](https://github.com/rajendra7169/blazify/issues/72)).
- Large-library memory work addresses the out-of-memory report ([#70](https://github.com/rajendra7169/blazify/issues/70)); Library layouts fit long words ([#64](https://github.com/rajendra7169/blazify/issues/64)).
- Report a problem is available in 59 languages; the app includes the Japanese translation.

### 9.21.0 · 12 December 2026

**Highlights**
- **Lyrics as a video:** pick lines in the lyrics (or tap Make video while a song
  plays), choose the part of the song, and get a vertical video to share in one of
  five looks: Cover, Poster, Paper, Your style, or Photos with your own pictures.
  Move and resize the words like in a video editor.
- **Bring playlists from any app:** paste a link from Spotify, Apple Music,
  YouTube Music, JioSaavn, Deezer or Gaana. Blazify knows the app from the link,
  finds every song, and you watch them arrive one by one.
- **Your year, Wrapped:** your year in music in Blaze colours, with your top songs
  playing as one flowing mix and pages that move with the beat
  (asked for in [#60](https://github.com/rajendra7169/blazify/issues/60)).
- **Your year as a video:** 30 seconds of your top five songs with their real
  sound and lyrics, ready to share from the greeting card.
- **Better in the car:** Android Auto opens on a For you home with Quick picks,
  Most played and Forgotten favorites as cover tiles, and it loads at once.
- **A new Blaze Together page:** one switch for Host or Join, paste a code or a
  link, a QR code, and a short guide to how rooms work.
- **18 more languages** with every Blazify screen translated.

**New features**
- Report a problem in one tap: pick what's wrong, and the report carries what is
  needed to fix it, nothing private.
- A 3D sound switch in the player menu: Off, Surround or 8D in one tap.
- Wrapped and the year video follow the songs you play, without reopening the app.
- What's new shows every card of the release.

**Fixes and improvements**
- Songs no longer stop with "Unexpected runtime error" when Crossfade is on
  ([#54](https://github.com/rajendra7169/blazify/issues/54)).
- Music no longer stops between songs on Android 17.
- Android Auto loads again on phones that would not let the player start as the car connects.
- More backup sources for songs the main one can't play, and age-restricted songs
  play again for signed-in users ([#59](https://github.com/rajendra7169/blazify/issues/59)).
- Downloaded songs keep their cover on the lock screen and in the notification when offline.
- A song whose saved copy is damaged is fetched fresh instead of failing.
- Changing Audio quality no longer deletes the download of the song playing.
- Phones on Android 10 and older no longer crash with lists of more than 999 songs.
- A song tapped while an earlier list is still loading keeps playing.
- Songs on the phone with no album tag no longer make an album called Download.

---

### 9.20.0 · 1 December 2026

**Highlights**
- **Bluetooth speakers keep playing.** On some speakers and woofers the music went
  quiet after two or three seconds and came back only when a button was pressed.
  Blazify no longer re-sends its playing state to the speaker every few seconds.
- **Songs that won't load no longer leave you waiting.** On a weak connection a
  song used to sit "playing" for hours with no sound. Now Blazify looks again,
  picks the song up when the connection really comes back, and otherwise stops
  and tells you to check your connection.
- **Up next matches your mood:** a song tapped on Home is followed by more in its
  own language and style, and music keeps playing when an album or playlist ends.
- **3D sound:** Surround places the song on speakers around you, 8D sends it
  circling your head (Settings › Player, or the player menu).
- **A new Radio player:** a vintage radio with the cover in its window, a lit dial
  whose needle follows the song (drag it to seek), one knob to play and pause and one for the volume.
- **Search works offline:** with no connection, Search finds your downloaded,
  cached and on-device songs, and a tap plays them.
- **What's new:** after an update, one swipeable card per new feature, once.

**New features**
- Trending follows your country, with a "Trending 20" shelf on Home.
- Video Art finds the real music video for far more songs, Bollywood label
  uploads included, and skips fan, lyric and live uploads.
- Play on Blazify after recognising a song plays that exact song.
- New update and star cards, asked at most once per launch and never over music.
- Undo after swiping a song out of the queue stays about ten seconds.
- Thirty-one languages have every newer screen translated.

**Fixes and improvements**
- Music carries on by itself when the sound output fails for a moment, such as a
  Bluetooth speaker dropping its link, and the song's saved copy is kept.
- With "Hide videos" on, playing a music video gives a full queue of its mix instead of one song.
- Songs start sooner from a cold start, and a half-working connection no longer holds Home for a minute.
- Light mode: lyrics, buttons and titles in the player are readable on pale covers.
- Switching dark/light or turning the phone while music plays no longer hides the mini player.
- Previous keeps going back while offline instead of jumping forward.
- Music no longer stops when a list runs out; a queue that starts with one song fills up straight away.
- Offline shuffle no longer stops after one song on Wi-Fi without internet.
- Failed downloads are retried only for songs you still keep, and at most three times.
- Home does less work while it sits still, which saves battery.

---

### 9.19.0 · 15 November 2026

**Highlights**
- **More than one account:** the accounts you sign in to are kept, and one tap
  switches between them. An account with several channels asks which one to use
  ([#27](https://github.com/rajendra7169/blazify/issues/27), voted for in
  [#11](https://github.com/rajendra7169/blazify/discussions/11)).
- **The queue has no lock:** drag any song, swipe right to play it next, swipe left to remove it.
- **Festival logos:** the Home logo dresses up for Tihar and Diwali, Christmas,
  New Year, Halloween and World Music Day, from a week before until two days
  after, only in the countries that celebrate. Tap it for the festival's own screen.
- **Artist pages open faster** and start with the artist's latest release, plus a
  *You and the artist* list of your own most-played, liked and downloaded songs by them.
- **Song recognition listens with a sound wave** and shows what it's doing: notes
  while it listens, sparks while it searches, and a clear "Song not found" with tips.

**New features**
- Choose the three mini-player buttons for each design in Look & Feel.
- The Cassette player works like a real tape: the tape winds from reel to reel through the song.
- Stop a downloading album or playlist from its own page, with its own download animation.
- Spotify and CSV playlist imports pick the right songs: same title and artist, no covers or karaoke.
- Opening is faster: Home shows as soon as it is built, and the last Home page appears at once.
- The Changelog page opens on the newest release.
- Fifteen languages have every newer screen translated, including the festival greetings.
- A small *Star on GitHub* card now and then, never over music; No thanks hides it.

**Fixes and improvements**
- Signing in works on more phones: a visit to the sign-in page without finishing
  no longer counts as signed in ([#38](https://github.com/rajendra7169/blazify/issues/38)).
- Bluetooth headphones no longer skip the song they connect to; a quick double
  press counts once ([#32](https://github.com/rajendra7169/blazify/issues/32)).
- The search clear button shows recent searches, Browse and the keyboard instead
  of an empty box over old results ([#35](https://github.com/rajendra7169/blazify/issues/35)).
- A cleared notification no longer comes back after the app is swiped away while paused.
- Opening an album no longer removes artists from your library.
- Liked songs are no longer unliked when a sync with your account stops partway.
- Pause listen history now also stops plays going to your YouTube history.
- Home fills in by itself when the connection comes back.
- No crash after a phone restart, and none from Play next or Add to queue right after opening.
- Adding or switching accounts no longer hangs on "Signing in".
- Home-screen widgets use far less battery while music plays.
- With large text, the mini-player keeps the artist line.
- TalkBack names the song recognition, account, settings and clear-search buttons.

---

### 9.18.0 · 30 October 2026

**Highlights**
- **Songs no longer stop about 30 seconds in.** On phones where YouTube's token
  can't be made, the song now comes from a source that needs none and plays to
  the end ([#23](https://github.com/rajendra7169/blazify/issues/23)).
- **Half the download:** about 14 MB instead of 29 MB.
- **Music keeps going without a connection:** on Wi-Fi the next three songs are
  saved to the phone, and with no connection the queue goes on with songs that are there.
- **Offline, Home plays what you have:** shuffle, For you and Speed dial play the songs saved on your phone.
- **Sync a song's plain lyrics yourself:** tap along as it plays and the lines light up in time from then on.

**New features**
- Remove from queue in a song's menu, not only by swiping it away.
- Discord shows Blazify as what you are listening on.
- The Ring player has shuffle on the left and repeat on the right, with the standard play button.
- Spanish has every newer text, for Spain and Latin America.

**Fixes and improvements**
- The search screen no longer breaks after you delete a search
  ([#24](https://github.com/rajendra7169/blazify/issues/24)).
- A song YouTube turns away with a "confirm you're not a bot" check is asked for again with a fresh session.
- Going back while editing a search returns to its results.
- Last.fm scrobbling works again (in the F-Droid build, add your own Last.fm key).
- Shuffle with crossfade keeps one shuffled order.
- With explicit songs or videos hidden, tapping a song plays that song, not the one that moved into its place.
- A playlist sorted by artist keeps each artist's songs together, ordered by album.
- Lyrics: the current line no longer hides behind the Sources button.
- Equalizer graph labels are no longer cut off.
- The playback error report shows the real time of the error.

---

### 9.17.0 · 8 October 2026

**Highlights**
- **Opens about twice as fast:** Home appears in roughly half the time, straight from the launch screen.
- **A new look for loading:** Blazify's own logo tells its little story wherever the app waits.
- **Browse, mood and genre pages, redone:** genres ordered by what you listen to,
  mood pages with big cards and songs as a list.
- **Smoother on every phone:** Search scrolls smoothly again, and the screen rests when nothing is changing.
- **Updates keep coming even if GitHub doesn't answer:** the app falls back to
  Blazify's own website, then GitLab and Codeberg, and resumes a dropped download.

**New features**
- One button row for playlists and albums: like and download, Play, shuffle and more.
- Lists open on the song that is playing.
- Download sits among the first tiles of a song's menu.
- Every cover shows the Blazify mark while it loads.
- Home's greeting card takes the colour of the song that is playing.
- Blaze Together runs on Blazify's own server, and says why if a room can't be made.

**Fixes and improvements**
- Quick picks, Daily discover and radio find related songs again.
- Forgotten favourites holds the songs you have stopped playing.
- Choosing another song after one failed to load now plays it.
- A song link that opens Blazify always plays.
- Fixed a crash when a cover could not load.
- Pressing Next shows the new cover at once.
- Quick picks stay where they first appear.
- Video Art plays to the end of the song and picks the official video closest in length.
- Onboarding stays inside the screen edges.

**Also in October:** Blazify is now **on F-Droid**, built and checked by F-Droid itself.

---

### 9.16.0 · 26 September 2026

**The song, seen and heard**
- **Video Art player:** the song's own official video plays behind the player,
  muted and kept in step with the audio. It stays off on mobile data unless you
  ask (voted for in [#8](https://github.com/rajendra7169/blazify/discussions/8)).
- **Radio stations play:** the live broadcasts in Listen together work, marked LIVE while on air.
- **Skip the parts that are not the song:** SponsorBlock's community marks, so
  talking intros, credits and sponsor breaks are jumped, and the lyrics shift with
  them. Off until you turn it on (voted for in [#12](https://github.com/rajendra7169/blazify/discussions/12)).

**Bringing music in, and passing it on**
- **Import playlists from Spotify:** paste a playlist or album link and Blazify
  builds it here, telling you what it could not find
  (voted for in [#13](https://github.com/rajendra7169/blazify/discussions/13)).
- **Share a playlist** as a link or a QR code. The songs travel in the link itself.
- **Scrobble to ListenBrainz**, alongside Last.fm
  (voted for in [#10](https://github.com/rajendra7169/blazify/discussions/10)).

**The queue and the player**
- **Swipe a song to the right** in the queue and it plays next.
- **Jump to the playing song** in a long playlist, album or library list.
- **Play a song a set number of times** before the queue carries on.
- **Block an artist** and they stay out of Home, search, picks and radio.
- Updates download in the app, with a progress bar.

**Everywhere else**
- **Sideways screens and tablets:** the player designs, the theme gallery and Look & Feel all fit a wide screen.
- **15 more languages** filled in, including Spanish, Portuguese, Hindi, Arabic,
  Chinese, Russian, French, German, Japanese, Korean, Turkish and Vietnamese.
- Search shows its results as soon as YouTube answers.
- A lost connection no longer loses the song: minutes are fetched ahead and playback picks up when it returns.

---

### 9.14.0 · 15 September 2026

**Playback you can count on**
- Songs start faster and fail less often. Blazify keeps its own up-to-date copy of
  what YouTube's player needs and fetches a fresh link when a stream expires.
- Where you were is saved every few seconds, and shuffle stays on after the app is closed.
- Opening a song link plays that song straight away.
- When a song can't play, the error says why, with a **Copy details** button.

**Lyrics**
- Tighter timing: a line lights up just before it's sung and stays lit through short pauses.
- New settings for text size, line spacing, glow, and animation style (Karaoke or Fade).

**Your music, your way**
- **Don't play this song:** hidden songs stay out of queues, recommendations and Android Auto.
- Choose whether new songs go to the top or the bottom of a playlist.
- Play next picks play in the order you pick them.
- Podcasts remember their own playback speed.

**Player**
- Double-tap to seek on every player design. On the Record player, turn the record to seek.
- The Cassette player's keys have labels.

**Discover**
- Charts and New releases open from the Search tab.
- Quick picks bring in more new music.
- Wrapped comes back every December and January, for the right year.

**Shortcuts and data**
- A Play/pause tile for Quick Settings, and Liked, Downloads and Shuffle shortcuts on the app icon.
- Mobile data controls in Player settings.

**More devices**
- Installs on Intel and AMD devices too: Waydroid, Android emulators, x86 tablets
  and TV boxes (voted for in [#15](https://github.com/rajendra7169/blazify/discussions/15)).

---

### 9.13.3 · 8 September 2026

- **Fixed a crash on opening** on some phones. A song whose length YouTube didn't
  give made the app close itself. Found thanks to a Report a problem from a realme phone.
- **Nothing in the player can close the app any more:** 64 pieces of background
  work now log a failure and carry on, instead of crashing.
- Release notes read cleanly inside the app.

---

### 9.13.2 · 6 September 2026

- **The first song starts in about three seconds,** instead of ten or more.
- **Music on your phone actually plays:** MP3, FLAC, Ogg, Opus and WAV, with
  cover art (requested in [#1](https://github.com/rajendra7169/blazify/issues/1)).
- **Fix a badly named file:** ⋮ › Edit sets its title, artist and album inside
  Blazify, without touching the file.
- **Browse your music by folder,** and leave out short recordings like voice notes (Settings › Storage).
- Room invites open a page that exists, the profile icon opens the account sheet,
  and menus no longer offer a local file things it can't do.

---

### 9.13.0 · 4 September 2026

- **Music that's already on your phone:** pick your music folders and the songs sit
  in the library beside everything else.
- **Report a problem** writes the report for you: version, phone, Android and language.
- **Search opens on Browse:** moods and genres in their own colours, recent searches you can all see.
- **The player says what's on:** queue, sleep timer and lyrics turn amber while on.
- **Pure black is properly black** on every card, sheet and search field.
- Listen together no longer stalls guests, and local songs get sharp artwork.

---

### 9.12.6 · 2 September 2026

- **Star Blazify on GitHub** from the About page.
- A build library was replaced so F-Droid can build Blazify.

---

### 9.12.5 · 1 September 2026

- Nothing changes in the app. The F-Droid-style build no longer asks for
  permission to install packages, and the build no longer downloads its own tools.

---

### 9.12.4 · 26 August 2026

- **Signed with a new key:** coming from 9.12.3, back up, uninstall, then install
  (see [MIGRATION.md](MIGRATION.md)).
- **Songs play again when you are signed in,** and a stale sign-in mends itself.
- **The next song is ready before the gap,** and a refused stream moves to one that works in about four seconds.
- **Updates from inside the app:** a new version is offered once when you open
  the app, and Settings › Updater checks on demand.
- The release notes are inside the app, so the Changelog works offline.

---

### 9.12.3 · 19 July 2026 — the first Blazify

- **Rebuilt equalizer:** ten bands with a live curve, 13 presets, preamp, bass boost, surround and reverb.
- **Look & Feel hub:** a live phone preview across Theme, Player, Mini-player,
  Lyrics and Home, a custom accent colour picker, and dynamic colours from the album art.
- **Player:** the capsule seek bar, four seek-bar styles (Capsule, Wavy, Slim,
  Squiggly), five layouts (Classic, Ring, Full art, Record, Cassette), and audio output switching.
- **First run:** an animated splash and a four-page welcome with real previews.
- The Blaze look: amber and orange on pure black, the flame logo, and the Home greeting card.
