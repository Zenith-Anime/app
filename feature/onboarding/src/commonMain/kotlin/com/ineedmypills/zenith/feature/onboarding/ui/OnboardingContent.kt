package com.ineedmypills.zenith.feature.onboarding.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.ineedmypills.zenith.feature.onboarding.component.OnboardingComponent
import com.ineedmypills.zenith.feature.onboarding.store.OnboardingStore
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.components.rememberZenithPredictiveBackState
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.preview.PreviewFormFactors
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.ZenithTheme
import com.ineedmypills.zenith.ui.theme.zenithExpressivePress
import com.ineedmypills.zenith.ui.theme.zenithMotion
import com.ineedmypills.zenith.ui.theme.zenithShapes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.onboarding_back
import zenith.core.ui.generated.resources.onboarding_next
import zenith.core.ui.generated.resources.onboarding_step_appearance_label
import zenith.core.ui.generated.resources.onboarding_step_counter_format
import zenith.core.ui.generated.resources.onboarding_step_player_label
import zenith.core.ui.generated.resources.onboarding_step_sources_label
import zenith.core.ui.generated.resources.onboarding_step_welcome_label

@Composable
public fun OnboardingContent(
    component: OnboardingComponent,
    onNavigateToHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by component.models.subscribeAsState()
    val currentOnNavigateToHome by rememberUpdatedState(onNavigateToHome)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        component.labels.collect { label ->
            when (label) {
                OnboardingStore.Label.NavigateToHome -> currentOnNavigateToHome()
                is OnboardingStore.Label.ShowMessage -> snackbarHostState.showSnackbar(label.message)
            }
        }
    }

    val motionScheme = MaterialTheme.zenithMotion
    val isLowPerf = LocalIsLowPerf.current
    val reduceMotion = isLowPerf || motionScheme.isReducedMotion
    val effectsFadeSpec = if (reduceMotion) snap() else motionScheme.slowEffects<Float>()
    val spatialOffsetSpec = if (reduceMotion) snap() else motionScheme.screenTransitionSpatial<IntOffset>()
    val horizontalMargin = LocalZenithWidthSizeClass.current.horizontalMargin

    val predictiveBack =
        rememberZenithPredictiveBackState(
            enabled = state.step > 1 && !state.isLoading,
            onBackComplete = { component.onIntent(OnboardingStore.Intent.PreviousStep) },
        )

    ZenithScaffold(
        modifier = modifier,
        topBar = {
            OnboardingStepHeader(
                step = state.step,
                totalSteps = state.totalSteps,
                reduceMotion = reduceMotion,
                horizontalMargin = horizontalMargin,
            )
        },
        bottomBar = {
            OnboardingBottomBar(
                visible = state.step in 2 until state.totalSteps,
                snackbarHostState = snackbarHostState,
                horizontalMargin = horizontalMargin,
                reduceMotion = reduceMotion,
                onBack = { component.onIntent(OnboardingStore.Intent.PreviousStep) },
                onNext = { component.onIntent(OnboardingStore.Intent.NextStep) },
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        AnimatedContent(
            targetState = state.step,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(effectsFadeSpec) togetherWith fadeOut(effectsFadeSpec)
                } else if (targetState > initialState) {
                    (
                        fadeIn(effectsFadeSpec) +
                            slideInHorizontally(spatialOffsetSpec) { it / 4 }
                    ).togetherWith(
                        fadeOut(effectsFadeSpec) +
                            slideOutHorizontally(spatialOffsetSpec) { -it / 4 },
                    )
                } else {
                    (
                        fadeIn(effectsFadeSpec) +
                            slideInHorizontally(spatialOffsetSpec) { -it / 4 }
                    ).togetherWith(
                        fadeOut(effectsFadeSpec) +
                            slideOutHorizontally(spatialOffsetSpec) { it / 4 },
                    )
                }
            },
            label = "OnboardingStep",
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .graphicsLayer {
                        if (predictiveBack.isInProgress && !reduceMotion) {
                            val p = predictiveBack.progress
                            val scale = 1f - (0.06f * p)
                            val direction = if (predictiveBack.swipeEdge == 1) -1f else 1f
                            scaleX = scale
                            scaleY = scale
                            translationX = direction * size.width * 0.08f * p
                            alpha = 1f - (0.12f * p)
                        }
                    },
        ) { currentStep ->
            OnboardingStepContainer(
                currentStep = currentStep,
                state = state,
                component = component,
                horizontalMargin = horizontalMargin,
            )
        }

        OnboardingLoadingOverlay(
            visible = state.isLoading,
            loadingText = state.loadingText,
            contentPadding = padding,
            horizontalMargin = horizontalMargin,
            reduceMotion = reduceMotion,
        )
    }
}

