

package hyro.music.bish4l.constants

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

fun todayStartTimeMillis(today: LocalDate = LocalDate.now(ZoneId.systemDefault())): Long =
    today
        .atStartOfDay()
        .toInstant(ZoneOffset.UTC)
        .toEpochMilli()

fun localDateFlow(context: Context): Flow<LocalDate> =
    callbackFlow {
        val currentLocalDate = { LocalDate.now(ZoneId.systemDefault()) }
        trySend(currentLocalDate())

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(currentLocalDate())
            }
        }
        try {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        } catch (_: Exception) {
        }

        val ticker = launch {
            while (isActive) {
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                trySend(today)
                val now = ZonedDateTime.now(zone)
                val nextMidnight = today.plusDays(1).atStartOfDay(zone)
                val delayMs = Duration.between(now, nextMidnight).toMillis().coerceIn(1_000L, 60_000L)
                delay(delayMs)
            }
        }

        awaitClose {
            ticker.cancel()
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }.distinctUntilChanged()
