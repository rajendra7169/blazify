/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import timber.log.Timber

/**
 * Whether the phone is playing into a car: Android Auto on its screen, or Android built into the car.
 *
 * Android Auto answers this through a small public table of its own (the one the car app library
 * reads) and announces each change, so no extra library is needed. A phone without Android Auto
 * simply never says yes.
 */
object CarConnection {
    private const val ACTION_UPDATED = "androidx.car.app.connection.action.CAR_CONNECTION_UPDATED"
    private val TABLE = Uri.Builder().scheme("content").authority("androidx.car.app.connection").build()
    private const val STATE = "CarConnectionState"

    fun connected(context: Context): Flow<Boolean> {
        val app = context.applicationContext
        if (app.packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) return flowOf(true)
        return callbackFlow {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    trySend(read(app))
                }
            }
            val registered = runCatching {
                ContextCompat.registerReceiver(app, receiver, IntentFilter(ACTION_UPDATED), ContextCompat.RECEIVER_EXPORTED)
            }.isSuccess
            trySend(read(app))
            awaitClose { if (registered) runCatching { app.unregisterReceiver(receiver) } }
        }.flowOn(Dispatchers.IO).distinctUntilChanged()
    }

    private fun read(context: Context): Boolean =
        runCatching {
            context.contentResolver.query(TABLE, arrayOf(STATE), null, null, null)?.use { row ->
                row.moveToFirst() && row.getInt(row.getColumnIndexOrThrow(STATE)) != 0
            } ?: false
        }.onFailure { Timber.tag("CarConnection").d(it, "No car connection table") }
            .getOrDefault(false)
            .also { Timber.tag("CarConnection").d("In a car: %s", it) }
}
