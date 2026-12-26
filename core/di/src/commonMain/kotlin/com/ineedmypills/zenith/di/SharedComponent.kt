package com.ineedmypills.zenith.di

import coil3.ImageLoader

public interface SharedComponent :
    NetworkComponent,
    DatabaseComponent,
    DataComponent {
    public val imageLoader: ImageLoader
}
