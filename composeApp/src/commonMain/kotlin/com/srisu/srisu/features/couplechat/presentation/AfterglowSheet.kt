@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.srisu.srisu.features.couplechat.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.srisu.srisu.theme.*
import org.jetbrains.compose.resources.painterResource

internal enum class GlowPage(val title: String) {
    CHAT("In this chat"), WALL("Chat wallpaper"), EFFECTS("Love effects"), WORDS("Our words"), THEME("Chat theme")
}

@Composable
internal fun GlowSheet(
    page: GlowPage, prefs: GlowPrefs, photo: ImageBitmap?, navigate: (GlowPage?) -> Unit,
    change: (GlowPrefs) -> Unit, pick: () -> Unit, forget: () -> Unit,
    replay: (GlowKind) -> Unit, use: (String) -> Unit, canUse: Boolean,
    partner: @Composable () -> Unit, activities: @Composable () -> Unit,
) {
    val close = { navigate(null) }
    val colors = MaterialTheme.chatColors
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.scheme.surface, contentColor = colors.text, shape = ChatShareTokens.sheetShape) {
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 540.dp)
            .fillMaxWidth().imePadding().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(page.title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = close) { Icon(Icons.Outlined.Close, "Close") }
            }
            key(page) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                    when (page) {
                        GlowPage.CHAT -> {
                            partner()
                            GlowRow(Icons.Outlined.Image, "Chat wallpaper", prefs.paper.title) { navigate(GlowPage.WALL) }
                            GlowRow(Icons.Outlined.FavoriteBorder, "Love effects", prefs.mode.name) { navigate(GlowPage.EFFECTS) }
                            activities()
                            GlowRow(Icons.Outlined.Palette, "Chat theme") { navigate(GlowPage.THEME) }
                        }
                        GlowPage.WALL -> WallpaperPicker(prefs, photo, change, { close(); pick() }, forget, close)
                        GlowPage.EFFECTS -> EffectsPicker(prefs, change, { navigate(GlowPage.WORDS) },
                            { close(); replay(it) }, { close(); use(it) }, canUse)
                        GlowPage.WORDS -> OurWords(prefs, { change(it); navigate(GlowPage.EFFECTS) }) {
                            change(it)
                            close()
                            replay(it.custom)
                        }
                        GlowPage.THEME -> Unit
                    }
                    if (page == GlowPage.WALL || page == GlowPage.EFFECTS)
                        Button(onClick = close, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Done") }
                }
            }
        }
    }
}

@Composable
internal fun GlowRow(icon: ImageVector, title: String, detail: String? = null, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = action)
        .padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, color = MaterialTheme.chatColors.metadata, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
    }
}

@Composable
private fun EffectsPicker(prefs: GlowPrefs, change: (GlowPrefs) -> Unit, words: () -> Unit,
    preview: (GlowKind) -> Unit, use: (String) -> Unit, canUse: Boolean) {
    val colors = MaterialTheme.chatColors
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).background(colors.incoming, CircleShape)
        .selectableGroup().padding(4.dp)) {
        GlowMode.entries.forEach { mode ->
            val selected = mode == prefs.mode
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape)
                .then(if (selected) Modifier.background(colors.scheme.surface) else Modifier)
                .selectable(selected, role = Role.RadioButton) { change(prefs.copy(mode = mode)) },
                contentAlignment = Alignment.Center) {
                Text(mode.name, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    Text(when (prefs.mode) {
        GlowMode.Auto -> "A few exact phrases play once. New messages only."
        GlowMode.Gentle -> "A still illustration replaces motion."
        GlowMode.Off -> "No automatic effects or replays."
    }, color = colors.metadata, style = MaterialTheme.typography.bodySmall)
    GlowRow(Icons.Outlined.FavoriteBorder, "Our words",
        if (prefs.phrase.isEmpty()) "Give your inside joke an effect" else "${prefs.phrase} · ${prefs.custom.title}", words)
    GlowKind.entries.forEach { kind ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).heightIn(min = 60.dp)
                .clickable(enabled = prefs.mode != GlowMode.Off, role = Role.Button, onClickLabel = "Preview ${kind.title}") { preview(kind) }
                .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(kind.art), null, Modifier.size(42.dp).background(colors.incoming, CircleShape).padding(8.dp))
                Column(Modifier.padding(horizontal = 10.dp)) {
                    Text(kind.title, style = MaterialTheme.typography.titleSmall)
                    Text(kind.phrase, color = colors.metadata, style = MaterialTheme.typography.bodySmall)
                }
            }
            FilledTonalButton(onClick = { use(kind.phrase) }, enabled = canUse,
                modifier = Modifier.semantics { contentDescription = "Add ${kind.phrase} to draft" },
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.incoming, contentColor = colors.text),
                contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Use") }
        }
    }
    Text(if (canUse) "Tap an effect to preview. Use puts the phrase in your draft." else "Finish your draft before using a phrase.",
        color = colors.metadata, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun OurWords(prefs: GlowPrefs, save: (GlowPrefs) -> Unit, tryPhrase: (GlowPrefs) -> Unit) {
    var word by remember { mutableStateOf(prefs.phrase) }
    var choice by remember { mutableStateOf(prefs.custom) }
    Text("Your phrase is matched only in this chat on this device.", style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(word, { if (it.length <= 50) word = it }, singleLine = true,
        label = { Text("Your phrase") }, placeholder = { Text("Two cups, one table") },
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    Text("Play this effect", style = MaterialTheme.typography.titleSmall)
    Column(Modifier.selectableGroup()) {
        GlowKind.entries.forEach { kind ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(kind == choice, role = Role.RadioButton) { choice = kind },
                verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(kind.art), null, Modifier.size(25.dp))
                Text(kind.title, Modifier.weight(1f).padding(horizontal = 10.dp))
                RadioButton(choice == kind, onClick = null)
            }
        }
    }
    Button({ save(prefs.copy(phrase = word.trim(), custom = choice)) }, Modifier.fillMaxWidth(), enabled = word.isNotBlank()) {
        Text("Save phrase")
    }
    if (prefs.mode != GlowMode.Off) OutlinedButton(
        { tryPhrase(prefs.copy(phrase = word.trim(), custom = choice)) }, Modifier.fillMaxWidth(), enabled = word.isNotBlank()
    ) { Text("Save and preview") }
    if (prefs.phrase.isNotEmpty()) TextButton({ save(prefs.copy(phrase = "")) }) { Text("Forget phrase") }
}

@Composable
internal fun LoveEffectsShortcut(onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 65.dp).clickable(role = Role.Button, onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        Image(painterResource(GlowKind.LOVE.art), null, Modifier.size(ChatShareTokens.activityArt).padding(6.dp))
        Column(Modifier.weight(1f)) {
            Text("Love effects", style = MaterialTheme.typography.titleMedium)
            Text("Preview an effect or pick a phrase", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.chatColors.metadata)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(17.dp), tint = MaterialTheme.chatColors.metadata)
    }
}
