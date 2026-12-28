package com.sagar.fluenty.personal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.sagar.fluenty.R
import kotlinx.coroutines.delay

@Composable internal fun SpriteAvatar(level: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val spec = remember(context) {
        runCatching {
            context.assets.open("sprites/avatar.json").bufferedReader().use {
                Gson().fromJson(it, AvatarSpec::class.java).also { value -> require(value.valid()) }
            }
        }.getOrNull()
    }
    val resource = remember(spec) {
        spec?.let { context.resources.getIdentifier(it.image, "drawable", context.packageName) }
            ?.takeIf { it != 0 }
    }
    // Keep both registered portraits decoded across syllables.
    val resting = ImageBitmap.imageResource(resource ?: R.drawable.avatar_default)
    val speaking = if (resource == null) ImageBitmap.imageResource(R.drawable.avatar_matrix_source) else resting
    val bitmap = if (level >= 0.045f) speaking else resting
    var eye by remember { mutableIntStateOf(0) }
    LaunchedEffect(spec, resource) {
        if (spec == null || resource == null) return@LaunchedEffect
        while (true) {
            delay(kotlin.random.Random.nextLong(2800, 5200))
            for (frame in spec.blink) { eye = frame; delay(spec.blinkMs) }
        }
    }
    Canvas(modifier.fillMaxWidth().height(230.dp)) {
        val cell = if (resource != null && spec != null) spec.cell(level, eye) else 0 to 0
        val columns = if (resource != null) spec?.columns ?: 1 else 1
        val rows = if (resource != null) spec?.rows ?: 1 else 1
        val width = bitmap.width / columns
        val height = bitmap.height / rows
        val scale = minOf(size.width / width, size.height / height)
        val target = IntSize((width * scale).toInt(), (height * scale).toInt())
        drawImage(bitmap, srcOffset = IntOffset(cell.first * width, cell.second * height),
            srcSize = IntSize(width, height),
            dstOffset = IntOffset((size.width.toInt() - target.width) / 2, 0), dstSize = target)
    }
}
