package com.ineedmypills.zenith.ui.haptic

import com.ineedmypills.zenith.di.AppScope
import me.tatarka.inject.annotations.Inject

@AppScope
public class JvmHapticFeedbackManager
    @Inject
    constructor() : NoOpHapticFeedbackManager()
