package com.srisu.srisu.features.coupleprofile.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.coupleprofile.data.*
import com.srisu.srisu.features.coupleprofile.navigation.*
import com.srisu.srisu.features.plans.navigation.PlansDestination
import com.srisu.srisu.features.moments.navigation.MomentViewerDestination
import com.srisu.srisu.navigation.graph.*
import com.srisu.srisu.theme.livingStyle
import kotlinx.serialization.json.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.srisu.srisu.core.identity.partnerDisplayName
import com.srisu.srisu.features.couplechat.presentation.ProtectConversation
import com.srisu.srisu.features.moments.presentation.MomentLifecycle
import com.srisu.srisu.navigation.AppNavigator
import kotlinx.coroutines.delay
import kotlin.time.Clock
import org.koin.compose.viewmodel.koinViewModel

@Composable internal fun LivingProfileRoute(nav: AppNavigator, startUs: Boolean = false,
    vm: LivingProfileViewModel = koinViewModel()
) {
    ProtectConversation()
    MomentLifecycle(vm::visible)
    val state by vm.state.collectAsStateWithLifecycle()
    LivingContent(state, startUs, nav::back, vm::refresh, vm::save, nav::open,
        chat = { text ->
            val room = state.profile?.room
            if (room != null) vm.prepare(text)
            nav.open(ChatNav.CoupleConversation(roomId = room, origin = "living"))
        },
        albumImage=vm::photo, history=vm::history,
        plan = { title ->
            vm.prepare(title)
            nav.open(PlansDestination(create = true, fromProfile = true))
        })
}

// Only the receiving destination can consume the in-memory suggestion, once.
@Composable internal fun profileSuggestion(controller: NavController, entry: NavBackStackEntry): ProfileSuggestion? {
    val owner = remember(entry) { controller.previousBackStackEntry } ?: return null
    val source = koinViewModel<LivingProfileViewModel>(viewModelStoreOwner = owner)
    return remember(entry) { source.takeSuggestion() }
}

internal data class LivingLink(
    val open: (Route) -> Unit, val chat: (String) -> Unit, val plan: (String) -> Unit,
    val sheet: (String) -> Unit,
    val albumImage:suspend (String)->ByteArray?, val history:suspend (Long?)->HistoryPage?
)

