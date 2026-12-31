package hyro.music.bish4l.playback.mix

/** How far a mix is, from where the old song is: below 0 before it starts, 1 at its end. */
fun MixPlan.placeInOld(songMs: Double): Float = ((songMs - outStartMs) / outLengthMs).toFloat()

/** The same from where the new song is. */
fun MixPlan.placeInNew(songMs: Double): Float = ((songMs - inStartMs) / inLengthMs).toFloat()

/** What the lines of a mix change; a line that stays where it is does nothing. */
fun MixLines.used(): List<MixTool> = MixTool.entries.filter { tool ->
    listOf(true, false).any { old -> does(old, tool) }
}

/** Whether this line of one song does something. */
fun MixLines.does(old: Boolean, tool: MixTool): Boolean {
    val nothing = if (tool == MixTool.FILTER) 0.5f else 1f
    return line(old, tool).points.any { it.second != nothing }
}
