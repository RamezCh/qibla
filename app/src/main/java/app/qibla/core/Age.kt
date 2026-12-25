package app.qibla.core

/** How long a location may stand for where someone is now. All times in milliseconds. */
object Age {
    /** Up to this age a location counts as current. Phones hand out positions from hours ago, for example from last night at home. */
    const val CURRENT = 2 * 60_000L

    /** With the app open but no new report, the last location is shown with its age for this long, then dropped. */
    const val DROP = 30 * 60_000L
    private const val METRES_PER_MILLI = 50_000.0 / 3_600_000

    /** The age of a report, or null when it can't be used as a new location: too old, or from before the phone restarted. */
    fun ofNew(fixedAt: Long, now: Long): Long? = (now - fixedAt).takeIf { it in -1000..CURRENT }?.coerceAtLeast(0)

    /** How far someone may have gone since. */
    fun moved(age: Long): Double = (age - CURRENT).coerceAtLeast(0) * METRES_PER_MILLI
}
