package com.rpcil.prayersilence

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

enum class Method(
    val label: String,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaAfterMaghribMin: Int
) {
    MWL("Muslim World League", 18.0, 17.0, 0),
    EGYPT("Egyptian General Authority", 19.5, 17.5, 0),
    KARACHI("Univ. of Islamic Sciences, Karachi", 18.0, 18.0, 0),
    UMM_AL_QURA("Umm al-Qura, Makkah", 18.5, 0.0, 90)
}

data class DayTimes(
    val fajr: ZonedDateTime,
    val sunrise: ZonedDateTime,
    val dhuhr: ZonedDateTime,
    val asr: ZonedDateTime,
    val maghrib: ZonedDateTime,
    val isha: ZonedDateTime
)

/** Offline prayer time calculation (no internet or libraries needed). */
object PrayerCalc {

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)

    private fun fixAngle(a: Double): Double {
        var x = a % 360.0
        if (x < 0) x += 360.0
        return x
    }

    private fun fixHour(h: Double): Double {
        var x = h % 24.0
        if (x < 0) x += 24.0
        return x
    }

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private class Sun(val decl: Double, val eqt: Double)

    private fun sun(jd: Double): Sun {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)))
        val e = 23.439 - 0.00000036 * d
        val ra = fixHour(deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15.0)
        val eqt = q / 15.0 - ra
        val decl = deg(asin(sin(rad(e)) * sin(rad(l))))
        return Sun(decl, eqt)
    }

    fun compute(
        date: LocalDate,
        lat: Double,
        lon: Double,
        zone: ZoneId,
        method: Method,
        hanafi: Boolean
    ): DayTimes {
        val jd0 = julian(date.year, date.monthValue, date.dayOfMonth) - lon / 360.0
        val offsetHours =
            zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0

        fun midDay(t: Double): Double = fixHour(12.0 - sun(jd0 + t).eqt)

        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val s = sun(jd0 + t)
            val x = (-sin(rad(angle)) - sin(rad(s.decl)) * sin(rad(lat))) /
                (cos(rad(s.decl)) * cos(rad(lat)))
            val v = deg(acos(x.coerceIn(-1.0, 1.0))) / 15.0
            val noon = midDay(t)
            return if (ccw) noon - v else noon + v
        }

        fun asrTime(factor: Double, t: Double): Double {
            val s = sun(jd0 + t)
            val a = -deg(atan(1.0 / (factor + tan(rad(abs(lat - s.decl))))))
            return angleTime(a, t, false)
        }

        var fajr = 5.0
        var sunrise = 6.0
        var dhuhr = 12.0
        var asr = 13.0
        var sunset = 18.0
        var isha = 18.0
        repeat(2) {
            fajr = angleTime(method.fajrAngle, fajr / 24.0, true)
            sunrise = angleTime(0.833, sunrise / 24.0, true)
            dhuhr = midDay(dhuhr / 24.0)
            asr = asrTime(if (hanafi) 2.0 else 1.0, asr / 24.0)
            sunset = angleTime(0.833, sunset / 24.0, false)
            isha = angleTime(method.ishaAngle, isha / 24.0, false)
        }

        val shift = offsetHours - lon / 15.0
        val dhuhrT = dhuhr + shift + 1.0 / 60.0
        val maghribT = sunset + shift + 1.0 / 60.0
        val ishaT = if (method.ishaAfterMaghribMin > 0) {
            maghribT + method.ishaAfterMaghribMin / 60.0
        } else {
            isha + shift
        }

        fun z(h: Double): ZonedDateTime =
            date.atStartOfDay(zone).plusSeconds(Math.round(h * 3600.0))

        return DayTimes(
            fajr = z(fajr + shift),
            sunrise = z(sunrise + shift),
            dhuhr = z(dhuhrT),
            asr = z(asr + shift),
            maghrib = z(maghribT),
            isha = z(ishaT)
        )
    }
}
