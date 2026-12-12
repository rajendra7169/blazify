/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import com.blazify.music.BuildConfig
import com.blazify.music.R
import java.io.File
import java.net.URLEncoder
import java.util.Locale

/**
 * Reporting a problem without leaving the app.
 *
 * Almost every report that never gets sent is lost at the step where somebody has to find out
 * where to send it, then work out which version they are on, then describe their phone. And
 * most of the ones that are sent say only "it doesn't play": the person cannot know why, and
 * should not have to. So a report carries, as well as the version and phone, how the sound is
 * set up right now (where it is going, the volume, why the player may be holding it back) and
 * the app's own recent log ([ProblemLog]). A report sent with nothing written in it still says
 * what happened.
 *
 * All of it is shown before anything is sent, and nothing leaves the phone unless the person
 * sends it. Links, tokens and email addresses are cut out of the log as it is kept.
 */
object BugReport {
    private const val ISSUES = "https://github.com/rajendra7169/blazify/issues/new"
    private const val EMAIL = "rajendrapandey199971@gmail.com"

    /** The longest report: fits a WhatsApp message (65,536) and any clipboard with room to spare. */
    private const val MAX_REPORT = 30_000

    /** Set by the playback service while it has a player: the player as it is right now. */
    @Volatile
    var playerState: (() -> String)? = null

    /** The output picked in Blazify's own sound output menu, if one was; Android chooses otherwise. */
    @Volatile
    var chosenOutput: String? = null

    /** The one-tap answers to "what's wrong?", so nobody has to find words for it. */
    enum class Kind(
        @StringRes val label: Int,
        val english: String,
    ) {
        NO_SOUND(R.string.report_kind_no_sound, "No sound"),
        WONT_PLAY(R.string.report_kind_wont_play, "Songs won't play"),
        STOPS(R.string.report_kind_stops, "Stops or skips by itself"),
        CRASH(R.string.report_kind_crash, "App closes or freezes"),
        OTHER(R.string.report_kind_other, "Something else"),
    }

    /** Everything that would otherwise be the first three questions of a reply. */
    fun details(): String =
        buildString {
            appendLine("Blazify ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.FLAVOR})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("${Build.MANUFACTURER} ${Build.MODEL}")
            append("Language ${Locale.getDefault()}")
        }

    /** The whole report: the person's answer, the phone, the sound right now, settings, the last crash and the log. */
    fun report(
        context: Context,
        kind: Kind?,
    ): String {
        val head =
            buildString {
                kind?.let { appendLine("Problem: ${it.english}") }
                appendLine(details())
                appendLine()
                appendLine("== Sound now ==")
                appendLine(sound(context))
                appendLine()
                appendLine("== Player ==")
                appendLine(runCatching { playerState?.invoke() }.getOrNull() ?: "Player: not running")
                appendLine()
                appendLine("== Settings ==")
                appendLine(settings(context))
                lastCrash(context)?.let {
                    appendLine()
                    appendLine("== Last crash ==")
                    appendLine(it)
                }
                appendLine()
                appendLine("== Recent log ==")
            }
        return head + ProblemLog.text(MAX_REPORT - head.length)
    }

    /** Where the sound is going, how loud Android has it, and anything that could keep it from the ear. */
    fun sound(context: Context): String =
        buildString {
            val am = context.getSystemService<AudioManager>()
            if (am == null) {
                append("No audio service")
                return@buildString
            }
            val vol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val muted = runCatching { am.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
            appendLine("Media volume: $vol of $max" + if (muted) " (muted)" else "")
            // getAudioDevicesForAttributes came in Android 13.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
                val route = runCatching { am.getAudioDevicesForAttributes(attrs) }.getOrNull().orEmpty()
                appendLine("Music goes to: " + (route.joinToString { describe(it) }.ifEmpty { "unknown" }))
            }
            val outputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
            appendLine("Connected outputs: " + outputs.joinToString { describe(it) })
            appendLine("Picked in Blazify: ${chosenOutput ?: "no (Android chooses)"}")
            appendLine("Phone mode: ${modeName(am.mode)}, other sound playing: ${am.isMusicActive}")
            @Suppress("DEPRECATION")
            append("Bluetooth media on: ${am.isBluetoothA2dpOn}, call audio on: ${am.isBluetoothScoOn}")
        }

    /** The settings that change what reaches the ear or whether it plays. Nothing personal is read. */
    private fun settings(context: Context): String {
        val p = settingsSnapshot
        val parts = mutableListOf<String>()
        if (p != null) {
            fun b(name: String) = p[booleanPreferencesKey(name)]
            parts += "offload ${b("enableOffload") ?: false}"
            parts += "crossfade ${b("crossfadeEnabled") ?: false}"
            parts += "skip silence ${b("skipSilence") ?: false}"
            parts += "loudness normalisation ${b("audioNormalization") ?: "default"}"
            parts += "3D sound ${p[stringPreferencesKey("spatialSound")] ?: "OFF"}"
            parts += "quality ${p[stringPreferencesKey("audioQuality")] ?: "default"}"
            parts += "volume slider ${p[floatPreferencesKey("playerVolume")] ?: 1f}"
        } else {
            parts += "settings not read yet"
        }
        val power = context.getSystemService<PowerManager>()
        parts += "battery unrestricted ${power?.isIgnoringBatteryOptimizations(context.packageName) ?: "unknown"}"
        parts += "battery saver ${power?.isPowerSaveMode ?: "unknown"}"
        parts += "network ${network(context)}"
        return parts.joinToString(", ")
    }

    private fun network(context: Context): String {
        val cm = context.getSystemService<ConnectivityManager>() ?: return "unknown"
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull() ?: return "none"
        val kind =
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                else -> "other"
            }
        val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return if (online) kind else "$kind (no internet)"
    }

