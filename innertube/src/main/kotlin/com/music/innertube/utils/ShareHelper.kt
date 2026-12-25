package com.music.innertube.utils

object ShareHelper {
    fun song(id: String?): String = "https://music.youtube.com/watch?v=${id.orEmpty()}"
    fun playlist(id: String?): String = "https://music.youtube.com/playlist?list=${id.orEmpty()}"
    fun channel(id: String?): String = "https://music.youtube.com/channel/${id.orEmpty()}"
    fun artist(id: String?): String = channel(id)
}