@Composable
private fun OnboardingBottomBar(
    visible: Boolean,
    snackbarHostState: SnackbarHostState,
    horizontalMargin: Dp,
    reduceMotion: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val motionScheme = MaterialTheme.zenithMotion
    val fastEffectsSpec = if (reduceMotion) snap() else motionScheme.fastEffects<Float>()
    val spatialSizeSpec = if (reduceMotion) snap() else motionScheme.defaultSpatial<IntSize>()

    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        SnackbarHost(hostState = snackbarHostState)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(fastEffectsSpec) + expandVertically(spatialSizeSpec),
            exit = fadeOut(fastEffectsSpec) + shrinkVertically(spatialSizeSpec),
        ) {
            OnboardingBottomBarSurface(
                horizontalMargin = horizontalMargin,
                onBack = onBack,
                onNext = onNext,
            )
        }
    }
}

@Composable
private fun OnboardingBottomBarSurface(
    horizontalMargin: Dp,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                OnboardingBottomBarActions(
                    horizontalMargin = horizontalMargin,
                    onBack = onBack,
                    onNext = onNext,
                )
            }
        }
    }
}

@Composable
private fun OnboardingBottomBarActions(
    horizontalMargin: Dp,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val backInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }
    val buttonShape = CircleShape

    Row(
        modifier =
            Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = horizontalMargin, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FilledTonalButton(
            onClick = onBack,
            interactionSource = backInteraction,
            shape = buttonShape,
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .zenithExpressivePress(backInteraction)
                    .zenithPointerHand()
                    .zenithFocusRing(
                        shape = buttonShape,
                        interactionSource = backInteraction,
                        focusable = false,
                    ),
        ) {
            Text(
                text = stringResource(Res.string.onboarding_back),
                style = LocalEmphasizedTypography.current.labelLarge,
            )
        }

        Button(
            onClick = onNext,
            interactionSource = nextInteraction,
            shape = buttonShape,
            modifier =
                Modifier
                    .weight(2f)
                    .heightIn(min = 52.dp)
                    .zenithExpressivePress(nextInteraction)
                    .zenithPointerHand()
                    .zenithFocusRing(
                        shape = buttonShape,
                        interactionSource = nextInteraction,
                        focusable = false,
                    ),
        ) {
            Text(
                text = stringResource(Res.string.onboarding_next),
                style = LocalEmphasizedTypography.current.labelLarge,
            )
        }
    }
}

