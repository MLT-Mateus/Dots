package com.sagar.fluenty.personal

/** Published sprites are baked images; values here only select a cell, never deform it. */
internal data class AvatarSpec(
    val schemaVersion: Int,
    val reviewed: Boolean,
    val image: String,
    val columns: Int,
    val rows: Int,
    val mouthAxis: String,
    val blinkMs: Long,
    val blink: List<Int>
) {
    fun valid(): Boolean = schemaVersion == 2 && reviewed &&
        image.matches(Regex("[a-z][a-z0-9_]*")) && columns in 2..32 && rows in 2..32 &&
        mouthAxis in listOf("row", "column") && blinkMs in 15..80 &&
        blink.isNotEmpty() && blink.last() == 0 &&
        blink.all { it in 0 until if (mouthAxis == "row") columns else rows }

    fun cell(level: Float, eye: Int): Pair<Int, Int> {
        val count = if (mouthAxis == "row") rows else columns
        val mouth = if (!level.isFinite() || level <= 0f) 0 else
            (level.coerceAtMost(1f) * (count - 1)).toInt().coerceAtLeast(1)
        return if (mouthAxis == "row") eye to mouth else mouth to eye
    }
}
