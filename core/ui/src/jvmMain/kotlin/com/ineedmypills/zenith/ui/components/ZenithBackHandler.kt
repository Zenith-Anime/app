package com.ineedmypills.zenith.ui.components

import androidx.compose.runtime.Composable

@Composable
public actual fun ZenithBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    // Desktop JVM does not have system touch back events
}

@Composable
public actual fun rememberZenithPredictiveBackState(
    enabled: Boolean,
    onBackComplete: () -> Unit,
): PredictiveBackState = PredictiveBackState()
