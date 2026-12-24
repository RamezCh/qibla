package app.qibla.core

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Earth's expected magnetic field. Strengths in microtesla, angles in degrees (dip is positive downwards). */
data class MagneticField(val declination: Double, val dip: Double, val horizontal: Double, val vertical: Double) {
    val strength get() = hypot(horizontal, vertical)

    /** WMM2025's published declination error model (1 sigma, degrees). */
    val declinationError get() = sqrt(0.26 * 0.26 + (5.417 / max(horizontal, 0.01)).let { it * it })
}

object Magnetic {
    const val VALID_FROM = 2025.0
    const val VALID_UNTIL = 2030.0
    private const val N = 12
    private const val RE = 6371.2

    private val g = Array(N + 1) { DoubleArray(N + 1) }
    private val h = Array(N + 1) { DoubleArray(N + 1) }
    private val gd = Array(N + 1) { DoubleArray(N + 1) }
    private val hd = Array(N + 1) { DoubleArray(N + 1) }

    init {
        WMM2025_COEFFICIENTS.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val f = line.trim().split(Regex("\\s+"))
            val n = f[0].toInt(); val m = f[1].toInt()
            g[n][m] = f[2].toDouble(); h[n][m] = f[3].toDouble()
            gd[n][m] = f[4].toDouble(); hd[n][m] = f[5].toDouble()
        }
    }

    fun decimalYear(epochMillis: Long): Double {
        val t = java.time.Instant.ofEpochMilli(epochMillis).atOffset(java.time.ZoneOffset.UTC)
        return t.year + (t.dayOfYear - 1 + t.toLocalTime().toSecondOfDay() / 86400.0) / t.toLocalDate().lengthOfYear()
    }

    fun isCurrent(year: Double) = year >= VALID_FROM && year < VALID_UNTIL

    fun field(at: LatLon, altitudeKm: Double, year: Double): MagneticField {
        // The east component divides by cos(latitude), so stay a hair away from the poles.
        val phi = at.lat.coerceIn(-89.9999, 89.9999) * DEG
        val lam = at.lon * DEG
        val a = 6378.137; val e2 = 0.0066943799901413165
        val rc = a / sqrt(1 - e2 * sin(phi) * sin(phi))
        val p = (rc + altitudeKm) * cos(phi)
        val z = (rc * (1 - e2) + altitudeKm) * sin(phi)
        val r = hypot(p, z)
        val phiC = asin(z / r)
        val ct = sin(phiC); val st = cos(phiC)
        val dt = year - VALID_FROM

        // Schmidt semi-normalised associated Legendre functions of colatitude and their derivatives.
        val pn = Array(N + 1) { DoubleArray(N + 1) }
        val dp = Array(N + 1) { DoubleArray(N + 1) }
        pn[0][0] = 1.0
        for (n in 1..N) for (m in 0..n) {
            if (n == m) {
                val k = if (n == 1) 1.0 else sqrt((2.0 * n - 1) / (2.0 * n))
                pn[n][m] = k * st * pn[n - 1][m - 1]
                dp[n][m] = k * (st * dp[n - 1][m - 1] + ct * pn[n - 1][m - 1])
            } else {
                val d = sqrt((n * n - m * m).toDouble())
                val k = if (n >= 2) sqrt(((n - 1) * (n - 1) - m * m).toDouble().coerceAtLeast(0.0)) else 0.0
                val p2 = if (n >= 2) pn[n - 2][m] else 0.0
                val d2 = if (n >= 2) dp[n - 2][m] else 0.0
                pn[n][m] = ((2 * n - 1) * ct * pn[n - 1][m] - k * p2) / d
                dp[n][m] = ((2 * n - 1) * (ct * dp[n - 1][m] - st * pn[n - 1][m]) - k * d2) / d
            }
        }
        var xc = 0.0; var y = 0.0; var zc = 0.0
        for (n in 1..N) {
            val ratio = Math.pow(RE / r, n + 2.0)
            for (m in 0..n) {
                val gg = g[n][m] + dt * gd[n][m]; val hh = h[n][m] + dt * hd[n][m]
                val c = cos(m * lam); val s = sin(m * lam)
                xc += ratio * (gg * c + hh * s) * dp[n][m]
                y += ratio * m * (gg * s - hh * c) * pn[n][m] / st
                zc -= ratio * (n + 1) * (gg * c + hh * s) * pn[n][m]
            }
        }
        val psi = phiC - phi
        val x = xc * cos(psi) - zc * sin(psi)
        val zz = xc * sin(psi) + zc * cos(psi)
        val hor = hypot(x, y)
        return MagneticField(atan2(y, x) / DEG, atan2(zz, hor) / DEG, hor / 1000, zz / 1000)
    }
}
