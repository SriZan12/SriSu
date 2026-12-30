package com.srisu.srisu.features.coupleprofile.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.srisu.srisu.components.NavigationBackButton
import com.srisu.srisu.core.data.remote.NetworkAPIResult
import com.srisu.srisu.features.coupleprofile.data.CoupleProfile
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.explore.presentation.ExplorePreview
import com.srisu.srisu.features.explore.presentation.FaveControl
import com.srisu.srisu.features.moments.data.MomentPreview
import com.srisu.srisu.features.moments.presentation.MomentLifecycle
import com.srisu.srisu.features.moments.presentation.MomentError
import com.srisu.srisu.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import srisu.composeapp.generated.resources.*
import kotlin.time.Instant
import kotlin.time.TimeSource

/** Visitor only. The profile and the public prints have independent publication rules. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun TheirPage(
    state: CoupleProfileState, profile: CoupleProfile, scroll: ScrollState,
    back: () -> Unit, refresh: () -> Unit, fave: () -> Unit, retry: () -> Unit,
    story: () -> Unit, onPrint: (Long, Long) -> Unit, follow: (@Composable (Long) -> Unit)?,
    prints: @Composable () -> Unit = { PublicPrints(profile.id, onPrint) }
) {
    var menu by remember(profile.id) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val space = MaterialTheme.spacing
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = ExploreTokens.maxWidth).fillMaxSize().verticalScroll(scroll),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val members = profile.members.orEmpty().take(2)
                Box(Modifier.fillMaxWidth()) {
                    val cover = profile.cover
                    if (cover?.url != null) Box(Modifier.fillMaxWidth().aspectRatio(1.95f)) {
                        ProtectedImage(state.images[cover.url],null,Modifier.matchParentSize(),
                            BiasAlignment(0f,cover.focalY.coerceIn(0f,1f)*2-1))
                    } else Spacer(Modifier.height(if (members.isEmpty()) 64.dp else 128.dp))
                    if (members.isNotEmpty()) Row(Modifier.align(Alignment.BottomCenter).offset(y=32.dp),
                        horizontalArrangement=Arrangement.spacedBy((-18).dp)) {
                        members.forEach { ProfileAvatar(it,state.images,Modifier.size(72.dp)) }
                    }
                }
                Spacer(Modifier.height(if (members.isEmpty()) 6.dp else 40.dp))
                Text(members.joinToString(" & ") { it.name }.ifBlank { "A SriSu couple" },
                    Modifier.padding(horizontal=space.gutter).semantics { heading() },
                    style=MaterialTheme.typography.headlineSmall.copy(fontWeight=androidx.compose.ui.text.font.FontWeight.Bold),textAlign=TextAlign.Center)
                val details = listOfNotNull(
                    profile.daysTogether?.let { "Day ${it + 1}" },
                    profile.interests?.shared?.firstOrNull()?.let { "They both love $it" }
                ).joinToString(" · ")
                if (details.isNotEmpty()) Text(
                    details, Modifier.padding(horizontal = space.gutter).padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (profile.canFave) FlowRow(Modifier.padding(top=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp,Alignment.CenterHorizontally)) {
                    FaveControl(profile.id,profile.isFaved,FaveStatus(profile.isFaved,pending=state.favePending,error=state.faveError),
                        {_,_-> fave() }, { retry() })
                    follow?.invoke(profile.id)
                }
                if(profile.canFave) Text("Faves are private. Following shares your identity.",
                    Modifier.padding(horizontal=space.gutter,vertical=6.dp),style=MaterialTheme.typography.bodySmall,
                    color=colors.onSurfaceVariant,textAlign=TextAlign.Center)
                Column(Modifier.fillMaxWidth().padding(space.gutter),verticalArrangement=Arrangement.spacedBy(20.dp)) {
                    if (profile.canViewMoments) prints()
                    state.error?.let { MomentError(it.message,refresh) }
                    if (profile.publishedSections.isEmpty()) Text("This couple keeps their profile private.",style=MaterialTheme.typography.bodyMedium)
                    profile.story?.firstOrNull { it.answer.isNotBlank() }?.let { answer ->
                        ProfileBlock("How it started") {
                            Surface(onClick=story,color=HomeSpace.warm,shape=MaterialTheme.shapes.large) {
                                Text("“${answer.answer}”",Modifier.fillMaxWidth().padding(space.medium),
                                    style=MaterialTheme.typography.bodyLarge,maxLines=3,overflow=TextOverflow.Ellipsis)
                            }
                        }
                    }
                    profile.song?.let { song ->
                        ProfileBlock("Their song") {
                            Row(Modifier.fillMaxWidth().background(HomeSpace.warm,MaterialTheme.shapes.large).padding(12.dp),
                                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Icon(painterResource(Res.drawable.discover_song),null,
                                    Modifier.background(ExploreTokens.saved(colors),MaterialTheme.shapes.medium).padding(12.dp).size(20.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(song.title,style=MaterialTheme.typography.titleMedium)
                                    if(song.artist.isNotBlank()) Text(song.artist,style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    profile.interests?.shared?.takeIf { it.size > 1 }?.let { interests ->
                        ProfileBlock("Shared interests") {
                            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                interests.forEach { Text(it,Modifier.background(HomeSpace.warm,CircleShape).padding(14.dp,7.dp),
                                    style=MaterialTheme.typography.labelLarge) }
                            }
                        }
                    }
                }
            }
            Row(Modifier.widthIn(max=ExploreTokens.maxWidth).fillMaxWidth().padding(horizontal=6.dp),
                horizontalArrangement=Arrangement.SpaceBetween) {
                val overlay = if (profile.cover?.url != null && scroll.value < with(androidx.compose.ui.platform.LocalDensity.current) { 120.dp.roundToPx() }) colors.mediaBackground.copy(alpha=.52f) else colors.background
                val ink = if (overlay == colors.background) colors.onSurface else colors.onMedia
                NavigationBackButton(back,Modifier.background(overlay,CircleShape),tint=ink)
                Box {
                    IconButton(onClick={menu=true},modifier=Modifier.background(overlay,CircleShape)) {
                        Icon(painterResource(Res.drawable.discover_more),"More options",Modifier.size(20.dp),tint=ink)
                    }
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                        DropdownMenuItem(text={Text("Refresh")},onClick={menu=false; refresh()})
                        if (profile.canFave) DropdownMenuItem(text={Text(if (profile.isFaved) "Remove from Faves" else "Save to Faves")},
                            enabled=!state.favePending,onClick={menu=false;fave()})
                    }
                }
            }
        }
    }
}

@Composable private fun ProfileBlock(title:String,content:@Composable ()->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(title,Modifier.semantics { heading() },style=MaterialTheme.typography.titleLarge)
        content()
    }
}

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun remainingPrintTime(print: MomentPreview, serverTime: String): Long =
    runCatching { (Instant.parse(print.expiresAt) - Instant.parse(serverTime)).inWholeMilliseconds }.getOrDefault(0L)

@Composable private fun PublicPrints(id: Long, onPrint: (Long,Long)->Unit) {
    val source = koinInject<ExploreSource>()
    var active by remember { mutableStateOf(false) }
    var retry by remember(id) { mutableIntStateOf(0) }
    var failed by remember(id) { mutableStateOf(false) }
    var previews by remember(id) { mutableStateOf<List<MomentPreview>?>(null) }
    MomentLifecycle { active=it; if (!it) previews=null }
    LaunchedEffect(id,active,retry) {
        if (!active) return@LaunchedEffect
        failed=false
        var expiry: Job? = null
        while (isActive) {
            val start=TimeSource.Monotonic.markNow()
            val page=(source.validate(listOf(id),"global") as? NetworkAPIResult.Success)?.response
            ensureActive()
            expiry?.cancel()
            if(page==null) { previews=null; failed=true; break }
            val approved=page.results.firstOrNull { it.couple.id==id }?.visiblePreviews.orEmpty()
            val times=approved.associateWith { remainingPrintTime(it,page.serverTime) - start.elapsedNow().inWholeMilliseconds }
            previews=approved.filter { times.getValue(it)>0 }
            val ttl=times.values.filter { it>0 }.minOrNull() ?: Long.MAX_VALUE
            // Expire the displayed set even if the next authorization request stalls.
            if (ttl != Long.MAX_VALUE) expiry = launch { delay(ttl); previews=null }
            delay(minOf(30_000L,ttl))
        }
    }
    if (!active) return
    ProfileBlock("Today") {
        val authorized=previews
        when {
            failed -> MomentError("Couldn’t load public Moments.", { retry++ })
            authorized==null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            authorized.isEmpty() -> Text("No public Moments today.",style=MaterialTheme.typography.bodyMedium)
            else -> PrintRow(authorized,source::image) { onPrint(id,it) }
        }
    }
}

@Composable internal fun PrintRow(prints:List<MomentPreview>,load:suspend(String)->ByteArray?,open:(Long)->Unit) {
    if (prints.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = prints.size.coerceAtMost(3)
        val width = ((maxWidth - 8.dp * (columns - 1)) / columns).coerceAtLeast(96.dp)
        val height = if(columns==1) width*.60f else ((maxWidth - 16.dp) / 3).coerceAtLeast(96.dp) * 1.42f
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            prints.forEachIndexed { index, print ->
                key(print.id) {
                    Box(Modifier.size(width, height).clip(ExploreTokens.roundPhoto).clickable(role = Role.Button, onClickLabel = "Open Moment") { open(print.id) }) {
                        ExplorePreview(print, load, Modifier.fillMaxSize(), "Moment ${index+1} of ${prints.size}")
                        if (print.caption.isNotBlank()) {
                            Text(print.caption, Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(colors.mediaBackground.copy(alpha=0f), colors.mediaBackground.copy(alpha=.8f))))
                                .padding(8.dp,12.dp,8.dp,8.dp), style = MaterialTheme.typography.labelSmall,
                                color = colors.onMedia, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
