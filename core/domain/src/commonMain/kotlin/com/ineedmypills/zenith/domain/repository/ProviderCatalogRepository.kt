package com.ineedmypills.zenith.domain.repository

import arrow.core.Either
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.ProviderCatalogIndex

public interface ProviderCatalogRepository {
    public suspend fun fetchCatalog(indexUrl: String): Either<DomainError, ProviderCatalogIndex>
}
