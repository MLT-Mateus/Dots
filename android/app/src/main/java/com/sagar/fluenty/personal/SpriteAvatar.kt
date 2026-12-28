package com.sagar.fluenty.personal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Reusable character layer. New characters can replace the base resource without changing the animation contract. */
@Composable
internal fun SpriteAvatar(speaking: Boolean, modifier: Modifier = Modifier) {
    var blink by remember { mutableStateOf(false) }
    var mouthOpen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3200)
            blink = true
            delay(130)
            blink = false
        }
    }
    LaunchedEffect(speaking) {
        while (speaking) {
            mouthOpen = !mouthOpen
            delay(if (mouthOpen) 140 else 100)
        }
        mouthOpen = false
    }
    Box(modifier.fillMaxWidth().height(230.dp)) {
        Image(painterResource(com.sagar.fluenty.R.drawable.avatar_default), null,
            Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val face = Color(0xFFFFD6CF)
            if (blink) {
                drawRect(face, Offset(w * .405f, h * .405f), Size(w * .075f, h * .018f))
                drawRect(face, Offset(w * .520f, h * .405f), Size(w * .075f, h * .018f))
            }
            drawOval(face, Offset(w * .467f, h * .485f), Size(w * .065f, h * .045f))
            if (mouthOpen) {
                drawOval(Color(0xFF7F263A), Offset(w * .479f, h * .493f), Size(w * .040f, h * .026f))
                drawArc(Color(0xFFFF8A9C), 0f, 180f, false, Offset(w * .483f, h * .493f), Size(w * .032f, h * .015f), style = Stroke(w * .004f))
            } else {
                drawArc(Color(0xFF7F263A), 10f, 160f, false, Offset(w * .478f, h * .493f), Size(w * .044f, h * .018f), style = Stroke(w * .005f))
            }
        }
    }
}
