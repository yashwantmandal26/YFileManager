package com.yfilemanager.app.core.designsystem

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically

internal object MotionTokens {
    const val Feedback = 120
    const val Enter = 200
    const val Exit = 140
    const val Progress = 180
    const val Theme = 240

    fun panelEnter(fromTop: Boolean = false): EnterTransition =
        fadeIn(tween(Enter)) + slideInVertically(tween(Enter)) { height ->
            if (fromTop) -height / 4 else height / 4
        }

    fun panelExit(toTop: Boolean = false): ExitTransition =
        fadeOut(tween(Exit)) + slideOutVertically(tween(Exit)) { height ->
            if (toTop) -height / 4 else height / 4
        }
}
