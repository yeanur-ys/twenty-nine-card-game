package com.cardtable.twentynine.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object TableColors {
    val Wood = Color(0xFF2A170B)
    val WoodLight = Color(0xFF4A2A14)
    val Felt = Color(0xFF0D5C3D)
    val FeltDark = Color(0xFF073A28)
    val FeltLight = Color(0xFF1A8457)
    val Gold = Color(0xFFE2B84F)
    val GoldDark = Color(0xFFA9822C)
    val Cream = Color(0xFFFBF6E9)
    val CardRed = Color(0xFFC62828)
    val CardBlack = Color(0xFF1B1B1B)
    val CardBack = Color(0xFF7A1424)
    val CardBackInner = Color(0xFF5C0F1B)
    val Panel = Color(0xEB0A1E16)
    val Text = Color(0xFFF5EFE0)
    val Muted = Color(0xFFB9C8BF)
    val Us = Color(0xFF4FC3F7)
    val Them = Color(0xFFFF8A65)
    val Success = Color(0xFF66BB6A)
    val Danger = Color(0xFFEF5350)

    val Seats = listOf(Color(0xFF1E88E5), Color(0xFF8E24AA), Color(0xFF00897B), Color(0xFFF4511E))

    val FeltBrush = Brush.radialGradient(listOf(FeltLight, Felt, FeltDark))
}
