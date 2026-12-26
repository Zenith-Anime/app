package com.ineedmypills.zenith.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import com.ineedmypills.zenith.ui.theme.ZenithTheme
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ZenithFocusRingTest {
    @Test
    fun whenEnabled_modifierAddsFocusDecoration() =
        runComposeUiTest {
            var addedDecoration = false
            setContent {
                ZenithTheme {
                    val base = Modifier
                    val modifier = base.zenithFocusRing(shape = CircleShape, enabled = true)
                    addedDecoration = base !== modifier
                }
            }
            assertTrue(addedDecoration)
        }

    @Test
    fun whenDisabled_modifierReturnsUnmodifiedChainWithoutFocusable() =
        runComposeUiTest {
            var unchanged = false
            setContent {
                ZenithTheme {
                    val base = Modifier
                    val modifier = base.zenithFocusRing(shape = CircleShape, enabled = false)
                    unchanged = base === modifier
                }
            }
            assertTrue(unchanged)
        }

    @Test
    fun whenCustomInteractionSourceProvided_modifierAcceptsSharedSourceAndFocusableFlag() =
        runComposeUiTest {
            var addedDecoration = false
            setContent {
                ZenithTheme {
                    val interactionSource = MutableInteractionSource()
                    val base = Modifier
                    val modifier =
                        base.zenithFocusRing(
                            shape = CircleShape,
                            interactionSource = interactionSource,
                            enabled = true,
                            focusable = false,
                        )
                    addedDecoration = base !== modifier
                }
            }
            assertTrue(addedDecoration)
        }
}
