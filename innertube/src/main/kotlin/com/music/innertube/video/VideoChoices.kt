package com.music.innertube.video

import com.music.innertube.pages.FoundVideo
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** The videos someone picked by hand, by song id, as one line of text. */
object VideoChoices {
    /** The oldest go first. */
    private const val KEEP = 500

    private val json = Json { ignoreUnknownKeys = true }
    private val format = MapSerializer(String.serializer(), FoundVideo.serializer())

    fun read(stored: String?): Map<String, FoundVideo> =
        if (stored.isNullOrEmpty()) emptyMap() else runCatching { json.decodeFromString(format, stored) }.getOrDefault(emptyMap())

    fun with(stored: String?, songId: String, video: FoundVideo): String {
        val all = (read(stored) - songId) + (songId to video)
        return json.encodeToString(format, all.entries.drop((all.size - KEEP).coerceAtLeast(0)).associate { it.toPair() })
    }

    fun without(stored: String?, songId: String): String = json.encodeToString(format, read(stored) - songId)
}
