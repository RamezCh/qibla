package app.qibla.core

/** How far from the exact qibla the Hanafi school accepts, for someone who can't see the Kaaba. The app still guides to the exact line. */
object Zone {
    /** The outer limit, in degrees to either side. */
    const val HANAFI = 45.0

    /** The limit some Hanafi scholars give to be cautious. */
    const val HANAFI_CAUTIOUS = 24.0

    /** Around Makkah the Kaaba may be in sight, and then only the exact direction counts. */
    fun hanafiApplies(distanceMetres: Double) = distanceMetres > 20_000
}
