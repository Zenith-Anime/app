package com.ineedmypills.zenith.feature.settings.ui.categories

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.feature.settings.component.SettingsComponent
import com.ineedmypills.zenith.feature.settings.store.SettingsStore
import com.ineedmypills.zenith.feature.settings.ui.LocalSettingsShowBack
import com.ineedmypills.zenith.feature.settings.ui.categories.providers.InstalledProvidersView
import com.ineedmypills.zenith.feature.settings.ui.categories.providers.ProviderStoreView
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.components.ZenithTooltip
import com.ineedmypills.zenith.ui.components.rememberZenithPredictiveBackState
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.theme.LocalBlurSettings
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.LocalHazeState
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.zenithMotion
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.material3.Material3
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.back_content_description
import zenith.core.ui.generated.resources.providers_installed_title
import zenith.core.ui.generated.resources.providers_open_store
import zenith.core.ui.generated.resources.store_title

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun ProvidersCategory(
    component: SettingsComponent,
    onNavigateToProviderSettings: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    state: SettingsStore.State = component.models.value,
    onIntent: (SettingsStore.Intent) -> Unit = component::onIntent,
) {
    var isStoreMode by rememberSaveable { mutableStateOf(false) }

    val predictiveBack =
        rememberZenithPredictiveBackState(
            enabled = isStoreMode,
            onBackComplete = { isStoreMode = false },
        )

    val hazeState = LocalHazeState.current
    val blurSettings = LocalBlurSettings.current
    val isBlurEnabled = blurSettings.panels
    val showBack = LocalSettingsShowBack.current
    val isHazeApplied = isBlurEnabled && hazeState != null && showBack

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val motion = MaterialTheme.zenithMotion
    val reduceMotion = LocalIsLowPerf.current || motion.isReducedMotion
    val isScrolled = scrollBehavior.state.overlappedFraction > 0.01f
    val containerColor by animateColorAsState(
        targetValue = if (isScrolled) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.background
        },
        animationSpec = motion.fastEffects(),
        label = "providers_bar_container",
    )

    ZenithScaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ProvidersTopBar(
                isStoreMode = isStoreMode,
                showBack = showBack,
                isHazeApplied = isHazeApplied,
                hazeState = hazeState,
                containerColor = containerColor,
                scrollBehavior = scrollBehavior,
                onBackClick = {
                    if (isStoreMode) {
                        isStoreMode = false
                    } else {
                        onBack()
                    }
                },
                onOpenStoreClick = { isStoreMode = true },
            )
        },
    ) { padding ->
        AnimatedContent(
            targetState = isStoreMode,
            transitionSpec = {
                val direction = if (targetState) 1 else -1
                if (reduceMotion) {
                    fadeIn(animationSpec = motion.defaultEffects()) togetherWith
                        fadeOut(animationSpec = motion.defaultEffects())
                } else {
                    (
                        slideInHorizontally(animationSpec = motion.screenTransitionSpatial()) { direction * (it / 8) } +
                            fadeIn(animationSpec = motion.slowEffects())
                    ) togetherWith
                        (
                            slideOutHorizontally(animationSpec = motion.screenTransitionSpatial()) {
                                -direction * (it / 8)
                            } +
                                fadeOut(animationSpec = motion.slowEffects())
                        )
                }
            },
            modifier = Modifier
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
            label = "providers_view_transition",
        ) { inStore ->
            if (inStore) {
                ProviderStoreView(
                    component = component,
                )
            } else {
                InstalledProvidersView(
                    component = component,
                    onNavigateToProviderSettings = onNavigateToProviderSettings,
                    onOpenStore = { isStoreMode = true },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProvidersTopBar(
    isStoreMode: Boolean,
    showBack: Boolean,
    isHazeApplied: Boolean,
    hazeState: dev.chrisbanes.haze.HazeState?,
    containerColor: Color,
    scrollBehavior: androidx.compose.material3.TopAppBarScrollBehavior,
    onBackClick: () -> Unit,
    onOpenStoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.zenithMotion
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (isHazeApplied && hazeState != null) {
                        Modifier.hazeBlur(
                            input = HazeInput.Backdrop(hazeState),
                            style = HazeBlurStyle.Material3(containerColor = containerColor),
                        )
                    } else {
                        Modifier.background(containerColor)
                    },
                ),
    ) {
        TopAppBar(
            title = {
                AnimatedContent(
                    targetState = isStoreMode,
                    transitionSpec = { fadeIn(motion.fastEffects()) togetherWith fadeOut(motion.fastEffects()) },
                    label = "providers_bar_title",
                ) { inStore ->
                    Text(
                        text = if (inStore) {
                            stringResource(Res.string.store_title)
                        } else {
                            stringResource(Res.string.providers_installed_title)
                        },
                        style = LocalEmphasizedTypography.current.titleLarge,
                    )
                }
            },
            navigationIcon = {
                if (showBack || isStoreMode) {
                    val backDesc = stringResource(Res.string.back_content_description)
                    ZenithTooltip(text = backDesc) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.minimumInteractiveComponentSize().zenithPointerHand(),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = backDesc,
                            )
                        }
                    }
                }
            },
            actions = {
                AnimatedVisibility(
                    visible = !isStoreMode,
                    enter = fadeIn(motion.fastEffects()) + scaleIn(motion.fastSpatial(), initialScale = 0.9f),
                    exit = fadeOut(motion.fastEffects()) + scaleOut(motion.fastSpatial(), targetScale = 0.9f),
                ) {
                    FilledTonalButton(
                        onClick = onOpenStoreClick,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp).defaultMinSize(minHeight = 40.dp).zenithPointerHand(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storefront,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(Res.string.providers_open_store))
                    }
                }
            },
            scrollBehavior = scrollBehavior,
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
        )
    }
}
