package com.downloadhub.core

/**
 * Picks the finished downloads whose file has been gone for [graceMillis], so they can leave the list.
 *
 * shortcut: the clock is in memory and restarts with the app; persist it if that ever matters.
 */
class RemovedSweep(private val graceMillis: Long = 10 * 60_000L) {
    private val since = HashMap<String, Long>()

    /** [missing] is every id whose file is gone right now; a file that comes back starts over. */
    @Synchronized
    fun due(missing: Set<String>, now: Long = System.currentTimeMillis()): Set<String> {
        since.keys.retainAll(missing)
        return missing.filterTo(mutableSetOf()) { now - since.getOrPut(it) { now } >= graceMillis }
    }
}
