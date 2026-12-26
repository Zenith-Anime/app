package com.ineedmypills.zenith.navigation.di

import com.arkivanov.decompose.ComponentContext
import com.ineedmypills.zenith.navigation.DefaultRootComponent

public interface NavigationComponent {
    public val rootComponentFactory: (ComponentContext, onBack: () -> Unit) -> DefaultRootComponent
}