@Composable internal fun LivingContent(
    state: LivingState, startUs: Boolean, back: () -> Unit, refresh: () -> Unit,
    save: (JsonObject) -> Unit, open: (Route) -> Unit, chat: (String) -> Unit, plan: (String) -> Unit,
    albumImage:suspend (String)->ByteArray?={ null }, history:suspend (Long?)->HistoryPage?={ null }
) {
    val style = livingStyle()
    val p = state.profile
    Surface(Modifier.fillMaxSize(),color=style.paper,contentColor=style.ink) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)), contentAlignment = Alignment.TopCenter) {
            if (p == null) {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                Column(Modifier.align(Alignment.Center).padding(20.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                    if (state.loading) CircularProgressIndicator() else {
                        Text(state.error ?: "Profile unavailable")
                        TextButton(refresh) { Text("Try again") }
                    }
                }
                if (startUs) com.srisu.srisu.components.NavigationBackButton(back,Modifier.align(Alignment.TopStart))
                else IconButton({open(ProfileNav.Settings)},Modifier.align(Alignment.TopEnd)) { Icon(Icons.Outlined.Settings,"Settings") }
                }
            } else key(p.account, p.audience) {
                var tab by rememberSaveable { mutableStateOf(if (startUs) "Us" else "Me") }
                var sheet by remember { mutableStateOf("") }
                val partner = partnerDisplayName(p.other?.id,p.other?.name.orEmpty(),p.couple?.id).ifBlank { "Partner" }
                val short = if (partner == p.other?.name) partner.substringBefore(" ") else partner
                val link = LivingLink({ sheet=""; open(it) }, { sheet=""; chat(it) }, { sheet=""; plan(it) }, { sheet=it }, albumImage, history)
                var now by remember { mutableStateOf(Clock.System.now()) }
                LaunchedEffect(p) {
                    now = Clock.System.now()
                    listOfNotNull(p.me.expires,p.partner?.expires).sorted().forEach { end ->
                        val until = runCatching { kotlin.time.Instant.parse(end) }.getOrNull() ?: return@forEach
                        delay((until - Clock.System.now()).inWholeMilliseconds.coerceAtLeast(0)+10)
                        now = Clock.System.now()
                    }
                }
                val me = p.me.copy(note=p.me.currentNote(now))
                val their = p.partner?.copy(note=p.partner.currentNote(now))
                val current = p.copy(me=me,partner=their)
                val scrolls = listOf(rememberScrollState(),rememberScrollState(),rememberScrollState())
                val shared = tab == "Us"
                val his = tab == "Partner" && their != null
                val scroll=scrolls[if(shared) 2 else if(his) 1 else 0]
                val atTop by remember(scroll) { derivedStateOf { scroll.value == 0 } }
                Spacer(Modifier.fillMaxWidth().background(if (shared || !atTop) style.paper else style.sky).windowInsetsTopHeight(WindowInsets.safeDrawing))
                Column(Modifier.widthIn(max=520.dp).fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(bottom=24.dp)) {
                    Box {
                        if (!shared) Art(if (style.dark) Res.drawable.living_back_dark else Res.drawable.living_back,
                            Modifier.fillMaxWidth().background(style.sky).padding(top=if(LocalDensity.current.fontScale>1.25f) 26.dp else 12.dp).height(if(LocalDensity.current.fontScale>1.25f) 151.dp else 165.dp),scale=ContentScale.FillBounds)
                        Column {
                            Row(Modifier.fillMaxWidth().padding(horizontal=6.dp, vertical=2.dp),verticalAlignment=Alignment.CenterVertically) {
                                if (startUs) com.srisu.srisu.components.NavigationBackButton(back)
                                else if (shared && p.couple!=null) IconButton({sheet="privacy"}) { Icon(Icons.Outlined.Lock,"Who can see this?",Modifier.size(18.dp)) }
                                else Spacer(Modifier.width(48.dp))
                                Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                                    val tabs = if (p.couple!=null) listOf("Me","Partner","Us") else listOf("Me","Us")
                                    Row(Modifier.widthIn(max=if (p.couple!=null) 226.dp else 142.dp).clip(CircleShape)
                                        .background(if (shared) style.ink.copy(alpha=.08f) else style.sky).background(style.ink.copy(alpha=if(shared) 0f else .08f)).selectableGroup().padding(3.dp)) {
                                        tabs.forEach { id ->
                                            val chosen = tab == id
                                            Box(Modifier.weight(1f).clip(CircleShape)
                                                .background(if (chosen) style.paper else style.paper.copy(alpha=0f))
                                                .selectable(chosen, role=Role.Tab) { tab=id }.heightIn(min=38.dp).padding(horizontal=4.dp),
                                                contentAlignment=Alignment.Center) {
                                                Text(if(id=="Partner") short else id, style=style.mini,
                                                    color=if(chosen) style.ink else style.muted,maxLines=1,overflow=TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                                if (shared && p.couple!=null) IconButton({sheet="options"}) { Icon(Icons.Outlined.MoreHoriz,"Profile options") }
                                else IconButton({open(ProfileNav.Settings)}) { Icon(Icons.Outlined.Settings,"Settings",Modifier.size(21.dp)) }
                            }
                            if (!shared) {
                                val member = if(his) p.other else p.self
                                Box(Modifier.fillMaxWidth().padding(top=13.dp,bottom=14.dp),contentAlignment=Alignment.Center) {
                                    Portrait(state,member,false,if (his) null else ({open(ProfileNav.EditProfileDetails)}))
                                    Art(Res.drawable.living_heart,Modifier.offset(48.dp,38.dp).size(40.dp))
                                }
                            }
                        }
                    }
                    Column(Modifier.padding(horizontal=18.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        if (state.error != null) TextButton(refresh) { Text(state.error+" Retry",color=MaterialTheme.colorScheme.error) }
                        if (shared) SharedPage(state,short,link)
                        else PersonalPage(current,his,partner,short,link)
                    }
                }
                if (sheet.isNotEmpty()) key(sheet) {
                    val original = remember { current }
                    val count = remember { state.saved }
                    LaunchedEffect(state.saved, current.received?.id, current.phrases) {
                        if (state.saved!=count && sheet!="first" ||
                            sheet=="letter" && current.received?.id!=original.received?.id ||
                            sheet.startsWith("story/") && current.phrases.none { "story/"+it.id==sheet }) sheet=""
                    }
                    ProfileSheet(sheet,original,current,short,state,link,save,refresh)
                }
            }
        }
    }
}

@Composable internal fun Art(id:DrawableResource, modifier:Modifier, label:String?=null, scale:ContentScale=ContentScale.Fit) {
    Image(painterResource(id),label,modifier,contentScale=scale)
}

@Composable internal fun Portrait(state:LivingState, member:CoupleMember?, compact:Boolean, onClick:(()->Unit)?=null) {
    val s=livingStyle()
    val size=if(compact) 68.dp else 102.dp
    val url=member?.photoUrl
    Box(Modifier.rotate(if(compact && member==state.profile?.other) 9f else if(compact) -9f else -5f)) {
        Box(Modifier.shadow(6.dp,s.print).background(s.white,s.print)
            .then(if(onClick==null) Modifier else Modifier.clickable(onClickLabel="Edit portrait",onClick=onClick))
            .padding(start=4.dp,end=4.dp,top=4.dp,bottom=if(compact) 10.dp else 16.dp)) {
            val frame = Modifier.size(size-8.dp).clip(s.print)
            if(member==null && state.profile?.portrait!=null)
                AsyncImage(state.profile.portrait,"Profile picture",frame,contentScale=ContentScale.Crop)
            else ProtectedImage(state.images[url],member?.name ?: "Profile picture",frame,avatar=true)
        }
        if(!compact) Box(Modifier.align(Alignment.TopCenter).offset(y=(-7).dp).rotate(9f).size(52.dp,16.dp).background(s.tape))
    }
}

@Composable internal fun LivingRow(title:String, hint:String="", icon:ImageVector?=null, art:DrawableResource?=null, onClick:()->Unit) {
    val s=livingStyle()
    HorizontalDivider(color=s.line)
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).heightIn(min=58.dp).padding(vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
        if (art!=null) Art(art,Modifier.size(if(art==Res.drawable.living_match) 72.dp else 57.dp))
        else if (icon!=null) Icon(icon,null,Modifier.size(20.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(title,style=s.label)
            if(hint.isNotBlank()) Text(hint,style=s.small,color=s.muted)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,Modifier.size(19.dp))
    }
}
