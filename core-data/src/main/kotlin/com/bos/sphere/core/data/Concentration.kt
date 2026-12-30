package com.bos.sphere.core.data

import android.content.Context
import com.asystemofcells.rhythmnow.RhythmNow
import com.asystemofcells.rhythmnow.RhythmNowContract
import com.asystemofcells.rhythmnow.RhythmNowReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * What Ebbflow says about the person's concentration right now (rhythm-now/1, docs/decisions/ebbflowNow.md): [level] 0 = like their own rest, 1 = like their own
 * concentrating, null = no reading. It is a guess about effort, so Liftoff only ever lets it colour or dim something: it is never an alarm, never stored, never sent.
 * [words] is an English key for L10n. [sample] marks a made-up headset.
 */
data class Concentration(val level: Float?, val words: String, val sample: Boolean = false) {
    /** The calm styles' reading: a live value, or idle (one still, neutral frame) when there is nothing to go by. */
    fun reading(): IndicatorReading = if (level == null) IndicatorReading(ReadingKind.Idle, 0f, "", sample = sample) else IndicatorReading(ReadingKind.Live, level, "", sample = sample)

    companion object {
        /** How slowly anything on screen follows a new reading. */
        const val EASE_MS = 4000

        val Missing = Concentration(null, "Ebbflow isn't on this phone")

        fun of(n: RhythmNow): Concentration = Concentration(
            if (n.known()) n.levelOr(0f).coerceIn(0f, 1f) else null,
            when {
                n.state == RhythmNowContract.STATE_CONCENTRATING -> "Concentrating"
                n.state == RhythmNowContract.STATE_BETWEEN -> "In between"
                n.state == RhythmNowContract.STATE_RESTING -> "Resting"
                n.why == RhythmNowContract.WHY_MISSING -> Missing.words
                n.why == RhythmNowContract.WHY_NOT_ALLOWED -> "Switch Liftoff on in Ebbflow"
                n.why == RhythmNowContract.WHY_OFF -> "Ebbflow isn't recording"
                n.why == RhythmNowContract.WHY_UNTAUGHT -> "Ebbflow hasn't learned your concentration yet"
                n.why == RhythmNowContract.WHY_SETTLING -> "Ebbflow is settling"
                n.why == RhythmNowContract.WHY_STOPPED -> "Ebbflow stopped"
                else -> "Can't tell right now"
            },
            n.sample,
        )
    }
}

/** Where the reading comes from; tests inject [FixedConcentrationSource]. */
interface ConcentrationSource {
    /** Cold flow: collecting starts listening, cancelling stops. Collect only while something shows it. */
    fun readings(): Flow<Concentration>
}

class FixedConcentrationSource(private val value: Concentration) : ConcentrationSource {
    override fun readings(): Flow<Concentration> = flow { emit(value) }
}

/** Ebbflow on this phone. It answers only while the person has Liftoff switched on there; whatever goes wrong arrives as "no reading". */
class EbbflowSource(context: Context) : ConcentrationSource {
    private val app = context.applicationContext

    override fun readings(): Flow<Concentration> = callbackFlow {
        val reader = RhythmNowReader(app) { trySend(Concentration.of(it)) }
        reader.start()
        awaitClose { reader.stop() }
    }.flowOn(Dispatchers.Main.immediate)
}

/** Opens Ebbflow's page where the person switches Liftoff on; false when there is nothing to open. */
fun openEbbflow(context: Context): Boolean {
    val intent = RhythmNowReader.allowIntent(context) ?: return false
    return runCatching { context.startActivity(intent) }.isSuccess
}
