package com.ineedmypills.zenith.domain.testing

import arrow.core.Either
import arrow.core.right
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.ProviderCatalogIndex
import com.ineedmypills.zenith.domain.repository.ProviderCatalogRepository

public class FakeProviderCatalogRepository : ProviderCatalogRepository {
    public var resultToReturn: Either<DomainError, ProviderCatalogIndex> =
        ProviderCatalogIndex(version = 1, providers = emptyList()).right()
    public val requestedUrls: MutableList<String> = mutableListOf()

    override suspend fun fetchCatalog(indexUrl: String): Either<DomainError, ProviderCatalogIndex> {
        requestedUrls.add(indexUrl)
        return resultToReturn
    }
}
