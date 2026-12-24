package app.qibla.core

import kotlin.math.max

/** One location report: [error] in metres as claimed by the phone, [seconds] on a steady clock. */
data class Fix(val at: LatLon, val error: Double, val seconds: Double)

/**
 * Keeps one steady position. Indoors a phone can report two places streets apart in turn, each claiming to be precise.
 * This stays at one of them, and says how far the other one was, until the reports settle somewhere else.
 */
class SteadyPlace {
    private var here: Fix? = null
    private var lastSeconds = 0.0
    private var candidate: Fix? = null
    private var since = 0.0
    private var count = 0
    private var left: LatLon? = null
    private var disputeDistance = 0.0
    private var disputeUntil = 0.0

    fun offer(f: Fix): Fix {
        val h = here
        val quiet = f.seconds - lastSeconds > GAP
        lastSeconds = f.seconds
        if (h == null || quiet) { left = null; disputeUntil = 0.0; return take(f) }
        val d = Geo.inverse(h.at, f.at).distance
        if (d <= MARGIN + h.error + f.error) {
            candidate = null
            // Only a clearly better report moves the position.
            return if (f.error < 0.7 * h.error) take(f) else result(f.seconds)
        }
        disputeDistance = d; disputeUntil = f.seconds + DISPUTE
        val c = candidate
        if (c != null && Geo.inverse(c.at, f.at).distance <= MARGIN + c.error + f.error + SPEED * (f.seconds - c.seconds)) count++
        else { count = 1; since = f.seconds }
        candidate = f
        // Going back to a place that was just given up needs much longer agreement, or it would flip for ever.
        val back = left?.let { Geo.inverse(it, f.at).distance <= MARGIN + 2 * f.error } == true
        val settled = count >= 4 && f.seconds - since >= if (back) 60 else 8
        if (settled || !back && f.error < 0.5 * h.error) {
            left = h.at
            if (settled) disputeUntil = 0.0
            return take(f)
        }
        return result(f.seconds)
    }

    private fun take(f: Fix): Fix { here = f; candidate = null; return result(f.seconds) }

    private fun result(now: Double): Fix = here!!.let { it.copy(error = if (now < disputeUntil) max(it.error, disputeDistance) else it.error, seconds = now) }

    private companion object {
        const val GAP = 60.0; const val DISPUTE = 30.0; const val MARGIN = 15.0; const val SPEED = 40.0
    }
}
