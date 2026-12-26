package com.ineedmypills.zenith.feature.bookmarks.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.ineedmypills.zenith.feature.bookmarks.component.BookmarksComponent
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf

@Composable
public fun BookmarksContent(
    component: BookmarksComponent,
    modifier: Modifier = Modifier,
) {
    val state by component.models.subscribeAsState()
    val isLowPerf = LocalIsLowPerf.current

    BookmarksScreen(
        component = component,
        state = state,
        isLowPerf = isLowPerf,
        modifier = modifier,
    )
}
