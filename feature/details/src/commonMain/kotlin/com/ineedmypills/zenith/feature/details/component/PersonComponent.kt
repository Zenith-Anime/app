package com.ineedmypills.zenith.feature.details.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.ineedmypills.zenith.domain.model.AnimeId
import com.ineedmypills.zenith.domain.model.CharacterId
import com.ineedmypills.zenith.domain.model.MangaId
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.feature.details.store.PersonStore
import com.ineedmypills.zenith.feature.details.store.PersonStoreFactory
import com.ineedmypills.zenith.ui.decompose.asValue
import me.tatarka.inject.annotations.Assisted
import me.tatarka.inject.annotations.Inject

public interface PersonComponent {
    public val models: Value<PersonStore.State>

    public fun onOutput(output: Output)

    public fun onRefresh()

    public sealed interface Output {
        public data object NavigateBack : Output

        public data class NavigateToAnime(val animeId: AnimeId) : Output

        public data class NavigateToCharacter(val characterId: CharacterId) : Output

        public data class NavigateToManga(val mangaId: MangaId) : Output

        public data class OpenExternalUrl(val url: String) : Output
    }
}

public class DefaultPersonComponent
    @Inject
    constructor(
        @Assisted componentContext: ComponentContext,
        @Assisted private val personId: Int,
        @Assisted private val onOutput: (PersonComponent.Output) -> Unit,
        storeFactory: PersonStoreFactory,
        private val appDispatchers: AppDispatchers,
    ) : PersonComponent,
        ComponentContext by componentContext {
        private val store = instanceKeeper.getStore { storeFactory.create(personId) }
        override val models: Value<PersonStore.State> = asValue(store, appDispatchers.main)

        override fun onOutput(output: PersonComponent.Output) {
            onOutput.invoke(output)
        }

        override fun onRefresh() {
            store.accept(PersonStore.Intent.Refresh)
        }
    }
