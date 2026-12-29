@file:OptIn(ExperimentalTextApi::class)

package io.github.jnbp.speedwave.shared

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit

private fun archivo(weight: Int, width: Float) = Font(
    R.font.archivo,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

/** Text of the app. */
val TextFont = FontFamily(archivo(400, 100f), archivo(500, 100f), archivo(600, 100f), archivo(700, 100f))

/** The big numbers: a little wider. */
val NumberFont = FontFamily(archivo(400, 108f), archivo(600, 112f))

fun numberStyle(size: TextUnit, weight: Int = 600) = TextStyle(
    fontFamily = NumberFont,
    fontWeight = FontWeight(weight),
    fontSize = size,
    lineHeight = size,
    // Digits of one width: the number does not jump about while it changes.
    fontFeatureSettings = "tnum",
)
