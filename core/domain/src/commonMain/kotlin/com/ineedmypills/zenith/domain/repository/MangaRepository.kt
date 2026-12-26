package com.ineedmypills.zenith.domain.repository

import arrow.core.Either
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.Manga

public interface MangaRepository {
    public suspend fun getManga(id: Int): Either<DomainError, Manga>
}
