package com.srisu.srisu.navigation.navhost

import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*
import com.srisu.srisu.theme.ExploreTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.srisu.srisu.theme.HomeSpace
import com.srisu.srisu.theme.pill
import com.srisu.srisu.theme.spacing
import com.srisu.srisu.theme.transparent

/** Full labels remain readable at large text; full-screen feature routes have no bottom bar. */
@Composable fun AppBottomBar(onSelect: (BottomDestination) -> Unit, currentDestination: BottomDestination?, visible: Boolean) {
    if (!visible) return
    val space = MaterialTheme.spacing
    val large = LocalDensity.current.fontScale > 1.3f
    BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = if (large) space.small else 22.dp, vertical = space.small),
        contentAlignment = Alignment.Center) {
        val twoRows = large && maxWidth < 540.dp
        Surface(Modifier.widthIn(max = if (large) 720.dp else 480.dp).fillMaxWidth(), shape = if (large) MaterialTheme.shapes.large else MaterialTheme.shapes.pill,
            color = if (large) HomeSpace.paper else HomeSpace.paper.copy(alpha = .96f), tonalElevation = 0.dp, shadowElevation = 5.dp) {
            Column(Modifier.selectableGroup().padding(space.tiny)) {
                BottomDestination.entries.chunked(if (twoRows) 2 else 4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        row.forEach { destination -> BottomItem(destination, destination == currentDestination, large, Modifier.weight(1f)) { onSelect(destination) } }
                    }
                }
            }
        }
    }
}
@Composable private fun BottomItem(destination: BottomDestination, selected: Boolean, large: Boolean, modifier: Modifier, click: () -> Unit) {
    val space = MaterialTheme.spacing
    val tint = if (selected) HomeSpace.ink else HomeSpace.muted
    val item = modifier.clip(MaterialTheme.shapes.pill).background(if (selected) HomeSpace.warm else MaterialTheme.colorScheme.transparent)
        .selectable(selected, role = Role.Tab, onClick = { if (!selected) click() }).heightIn(min = space.touchTarget)
        .padding(horizontal = space.tiny, vertical = if (large) space.small else 5.dp)
    if (large) Row(item, horizontalArrangement = Arrangement.spacedBy(space.tiny, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        TabIcon(destination, tint)
        Text(destination.label, color = tint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f, false), textAlign = TextAlign.Center)
    } else Column(item, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
        TabIcon(destination, tint)
        Text(destination.label, color = tint, style = ExploreTokens.navigationLabel, textAlign = TextAlign.Center)
    }
}

@Composable private fun TabIcon(destination: BottomDestination, tint: androidx.compose.ui.graphics.Color) {
    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        val profile = destination == BottomDestination.PROFILE
        Icon(painterResource(destination.icon), null, Modifier.size(if (profile) 18.dp else 20.dp), tint)
        if (profile) Icon(painterResource(Res.drawable.discover_glint), null,
            Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-3).dp).size(9.dp), tint)
    }
}
