package com.ineedmypills.zenith.feature.details.store

import com.arkivanov.mvikotlin.core.store.Store
import com.ineedmypills.zenith.domain.model.Person

public interface PersonStore : Store<PersonStore.Intent, PersonStore.State, PersonStore.Label> {
    public sealed interface Intent {
        public data object Refresh : Intent
    }

    public data class State(val person: Person? = null, val isLoading: Boolean = false, val error: String? = null,)

    public sealed interface Label
}
