package com.music.innertube.models

import kotlinx.serialization.Serializable

@Serializable
data class PlaylistPanelRenderer(
    val title: String?,
    val titleText: Runs?,
    val shortBylineText: Runs?,
    val contents: List<Content>,
    val isInfinite: Boolean?,
    val numItemsToShow: Int?,
    val playlistId: String?,
    val continuations: List<Continuation>?,
) {
    @Serializable
    data class Content(
        val playlistPanelVideoRenderer: PlaylistPanelVideoRenderer?,
        val automixPreviewVideoRenderer: AutomixPreviewVideoRenderer?,
        val playlistPanelVideoWrapperRenderer: PlaylistPanelVideoWrapperRenderer? = null,
    )

    /** A song and its music video in one row. Only sent to signed-in accounts. */
    @Serializable
    data class PlaylistPanelVideoWrapperRenderer(
        val primaryRenderer: Row? = null,
        val counterpart: List<Counterpart>? = null,
    ) {
        @Serializable
        data class Row(val playlistPanelVideoRenderer: PlaylistPanelVideoRenderer? = null)

        @Serializable
        data class Counterpart(
            val counterpartRenderer: Row? = null,
            val segmentMap: SegmentMap? = null,
        )

        @Serializable
        data class SegmentMap(val segment: List<Segment>? = null)

        @Serializable
        data class Segment(
            val primaryVideoStartTimeMilliseconds: String? = null,
            val counterpartVideoStartTimeMilliseconds: String? = null,
            val durationMilliseconds: String? = null,
        )
    }
}