@Composable
private fun OnboardingStepContainer(
    currentStep: Int,
    state: OnboardingStore.State,
    component: OnboardingComponent,
    horizontalMargin: Dp,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(horizontal = horizontalMargin, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (currentStep) {
                1 -> {
                    val uriHandler = LocalUriHandler.current
                    WelcomeStep(
                        isAccepted = state.isLegalAccepted,
                        onAcceptedChange = { component.onIntent(OnboardingStore.Intent.SetLegalAccepted(it)) },
                        onGoogleSignIn = {
                            val authUrl = component.getGoogleAuthUrl()
                            if (!authUrl.isNullOrBlank()) {
                                uriHandler.openUri(authUrl)
                            }
                        },
                        onContinueLocally = { component.onIntent(OnboardingStore.Intent.NextStep) },
                    )
                }

                2 ->
                    AppearanceStep(
                        currentMode = state.themeMode,
                        isAmoled = state.isAmoledMode,
                        currentDarkConfig = state.darkModeConfig,
                        isImmersiveMode = state.isImmersiveMode,
                        onThemeModeChange = { component.onIntent(OnboardingStore.Intent.SetThemeMode(it)) },
                        onDarkModeConfigChange = {
                            component.onIntent(OnboardingStore.Intent.SetDarkModeConfig(it))
                        },
                        onAmoledModeChange = { component.onIntent(OnboardingStore.Intent.SetAmoledMode(it)) },
                        onImmersiveModeChange = {
                            component.onIntent(OnboardingStore.Intent.SetImmersiveMode(it))
                        },
                    )

                3 ->
                    PlayerStep(
                        decoderType = state.decoderType,
                        anime4kType = state.anime4kType,
                        debandingEnabled = state.debandingEnabled,
                        casSharpenEnabled = state.casSharpenEnabled,
                        volumeNormalization = state.volumeNormalization,
                        isAutoSkipOpening = state.isAutoSkipOpening,
                        skipStep = state.skipStep,
                        seekStep = state.seekStep,
                        onDecoderTypeChange = { component.onIntent(OnboardingStore.Intent.SetDecoderType(it)) },
                        onAnime4kTypeChange = { component.onIntent(OnboardingStore.Intent.SetAnime4kType(it)) },
                        onDebandingEnabledChange = {
                            component.onIntent(OnboardingStore.Intent.SetDebandingEnabled(it))
                        },
                        onCasSharpenEnabledChange = {
                            component.onIntent(OnboardingStore.Intent.SetCasSharpenEnabled(it))
                        },
                        onVolumeNormalizationChange = {
                            component.onIntent(OnboardingStore.Intent.SetVolumeNormalization(it))
                        },
                        onAutoSkipOpeningChange = {
                            component.onIntent(OnboardingStore.Intent.SetAutoSkipOpening(it))
                        },
                        onSkipStepChange = { component.onIntent(OnboardingStore.Intent.SetSkipStep(it)) },
                        onSeekStepChange = { component.onIntent(OnboardingStore.Intent.SetSeekStep(it)) },
                        useGpuNext = state.useGpuNext,
                        useVulkan = state.useVulkan,
                        onUseGpuNextChange = { component.onIntent(OnboardingStore.Intent.SetUseGpuNext(it)) },
                        onUseVulkanChange = { component.onIntent(OnboardingStore.Intent.SetUseVulkan(it)) },
                    )

                4 ->
                    ProviderStep(
                        repoUrl = state.repoUrl,
                        onRepoUrlChange = { component.onIntent(OnboardingStore.Intent.SetRepoUrl(it)) },
                        onFinish = { component.onIntent(OnboardingStore.Intent.FinishOnboarding) },
                        onSkip = {
                            component.onIntent(OnboardingStore.Intent.SetRepoUrl(""))
                            component.onIntent(OnboardingStore.Intent.FinishOnboarding)
                        },
                        onBack = { component.onIntent(OnboardingStore.Intent.PreviousStep) },
                    )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun OnboardingLoadingOverlay(
    visible: Boolean,
    loadingText: String,
    contentPadding: PaddingValues,
    horizontalMargin: Dp,
    reduceMotion: Boolean,
) {
    val motionScheme = MaterialTheme.zenithMotion
    val fastEffectsSpec = if (reduceMotion) snap() else motionScheme.fastEffects<Float>()
    val fastSpatialFloatSpec = if (reduceMotion) snap() else motionScheme.fastSpatial<Float>()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(fastEffectsSpec),
        exit = fadeOut(fastEffectsSpec),
    ) {
        val blockInteraction = remember { MutableInteractionSource() }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = blockInteraction,
                        indication = null,
                        onClick = {},
                    ).padding(contentPadding),
            contentAlignment = Alignment.Center,
        ) {
            OnboardingLoadingCard(
                loadingText = loadingText,
                modifier =
                    Modifier
                        .animateEnterExit(
                            enter = scaleIn(fastSpatialFloatSpec, initialScale = 0.94f),
                            exit = scaleOut(fastSpatialFloatSpec, targetScale = 0.94f),
                        ).widthIn(max = 320.dp)
                        .padding(horizontal = horizontalMargin),
            )
        }
    }
}

