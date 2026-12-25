package app.qibla.core

/** How long a location may stand for where someone is now. All times in milliseconds. */
object Age {
    /** Up to this age a report counts as a new location. Phones hand out positions from hours ago, for example from last night at home. */
    const val CURRENT = 2 * 60_000L

    /** While the app is open a location stays, but after this long without any new report the screen says how old it is. */
    const val TELL = 10 * 60_000L

    /** The age of a report, or null when it can't be used as a new location: too old, or from before the phone restarted. */
    fun ofNew(fixedAt: Long, now: Long): Long? = (now - fixedAt).takeIf { it in -1000..CURRENT }?.coerceAtLeast(0)
}
