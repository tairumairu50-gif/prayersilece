package com.rpcil.prayersilence

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class Prefs(context: Context) {
    private val sp =
        context.applicationContext.getSharedPreferences("prayer_silence", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) {
            sp.edit().putBoolean("enabled", v).apply()
        }

    var durationMin: Int
        get() = sp.getInt("duration", 10)
        set(v) {
            sp.edit().putInt("duration", v).apply()
        }

    // Default location: Maiduguri, Borno State
    var lat: Double
        get() = sp.getString("lat", null)?.toDoubleOrNull() ?: 11.8311
        set(v) {
            sp.edit().putString("lat", v.toString()).apply()
        }

    var lon: Double
        get() = sp.getString("lon", null)?.toDoubleOrNull() ?: 13.1510
        set(v) {
            sp.edit().putString("lon", v.toString()).apply()
        }

    var methodIndex: Int
        get() = sp.getInt("method", 0)
        set(v) {
            sp.edit().putInt("method", v).apply()
        }

    var hanafi: Boolean
        get() = sp.getBoolean("hanafi", false)
        set(v) {
            sp.edit().putBoolean("hanafi", v).apply()
        }

    var quietActive: Boolean
        get() = sp.getBoolean("quietActive", false)
        set(v) {
            sp.edit().putBoolean("quietActive", v).apply()
        }

    var savedMode: Int
        get() = sp.getInt("savedMode", 2)
        set(v) {
            sp.edit().putInt("savedMode", v).apply()
        }

    var endAt: Long
        get() = sp.getLong("endAt", 0L)
        set(v) {
            sp.edit().putLong("endAt", v).apply()
        }

    fun prayerOn(i: Int): Boolean = sp.getBoolean("p$i", true)

    fun setPrayerOn(i: Int, v: Boolean) {
        sp.edit().putBoolean("p$i", v).apply()
    }
}

object Prayers {
    val names = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

    fun method(p: Prefs): Method =
        Method.entries[p.methodIndex.coerceIn(0, Method.entries.size - 1)]

    fun timesFor(p: Prefs, date: LocalDate, zone: ZoneId): DayTimes =
        PrayerCalc.compute(date, p.lat, p.lon, zone, method(p), p.hanafi)

    fun list(d: DayTimes): List<ZonedDateTime> = listOf(d.fajr, d.dhuhr, d.asr, d.maghrib, d.isha)

    /** Next prayer after [after] (index into [names], time). */
    fun next(p: Prefs, after: ZonedDateTime, onlyEnabled: Boolean): Pair<Int, ZonedDateTime>? {
        val zone = after.zone
        val today = after.toLocalDate()
        for (offset in 0..2) {
            val times = list(timesFor(p, today.plusDays(offset.toLong()), zone))
            for (i in times.indices) {
                if (onlyEnabled && !p.prayerOn(i)) continue
                if (times[i].isAfter(after)) return Pair(i, times[i])
            }
        }
        return null
    }
}
