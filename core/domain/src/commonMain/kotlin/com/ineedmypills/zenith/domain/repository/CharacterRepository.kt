package com.ineedmypills.zenith.domain.repository

import arrow.core.Either
import com.ineedmypills.zenith.domain.model.Character
import com.ineedmypills.zenith.domain.model.DomainError

public interface CharacterRepository {
    public suspend fun getCharacter(id: Int): Either<DomainError, Character>
}
