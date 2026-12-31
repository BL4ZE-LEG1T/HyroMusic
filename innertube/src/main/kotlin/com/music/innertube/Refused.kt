package com.music.innertube

import io.ktor.client.plugins.ResponseException

/** YouTube answered, but doesn't want to: it does that for a while to a connection that asked too much. */
fun Throwable.isRefusedByYouTube(): Boolean = (this as? ResponseException)?.response?.status?.value.let { it == 403 || it == 429 }
