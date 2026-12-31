package com.github.bumblebee202111.doubean.data

// Preserve exact counts for niche titles. Larger samples only need a compact
// indication of scale in the grid; the detail page retains the full count.
internal fun ratingCountText(votes: Int): String {
    if (votes <= 0) return ""
    if (votes < 10_000) return "${votes}人"
    if (votes in 1_000_000 until 99_995_000) return "${(votes + 5_000) / 10_000}万人"
    val useYi = votes >= 99_995_000
    val step = if (useYi) 10_000_000L else 1_000L
    val tenths = (votes + step / 2) / step
    val fraction = tenths % 10
    val decimal = if (fraction == 0L) "" else ".$fraction"
    return "${tenths / 10}$decimal" + if (useYi) "亿人" else "万人"
}
