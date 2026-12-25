package hyro.music.bish4l.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import hyro.music.bish4l.extensions.toEnum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import kotlin.properties.ReadOnlyProperty

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

private val lastKnownPreferences = ConcurrentHashMap<Preferences.Key<*>, Any>()

operator fun <T> DataStore<Preferences>.get(key: Preferences.Key<T>): T? =
    runBlocking(Dispatchers.IO) {
        val value = try {
            data.first()[key]
        } catch (e: Exception) {
            Timber.w(e, "DataStore read failed for %s, retrying once", key.name)
            try {
                delay(100)
                data.first()[key]
            } catch (e2: Exception) {
                Timber.e(e2, "DataStore retry read failed for %s", key.name)
                null
            }
        }
        if (value != null) {
            lastKnownPreferences[key] = value
            value
        } else {
            @Suppress("UNCHECKED_CAST")
            lastKnownPreferences[key] as? T
        }
    }

fun <T> DataStore<Preferences>.get(
    key: Preferences.Key<T>,
    defaultValue: T,
): T =
    runBlocking(Dispatchers.IO) {
        val value = try {
            data.first()[key]
        } catch (e: Exception) {
            Timber.w(e, "DataStore read failed for %s, retrying once", key.name)
            try {
                delay(100)
                data.first()[key]
            } catch (e2: Exception) {
                Timber.e(e2, "DataStore retry read failed for %s", key.name)
                null
            }
        }
        if (value != null) {
            lastKnownPreferences[key] = value
            value
        } else {
            @Suppress("UNCHECKED_CAST")
            (lastKnownPreferences[key] as? T) ?: defaultValue
        }
    }

fun <T> preference(
    context: Context,
    key: Preferences.Key<T>,
    defaultValue: T,
) = ReadOnlyProperty<Any?, T> { _, _ -> context.dataStore.get(key, defaultValue) }

inline fun <reified T : Enum<T>> enumPreference(
    context: Context,
    key: Preferences.Key<String>,
    defaultValue: T,
) = ReadOnlyProperty<Any?, T> { _, _ -> context.dataStore.get(key)?.toEnum(defaultValue) ?: defaultValue }