    /** The first lines of the newest crash the app saved, if any. */
    private fun lastCrash(context: Context): String? {
        val dirs = listOfNotNull(context.getExternalFilesDir(null), context.filesDir).map { File(it, "crashlogs") }
        val newest = dirs.flatMap { it.listFiles()?.toList().orEmpty() }.maxByOrNull { it.lastModified() } ?: return null
        return runCatching { newest.name + "\n" + newest.readLines().take(25).joinToString("\n") { ProblemLog.scrub(it) } }.getOrNull()
    }

    /** "Bluetooth headphones 'Liberty 4 NC'" — the kind of device and the name it gives itself. */
    fun describe(d: AudioDeviceInfo): String {
        val name = d.productName?.toString()?.takeIf { it.isNotBlank() && it != Build.MODEL }
        return typeName(d.type) + (name?.let { " '$it'" } ?: "")
    }

    private fun typeName(type: Int): String =
        when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "phone speaker"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "earpiece"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "wired headphones"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "wired headset"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth media"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth call audio"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB headset"
            AudioDeviceInfo.TYPE_USB_DEVICE -> "USB audio"
            AudioDeviceInfo.TYPE_HDMI -> "HDMI"
            AudioDeviceInfo.TYPE_HEARING_AID -> "hearing aid"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE Audio headset"
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth LE Audio speaker"
            AudioDeviceInfo.TYPE_BLE_BROADCAST -> "Bluetooth LE broadcast"
            AudioDeviceInfo.TYPE_REMOTE_SUBMIX -> "remote submix"
            AudioDeviceInfo.TYPE_TELEPHONY -> "telephony"
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "phone speaker (safe)"
            else -> "device type $type"
        }

    private fun modeName(mode: Int): String =
        when (mode) {
            AudioManager.MODE_NORMAL -> "normal"
            AudioManager.MODE_RINGTONE -> "ringing"
            AudioManager.MODE_IN_CALL -> "in a call"
            AudioManager.MODE_IN_COMMUNICATION -> "in a voice/video call app"
            AudioManager.MODE_CALL_SCREENING -> "call screening"
            else -> "mode $mode"
        }

    fun focusName(focus: Int): String =
        when (focus) {
            AudioManager.AUDIOFOCUS_GAIN -> "gained"
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT -> "gained (short)"
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> "gained (short, others lower)"
            AudioManager.AUDIOFOCUS_LOSS -> "lost to another app"
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> "lost for a moment"
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> "lowered for a moment"
            AudioManager.AUDIOFOCUS_NONE -> "none"
            else -> "focus $focus"
        }

    fun playReason(reason: Int): String =
        when (reason) {
            Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "asked (app, notification or headset)"
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "another app took the sound"
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "headphones were unplugged or disconnected"
            Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "a remote control"
            Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "the song ended"
            Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "held back too long"
            else -> "reason $reason"
        }

    fun stateName(state: Int): String =
        when (state) {
            Player.STATE_IDLE -> "idle"
            Player.STATE_BUFFERING -> "loading"
            Player.STATE_READY -> "ready"
            Player.STATE_ENDED -> "ended"
            else -> "state $state"
        }

    fun suppressionName(reason: Int): String =
        when (reason) {
            Player.PLAYBACK_SUPPRESSION_REASON_NONE -> "no"
            Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS -> "yes, another app has the sound for a moment"
            Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_OUTPUT -> "yes, the output is not suitable"
            Player.PLAYBACK_SUPPRESSION_REASON_SCRUBBING -> "yes, seeking"
            else -> "yes ($reason)"
        }

    /**
     * What the sound path did: the format each song opened with (and whether it went to the
     * hardware directly, "offload"), and every failure of the sound output. These are exactly
     * the facts a "plays but I hear nothing" report needs.
     */
    @UnstableApi
    object SoundListener : AnalyticsListener {
        override fun onAudioTrackInitialized(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig,
        ) {
            ProblemLog.note(
                "Sound",
                "output opened: encoding ${audioTrackConfig.encoding}, ${audioTrackConfig.sampleRate} Hz, " +
                    "channels ${Integer.bitCount(audioTrackConfig.channelConfig)}, offload ${audioTrackConfig.offload}, " +
                    "tunneling ${audioTrackConfig.tunneling}",
            )
        }

        override fun onAudioTrackReleased(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig,
        ) {
            ProblemLog.note("Sound", "output closed")
        }

        override fun onAudioSinkError(
            eventTime: AnalyticsListener.EventTime,
            audioSinkError: Exception,
        ) {
            ProblemLog.note("Sound", "output failed: ${audioSinkError.javaClass.simpleName}: ${audioSinkError.message}")
        }

        override fun onAudioCodecError(
            eventTime: AnalyticsListener.EventTime,
            audioCodecError: Exception,
        ) {
            ProblemLog.note("Sound", "decoder failed: ${audioCodecError.javaClass.simpleName}: ${audioCodecError.message}")
        }

        override fun onPlaybackSuppressionReasonChanged(
            eventTime: AnalyticsListener.EventTime,
            playbackSuppressionReason: Int,
        ) {
            ProblemLog.note("Player", "held back: ${suppressionName(playbackSuppressionReason)}")
        }

        override fun onPlayerError(
            eventTime: AnalyticsListener.EventTime,
            error: PlaybackException,
        ) {
            ProblemLog.note("Player", "error ${error.errorCodeName}: ${error.message} / ${error.cause?.javaClass?.simpleName}: ${error.cause?.message}")
        }
    }

    /** The bug report form, with the version and phone already filled in. */
    fun issueUrl(): String =
        issueUrl(
            version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.FLAVOR})",
            device = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} " +
                "(API ${Build.VERSION.SDK_INT}), language ${Locale.getDefault()}",
        )

    /**
     * The form fills each box from a query parameter named after the field's
     * id, so these land in their own boxes instead of one block of text in an
     * otherwise blank issue. The ids are the ones in
     * .github/ISSUE_TEMPLATE/bug_report.yml, and renaming one there leaves its
     * box empty here without any error.
     */
    internal fun issueUrl(
        version: String,
        device: String,
    ): String = "$ISSUES?template=bug_report.yml&version=${encode(version)}&device=${encode(device)}"

    /**
     * Opens the mail app with the report written in and attached as a file.
     *
     * A selector of mailto: keeps the chooser to mail apps, while ACTION_SEND lets the report go
     * as an attachment: a whole log in a mailto: link is too long for some mail apps, which then
     * open an empty message, and that is how reports arrived blank.
     */
    fun email(
        context: Context,
        kind: Kind?,
    ): Boolean {
        val full = report(context, kind)
        val subject = "Blazify ${BuildConfig.VERSION_NAME}: ${kind?.english ?: "problem report"}"
        val file =
            runCatching {
                val dir = File(context.cacheDir, "report").apply { mkdirs() }
                File(dir, "blazify-report.txt").apply { writeText(full) }
            }.getOrNull()
        val uri = file?.let { runCatching { FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", it) }.getOrNull() }
        val body = plainBody(kind, full.take(6_000) + if (full.length > 6_000) "\n… (the rest is in the attached file)" else "")
        val send =
            Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(EMAIL))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                if (uri != null) {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                selector = Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
            }
        val sent =
            runCatching {
                context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        if (sent) return true
        // No mail app took the attachment: the old way, text only.
        val mailto = "mailto:$EMAIL?subject=${encode(subject)}&body=${encode(plainBody(kind, full.take(6_000)))}"
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_SENDTO, mailto.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    /** mailto: wants percent-encoding, and a literal + is a space to a mail client. */
    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** The whole report, log included, ready to paste into WhatsApp, Telegram or an issue. */
    fun copyDetails(
        context: Context,
        kind: Kind?,
    ) {
        context.getSystemService<ClipboardManager>()
            ?.setPrimaryClip(ClipData.newPlainText("Blazify report", plainBody(kind, report(context, kind))))
    }

    /** The questions, then everything the app knows. Blank answers are fine: the rest still says a lot. */
    private fun plainBody(
        kind: Kind?,
        report: String,
    ): String =
        buildString {
            appendLine("What happened (optional):")
            appendLine()
            appendLine()
            appendLine("---")
            append(report)
        }
}
