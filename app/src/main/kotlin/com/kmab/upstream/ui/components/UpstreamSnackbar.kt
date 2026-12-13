package com.kmab.upstream.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpstreamSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
    ) { data ->
        key(data) {
            val dismissState = rememberSwipeToDismissBoxState()
            LaunchedEffect(dismissState.currentValue) {
                if (dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd ||
                    dismissState.currentValue == SwipeToDismissBoxValue.EndToStart
                ) {
                    data.dismiss()
                }
            }
            SwipeToDismissBox(
                state = dismissState,
                enableDismissFromStartToEnd = true,
                enableDismissFromEndToStart = true,
                backgroundContent = {},
            ) {
                val interactionSource = remember { MutableInteractionSource() }
                Snackbar(
                    snackbarData = data,
                    containerColor = t.surface2,
                    contentColor = t.text,
                    actionColor = t.current,
                    shape = UpstreamShape.field,
                    modifier = Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { data.dismiss() },
                    ),
                )
            }
        }
    }
}

@Composable
fun BoxScope.FabAboveSnackbarOverlay(
    snackbarHostState: SnackbarHostState,
    fab: @Composable () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .animateContentSize(UpstreamMotion.standard(reduced))
            .padding(bottom = 12.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Box(modifier = Modifier.padding(end = 16.dp, bottom = 4.dp)) {
            fab()
        }
        UpstreamSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        )
    }
}
