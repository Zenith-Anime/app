package com.ineedmypills.zenith.feature.onboarding.store

import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.AuthRepository
import com.ineedmypills.zenith.domain.repository.DriveSyncRepository
import com.ineedmypills.zenith.domain.repository.ExtensionRepoRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class OnboardingStoreExecutor(
    private val themeManager: ThemeSettingsDelegate,
    private val playerSettingsManager: PlayerSettingsRepository,
    private val authRepository: AuthRepository,
    private val driveSyncRepository: DriveSyncRepository,
    private val extensionRepoRepository: ExtensionRepoRepository,
    private val appDispatchers: AppDispatchers,
) : CoroutineExecutor<OnboardingStore.Intent, Unit, OnboardingStore.State, OnboardingStoreMessage, OnboardingStore.Label>(
        mainContext = appDispatchers.main,
    ) {
    override fun executeIntent(intent: OnboardingStore.Intent) {
        when (intent) {
            is OnboardingStore.Intent.SetStep -> dispatch(OnboardingStoreMessage.SetStep(intent.step))

            OnboardingStore.Intent.NextStep -> stepBy(1)

            OnboardingStore.Intent.PreviousStep -> stepBy(-1)

            is OnboardingStore.Intent.SetLegalAccepted -> dispatch(OnboardingStoreMessage.SetLegalAccepted(intent.accepted))

            is OnboardingStore.Intent.SetThemeMode -> applySetting({
                themeManager.setThemeMode(intent.mode)
            }, OnboardingStoreMessage.SetThemeMode(intent.mode))

            is OnboardingStore.Intent.SetAmoledMode -> applySetting({
                themeManager.setAmoledMode(intent.enabled)
            }, OnboardingStoreMessage.SetAmoledMode(intent.enabled))

            is OnboardingStore.Intent.SetDarkModeConfig -> applySetting({
                themeManager.setDarkModeConfig(intent.config)
            }, OnboardingStoreMessage.SetDarkModeConfig(intent.config))

            is OnboardingStore.Intent.SetImmersiveMode -> applySetting({
                themeManager.setImmersiveModeEnabled(intent.enabled)
            }, OnboardingStoreMessage.SetImmersiveMode(intent.enabled))

            is OnboardingStore.Intent.SetDecoderType -> setDecoderType(intent.type)

            is OnboardingStore.Intent.SetUseGpuNext -> applySetting({
                playerSettingsManager.setUseGpuNext(intent.enabled)
            }, OnboardingStoreMessage.SetUseGpuNext(intent.enabled))

            is OnboardingStore.Intent.SetUseVulkan -> applySetting({
                playerSettingsManager.setUseVulkan(intent.enabled)
            }, OnboardingStoreMessage.SetUseVulkan(intent.enabled))

            is OnboardingStore.Intent.SetAnime4kType -> applySetting({
                playerSettingsManager.setAnime4kType(intent.type)
            }, OnboardingStoreMessage.SetAnime4kType(intent.type))

            is OnboardingStore.Intent.SetDebandingEnabled -> applySetting({
                playerSettingsManager.setDebandingEnabled(intent.enabled)
            }, OnboardingStoreMessage.SetDebandingEnabled(intent.enabled))

            is OnboardingStore.Intent.SetCasSharpenEnabled -> applySetting({
                playerSettingsManager.setCasSharpenEnabled(intent.enabled)
            }, OnboardingStoreMessage.SetCasSharpenEnabled(intent.enabled))

            is OnboardingStore.Intent.SetVolumeNormalization -> applySetting({
                playerSettingsManager.setVolumeNormalization(intent.enabled)
            }, OnboardingStoreMessage.SetVolumeNormalization(intent.enabled))

            is OnboardingStore.Intent.SetAutoSkipOpening -> applySetting({
                playerSettingsManager.setSkipOpeningEnabled(intent.enabled)
            }, OnboardingStoreMessage.SetAutoSkipOpening(intent.enabled))

            is OnboardingStore.Intent.SetSkipStep -> applySetting({
                playerSettingsManager.setSkipStep(intent.step)
            }, OnboardingStoreMessage.SetSkipStep(intent.step))

            is OnboardingStore.Intent.SetSeekStep -> applySetting({
                playerSettingsManager.setSeekStep(intent.step)
            }, OnboardingStoreMessage.SetSeekStep(intent.step))

            is OnboardingStore.Intent.HandleGoogleAuth -> handleGoogleAuth(intent.responseUrl)

            is OnboardingStore.Intent.SetRepoUrl -> dispatch(OnboardingStoreMessage.SetRepoUrl(intent.url))

            OnboardingStore.Intent.FinishOnboarding -> finishOnboarding()
        }
    }

    private fun stepBy(delta: Int) {
        val current = state()
        val next = current.step + delta
        if (next in 1..current.totalSteps) {
            dispatch(OnboardingStoreMessage.SetStep(next))
        }
    }

    private fun applySetting(
        persist: () -> Unit,
        message: OnboardingStoreMessage,
    ) {
        persist()
        dispatch(message)
    }

    private fun setDecoderType(type: String) {
        val normalized = normalizeOnboardingDecoderType(type)
        playerSettingsManager.setDecoderType(normalized)
        dispatch(OnboardingStoreMessage.SetDecoderType(normalized))
    }

    private fun finishOnboarding() {
        val state = state()
        playerSettingsManager.setFirstLaunch(false)
        themeManager.setOnboarded(true)
        scope.launch {
            if (state.repoUrl.isNotBlank()) {
                withContext(appDispatchers.io) {
                    extensionRepoRepository.addRepository(state.repoUrl.trim())
                }
            }
            val isGoogleLoggedIn = withContext(appDispatchers.io) { authRepository.isGoogleLoggedIn() }
            if (isGoogleLoggedIn) {
                syncDriveBundle()
            }
            publish(OnboardingStore.Label.NavigateToHome)
        }
    }

    private fun handleGoogleAuth(responseUrl: String?) {
        scope.launch {
            if (responseUrl == null) {
                publish(OnboardingStore.Label.ShowMessage("Ошибка авторизации"))
                return@launch
            }
            dispatch(OnboardingStoreMessage.SetLoading(true, "Авторизация в Google Drive..."))
            val success =
                withContext(appDispatchers.io) {
                    driveSyncRepository.handleAuthorizationResponse(responseUrl)
                }
            if (success) {
                restoreRemoteBackup()
            } else {
                publish(OnboardingStore.Label.ShowMessage("Ошибка авторизации Google Drive"))
            }
            dispatch(OnboardingStoreMessage.SetLoading(false))
        }
    }

    private suspend fun restoreRemoteBackup() {
        dispatch(OnboardingStoreMessage.SetLoading(true, "Поиск резервной копии..."))
        val remoteBundle = withContext(appDispatchers.io) { driveSyncRepository.getRemoteBundle() }
        if (remoteBundle != null) {
            dispatch(OnboardingStoreMessage.SetLoading(true, "Восстановление данных..."))
            syncAndCompleteOnboarding()
            return
        }
        val settings = withContext(appDispatchers.io) { driveSyncRepository.getRemoteSettings() }
        if (settings != null) {
            dispatch(OnboardingStoreMessage.SetLoading(true, "Восстановление настроек..."))
            playerSettingsManager.updateFromDto(settings)
            syncAndCompleteOnboarding()
        } else {
            publish(OnboardingStore.Label.ShowMessage("Резервная копия не найдена. Продолжение настройки..."))
            dispatch(OnboardingStoreMessage.SetStep(state().step + 1))
        }
    }

    private suspend fun syncAndCompleteOnboarding() {
        syncDriveBundle()
        playerSettingsManager.setFirstLaunch(false)
        themeManager.setOnboarded(true)
        publish(OnboardingStore.Label.NavigateToHome)
    }

    private suspend fun syncDriveBundle() {
        val syncResult = withContext(appDispatchers.io) { driveSyncRepository.syncBundle() }
        if (syncResult is arrow.core.Either.Left) {
            publish(OnboardingStore.Label.ShowMessage(syncResult.value.message))
        }
    }
}
