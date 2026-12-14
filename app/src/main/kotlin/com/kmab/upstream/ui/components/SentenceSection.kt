package com.kmab.upstream.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamTheme

@Composable
fun KindRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    onClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val t = UpstreamTheme.tokens
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            color = t.surface,
            shape = UpstreamShape.field,
            border = BorderStroke(1.dp, if (error != null) t.missed else t.line),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = UpstreamTheme.type.m3.labelMedium, color = t.muted)
                    Text(value, style = UpstreamTheme.type.m3.bodyLarge, color = t.text)
                }
                if (onRemove != null) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = UpstreamIcons.byName("close"),
                            contentDescription = "Remove $title",
                            tint = t.muted,
                        )
                    }
                }
            }
        }
        if (error != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 4.dp),
            ) {
                Icon(
                    imageVector = UpstreamIcons.byName("cancel"),
                    contentDescription = null,
                    tint = t.missed,
                    modifier = Modifier.size(16.dp),
                )
                Text(error, style = UpstreamTheme.type.m3.labelMedium, color = t.missed)
            }
        }
    }
}

@Composable
fun SentenceSection(
    word: String,
    modifier: Modifier = Modifier,
    addLabel: String? = null,
    onAdd: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val t = UpstreamTheme.tokens
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(word, style = UpstreamTheme.type.m3.titleMedium, color = t.text)
        content()
        if (addLabel != null && onAdd != null) {
            TextButton(onClick = onAdd, shape = UpstreamShape.button, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(
                    imageVector = UpstreamIcons.byName("add"),
                    contentDescription = null,
                    tint = t.current,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(addLabel, color = t.current, style = UpstreamTheme.type.m3.labelLarge)
            }
        }
    }
}
