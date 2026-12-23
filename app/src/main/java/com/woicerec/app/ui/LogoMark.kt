package com.woicerec.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.woicerec.app.R

/** El logo en cualquier color. Su lienzo tiene un margen que cada teléfono recorta: se ven 72 de 108. */
@Composable
fun LogoMark(back: Color, string: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size / 4)).background(back),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.logo_monocromo),
            contentDescription = null,
            colorFilter = ColorFilter.tint(string),
            modifier = Modifier.requiredSize(size * 1.5f),
        )
    }
}
