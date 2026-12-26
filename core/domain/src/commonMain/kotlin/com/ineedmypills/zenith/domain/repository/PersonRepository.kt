package com.ineedmypills.zenith.domain.repository

import arrow.core.Either
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.Person

public interface PersonRepository {
    public suspend fun getPerson(id: Int): Either<DomainError, Person>
}