@Composable
private fun OnboardingLoadingCard(
    loadingText: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.zenithShapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            if (loadingText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = loadingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun OnboardingStepHeader(
    step: Int,
    totalSteps: Int,
    reduceMotion: Boolean,
    horizontalMargin: Dp,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(horizontal = horizontalMargin, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OnboardingStepHeaderLabels(
                step = step,
                totalSteps = totalSteps,
                reduceMotion = reduceMotion,
            )
            OnboardingStepProgressBar(
                step = step,
                totalSteps = totalSteps,
                reduceMotion = reduceMotion,
            )
        }
    }
}

@Composable
private fun OnboardingStepHeaderLabels(
    step: Int,
    totalSteps: Int,
    reduceMotion: Boolean,
) {
    val motion = MaterialTheme.zenithMotion
    val labelFadeSpec = if (reduceMotion) snap() else motion.fastEffects<Float>()
    val labelSlideSpec = if (reduceMotion) snap() else motion.fastSpatial<IntOffset>()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(labelFadeSpec) togetherWith fadeOut(labelFadeSpec)
                } else {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(labelFadeSpec) + slideInVertically(labelSlideSpec) { dir * it / 2 })
                        .togetherWith(fadeOut(labelFadeSpec) + slideOutVertically(labelSlideSpec) { -dir * it / 2 })
                }
            },
            label = "OnboardingStepTitle",
        ) { targetStep ->
            val label =
                when (targetStep) {
                    1 -> stringResource(Res.string.onboarding_step_welcome_label)
                    2 -> stringResource(Res.string.onboarding_step_appearance_label)
                    3 -> stringResource(Res.string.onboarding_step_player_label)
                    else -> stringResource(Res.string.onboarding_step_sources_label)
                }
            Text(
                text = label,
                style = LocalEmphasizedTypography.current.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(labelFadeSpec) togetherWith fadeOut(labelFadeSpec)
                } else {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(labelFadeSpec) + slideInVertically(labelSlideSpec) { dir * it / 2 })
                        .togetherWith(fadeOut(labelFadeSpec) + slideOutVertically(labelSlideSpec) { -dir * it / 2 })
                }
            },
            label = "OnboardingStepCounter",
        ) { targetStep ->
            Text(
                text = stringResource(Res.string.onboarding_step_counter_format, targetStep, totalSteps),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OnboardingStepProgressBar(
    step: Int,
    totalSteps: Int,
    reduceMotion: Boolean,
) {
    val motion = MaterialTheme.zenithMotion
    val colorSpec = if (reduceMotion) snap() else motion.fastEffects<Color>()
    val fillSpec = if (reduceMotion) snap() else motion.defaultSpatial<Float>()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (index in 1..totalSteps) {
            val isCompleted = index < step
            val isActive = index == step
            val fillFraction by animateFloatAsState(
                targetValue = if (isCompleted || isActive) 1f else 0f,
                animationSpec = fillSpec,
                label = "OnboardingStepSegmentFill$index",
            )
            val segmentColor by animateColorAsState(
                targetValue =
                    if (isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    },
                animationSpec = colorSpec,
                label = "OnboardingStepSegmentColor$index",
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(fillFraction.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(segmentColor),
                )
            }
        }
    }
}

@PreviewFormFactors
@Composable
private fun OnboardingContentPreview() {
    val previewComponent =
        remember {
            object : OnboardingComponent {
                override val models: Value<OnboardingStore.State> = MutableValue(OnboardingStore.State())
                override val labels: Flow<OnboardingStore.Label> = emptyFlow()

                override fun onIntent(intent: OnboardingStore.Intent) {}

                override fun getGoogleAuthUrl(): String? = null
            }
        }
    ZenithTheme {
        OnboardingContent(
            component = previewComponent,
            onNavigateToHome = {},
        )
    }
}
