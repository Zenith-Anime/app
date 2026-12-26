package com.ineedmypills.zenith.domain.usecase.anime

import com.ineedmypills.zenith.domain.model.AnimeUpdateEvent

public interface CheckAnimeUpdatesUseCase {
    public suspend operator fun invoke(): List<AnimeUpdateEvent>
}
