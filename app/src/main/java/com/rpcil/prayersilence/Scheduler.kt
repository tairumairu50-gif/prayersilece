package com.rpcil.prayersilence

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import java.time.ZonedDateTime

object Ringer {
    /** Switch to vibrate, remembering the previous mode. Only acts if the phone is on normal ringing. */
    fun startQuiet(ctx: Context) {
        val p = Prefs(ctx)
        if (p.quietActive) return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val current = am.ringerMode
        if (current != AudioManager.RINGER_MODE_NORMAL) return
        try {
            am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
            p.savedMode = current
            p.quietActive = true
        } catch (e: SecurityException) {
            // Do Not Disturb access not granted
        }
    }

    /** Put the ringer back, unless the user already changed it themselves. */
    fun restore(ctx: Context) {
        val p = Prefs(ctx)
        if (!p.quietActive) return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            if (am.ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
                am.ringerMode = p.savedMode
            }
        } catch (e: SecurityException) {
        }
        p.quietActive = false
    }
}

object Scheduler {
    const val ACTION_START = "com.rpcil.prayersilence.START"
    const val ACTION_END = "com.rpcil.prayersilence.END"
    private const val RC_START = 1
    private const val RC_END = 2

    private fun pending(ctx: Context, rc: Int, action: String): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            ctx, rc, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setAlarm(ctx: Context, rc: Int, action: String, at: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(ctx, rc, action)
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancel(ctx: Context, rc: Int, action: String) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(ctx, rc, action))
    }

    /** Set the alarm for the next enabled prayer. */
    fun scheduleNext(ctx: Context) {
        val p = Prefs(ctx)
        if (!p.enabled) {
            cancel(ctx, RC_START, ACTION_START)
            return
        }
        val after = ZonedDateTime.now().plusSeconds(5)
        val next = Prayers.next(p, after, true)
        if (next == null) {
            cancel(ctx, RC_START, ACTION_START)
            return
        }
        setAlarm(ctx, RC_START, ACTION_START, next.second.toInstant().toEpochMilli())
    }

    fun startQuiet(ctx: Context, minutes: Int) {
        val p = Prefs(ctx)
        Ringer.startQuiet(ctx)
        if (!p.quietActive) return
        val end = maxOf(p.endAt, System.currentTimeMillis() + minutes * 60_000L)
        p.endAt = end
        setAlarm(ctx, RC_END, ACTION_END, end)
    }

    fun endQuiet(ctx: Context) {
        Ringer.restore(ctx)
        Prefs(ctx).endAt = 0L
        cancel(ctx, RC_END, ACTION_END)
    }

    /** After reboot, app update or time change. */
    fun recover(ctx: Context) {
        val p = Prefs(ctx)
        val now = System.currentTimeMillis()
        if (p.endAt > now) {
            setAlarm(ctx, RC_END, ACTION_END, p.endAt)
        } else if (p.quietActive || p.endAt != 0L) {
            endQuiet(ctx)
        }
        scheduleNext(ctx)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Scheduler.ACTION_START -> {
                val p = Prefs(context)
                if (p.enabled) Scheduler.startQuiet(context, p.durationMin)
                Scheduler.scheduleNext(context)
            }
            Scheduler.ACTION_END -> Scheduler.endQuiet(context)
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> Scheduler.recover(context)
        }
    }
}
