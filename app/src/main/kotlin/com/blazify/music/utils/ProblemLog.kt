/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * What the app has been doing lately, kept on the phone so a problem report can carry it.
 *
 * Most people who report a problem cannot say more than "no sound" — and they should not have
 * to. The app already writes what it does to Android's log, which only a developer with a cable
 * can read; this keeps the recent part of it in the app as well, so a report sent with an empty
 * message still says what happened.
 *
 * Two lists: [events] keeps every info, warning and error line and the explicit [note]s (what
 * the player did and why, sound devices coming and going), and [chatter] keeps the most recent
 * debug lines, which come in quickly. Both survive a restart (a crash, Android stopping the app)
 * in a small file, and both stay on the phone: nothing is sent unless the person sends a report.
 * Links and long tokens are cut out of every line before it is kept.
 */
object ProblemLog {
    private const val EVENTS = 400
    private const val CHATTER = 150
    private const val LINE = 400

    private val events = ArrayDeque<String>()
    private val chatter = ArrayDeque<String>()
    private val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val writer = Executors.newSingleThreadScheduledExecutor { Thread(it, "ProblemLog").apply { isDaemon = true } }
    private var file: File? = null
    private var saveQueued = false

    /** Loads what was kept before this start and begins keeping lines. Call once, early. */
    fun install(context: Context) {
        val f = File(context.filesDir, "problem-log.txt")
        file = f
        runCatching {
            if (f.exists()) {
                val lines = f.readLines()
                val split = lines.indexOf(CHATTER_MARK)
                synchronized(this) {
                    (if (split >= 0) lines.subList(0, split) else lines).takeLast(EVENTS).forEach(events::addLast)
                    if (split >= 0) lines.subList(split + 1, lines.size).takeLast(CHATTER).forEach(chatter::addLast)
                }
            }
        }
        Timber.plant(Tree)
        note("App", "started")
        watchNetwork(context)
    }

    /** Connection lost, back, or changed between Wi-Fi, mobile data and VPN: the cause of many "stopped" reports. */
    private fun watchNetwork(context: Context) {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    private var last: String? = null

                    override fun onCapabilitiesChanged(
                        network: Network,
                        caps: NetworkCapabilities,
                    ) {
                        val kind =
                            when {
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
                                else -> "other"
                            }
                        val now = kind + if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) "" else " (no internet)"
                        if (now != last) {
                            last = now
                            note("Network", "on $now")
                        }
                    }

                    override fun onLost(network: Network) {
                        last = null
                        note("Network", "connection lost")
                    }
                },
            )
        }
    }

    /** Something worth knowing when a problem comes in: what the player did, and why. */
    fun note(
        area: String,
        message: String,
    ) = add(Log.INFO, area, message)

    private fun add(
        priority: Int,
        tag: String?,
        message: String,
    ) {
        val level = when (priority) {
            Log.VERBOSE -> 'V'
            Log.DEBUG -> 'D'
            Log.INFO -> 'I'
            Log.WARN -> 'W'
            Log.ERROR -> 'E'
            else -> 'A'
        }
        val line = "${synchronized(time) { time.format(Date()) }} $level ${tag ?: "-"}: ${scrub(message)}".take(LINE)
        synchronized(this) {
            val list = if (priority >= Log.INFO) events else chatter
            list.addLast(line)
            while (list.size > if (list === events) EVENTS else CHATTER) list.removeFirst()
        }
        save(if (priority >= Log.ERROR) 0L else 5L)
    }

    private fun save(delaySeconds: Long) {
        synchronized(this) {
            if (saveQueued) return
            saveQueued = true
        }
        writer.schedule({
            val text =
                synchronized(this) {
                    saveQueued = false
                    (events + CHATTER_MARK + chatter).joinToString("\n")
                }
            runCatching { file?.writeText(text) }
        }, delaySeconds, TimeUnit.SECONDS)
    }

    /** Both lists as one text, oldest first, the debug lines after the events. */
    fun text(maxChars: Int): String {
        val (e, c) = synchronized(this) { events.toList() to chatter.toList() }
        // Newest lines matter most: drop from the old end until it fits.
        val out = ArrayDeque<String>()
        var size = 0
        for (line in c.asReversed()) {
            if (size + line.length + 1 > maxChars / 3) break
            out.addFirst(line)
            size += line.length + 1
        }
        out.addFirst("--- recent detail ---")
        val ev = ArrayDeque<String>()
        for (line in e.asReversed()) {
            if (size + line.length + 1 > maxChars) break
            ev.addFirst(line)
            size += line.length + 1
        }
        return (ev + out).joinToString("\n")
    }

    /** No links (stream links carry the person's address), no tokens, no email addresses. */
    internal fun scrub(s: String): String =
        s
            .replace(LINK, "<link>")
            .replace(EMAIL, "<email>")
            .replace(TOKEN, "<token>")
            .replace('\n', ' ')

    private val LINK = Regex("""(?i)\b(?:https?|content|file)://\S+""")
    private val EMAIL = Regex("""[\w.+-]+@[\w-]+\.[\w.]+""")
    private val TOKEN = Regex("""[A-Za-z0-9_\-+/=]{40,}""")
    private const val CHATTER_MARK = "#chatter"

    private object Tree : Timber.Tree() {
        override fun isLoggable(
            tag: String?,
            priority: Int,
        ) = priority >= Log.DEBUG

        override fun log(
            priority: Int,
            tag: String?,
            message: String,
            t: Throwable?,
        ) {
            // Timber appends the stack trace to the message; the first lines say enough.
            val short =
                if (t != null) {
                    message.lineSequence().take(4).joinToString(" | ")
                } else {
                    message
                }
            add(priority, tag ?: if (priority >= Log.WARN) caller() else null, short)
        }

        /** The class that logged, for warnings and errors that came without a tag (rare, so the cost is fine). */
        private fun caller(): String? =
            Throwable().stackTrace
                .firstOrNull { f -> SKIP.none { f.className.startsWith(it) } }
                ?.className
                ?.substringAfterLast('.')
                ?.substringBefore('$')

        private val SKIP = listOf("timber.", "com.blazify.music.utils.ProblemLog")
    }
}
