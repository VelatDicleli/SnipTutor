package com.kalemleciz.tts

/**
 * Line ordering: even if synthesis results arrive late or out of order,
 * lines are played sequentially. reset() skips everything pending; a late
 * result from a synthesis started before reset is silently dropped.
 */
internal class LineSequencer<T : Any> {

    class Taken<T>(val seq: Int, val clip: T, val epoch: Int)

    private var lastAllocated = 0
    private var playSeq = 1
    private val results = HashMap<Int, T>()

    @Volatile var epoch = 0
        private set

    @Synchronized fun allocate(): Int = ++lastAllocated

    @Synchronized fun isStale(seq: Int): Boolean = seq < playSeq

    @Synchronized fun offer(seq: Int, clip: T) {
        if (seq >= playSeq) results[seq] = clip
    }

    /** Takes the next line if ready; null otherwise. */
    @Synchronized fun poll(): Taken<T>? {
        val clip = results.remove(playSeq) ?: return null
        return Taken(playSeq++, clip, epoch)
    }

    /** The line whose turn has come but whose result hasn't arrived yet; null if none. */
    @Synchronized fun waitingSeq(): Int? =
        if (playSeq <= lastAllocated && playSeq !in results) playSeq else null

    /** Skips a stuck line (only if it is still next in line). */
    @Synchronized fun skip(seq: Int): Boolean {
        if (seq != playSeq) return false
        playSeq++
        return true
    }

    @Synchronized fun reset() {
        epoch++
        results.clear()
        playSeq = lastAllocated + 1
    }
}
