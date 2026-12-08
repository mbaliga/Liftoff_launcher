package com.bos.sphere.core.signals

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/** Where a live battery reading comes from; tests inject [FixedBatterySource]. Mirrors [SignalSource]'s shape. */
interface BatterySource {
    /** Cold flow: collecting registers the receiver, cancelling unregisters it. Collect only while the surface is visible. */
    fun states(): Flow<BatteryState>
}

class FixedBatterySource(private val state: BatteryState) : BatterySource {
    override fun states(): Flow<BatteryState> = flow { emit(state) }
}

/** The phone's real battery through the sticky ACTION_BATTERY_CHANGED broadcast; no permission needed. */
class AndroidBatterySource(context: Context) : BatterySource {
    private val app = context.applicationContext

    override fun states(): Flow<BatteryState> = callbackFlow {
        fun publish(i: Intent?) {
            val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            trySend(SystemStateLogic.battery(level, scale, status))
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) = publish(i)
        }
        val sticky = runCatching { app.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED) }.getOrNull()
        publish(sticky)
        awaitClose { runCatching { app.unregisterReceiver(receiver) } }
    }.distinctUntilChanged()
}
