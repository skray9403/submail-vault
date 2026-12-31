package com.submail.vault.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

object SubMailMotion {
    fun navIndicatorSpring() = spring<Float>(dampingRatio = 0.85f, stiffness = 420f)
    fun readerTransformSpring() = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 360f)
    fun swipeActionSpring() = spring<Float>(dampingRatio = 0.72f, stiffness = 500f)
    fun vaultUnlockTween() = tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)
    fun sheetSpring() = spring<Float>(dampingRatio = 0.90f, stiffness = 380f)
}
