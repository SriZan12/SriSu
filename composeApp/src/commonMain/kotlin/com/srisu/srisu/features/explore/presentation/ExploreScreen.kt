package com.srisu.srisu.features.explore.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.SolidColor
import com.srisu.srisu.navigation.navhost.*
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.srisu.srisu.components.NavigationBackButton
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.moments.data.MomentPreview
import com.srisu.srisu.features.moments.presentation.GuardedMomentImage
import com.srisu.srisu.features.moments.presentation.MomentError
import com.srisu.srisu.features.moments.presentation.MomentLifecycle
import com.srisu.srisu.features.moments.presentation.ageLabel
import com.srisu.srisu.features.moments.presentation.minutesBetween
import com.srisu.srisu.theme.*
import org.koin.compose.viewmodel.koinViewModel

@Composable fun ExploreScreen(onMoment: (Long)->Unit,onProfile: (Long)->Unit,onPreferences: ()->Unit,
    onBack: ()->Unit, vm: ExploreViewModel=koinViewModel(), onOpenMoment: (Long,Long)->Unit={couple,_->onMoment(couple)},
    onChat: () -> Unit, onCreate: () -> Unit, unreadCount: Int?, unseen: Boolean,
    onTab: (BottomDestination) -> Unit, youTwo: @Composable () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    MomentLifecycle(vm::active)
    LaunchedEffect(vm) { vm.loadInterests() }
    ExploreContent(state,vm::select,vm::refresh,vm::more,vm::broader,vm::manage,vm::library,
        vm::fave,vm::retryFave,onMoment,onProfile,onPreferences,vm::image,onBack=onBack,
        onQuery=vm::setQuery,onInterest=vm::selectInterest,onOpenMoment=onOpenMoment, onChat=onChat, onCreate=onCreate,
        unreadCount=unreadCount, unseen=unseen, onTab=onTab, youTwo=youTwo,
        onFollowers=vm::showFollowers,onLoadFollowers=vm::loadFollowers,
        onRetryInterests={vm.loadInterests(force=true)},onLoadFollow=vm::loadFollow,onFollow={id,desired->vm.follow(id,desired,shareIdentity=desired)})
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable internal fun ExploreContent(state: ExploreState,onSelect: (String)->Unit,onRefresh: ()->Unit,
    onMore: ()->Unit,onBroader: ()->Unit,onManage: (Boolean)->Unit,onLibrary: (Boolean)->Unit,
    onFave: (Long,Boolean)->Unit,onRetryFave: (Long)->Unit,onMoment: (Long)->Unit,onProfile: (Long)->Unit,
    onPreferences: ()->Unit,loadImage: suspend (String)->ByteArray?,
    globalScroll: LazyListState=rememberLazyListState(),favesScroll: LazyListState=rememberLazyListState(),onBack: (() -> Unit)?=null,
    onQuery: (String)->Unit={},onInterest: (Int?)->Unit={},onOpenMoment: (Long,Long)->Unit={couple,_->onMoment(couple)},
    onFollowers: (Boolean)->Unit={},onLoadFollowers: (Boolean)->Unit={},
    onRetryInterests: ()->Unit={},onLoadFollow: (Long)->Unit={},onFollow: (Long,Boolean)->Unit={_,_->},
    onChat: () -> Unit={}, onCreate: () -> Unit={}, unreadCount: Int?=null,
    unseen: Boolean=false, onTab: ((BottomDestination) -> Unit)?=null, youTwo: @Composable () -> Unit={}) {
    val colors=MaterialTheme.colorScheme; val space=MaterialTheme.spacing; val feed=state.feed
    val rows=feed.cards.filter {state.section!="faves" || state.preferences[it.couple.id]?.confirmed!=false}
    var searching by rememberSaveable {mutableStateOf(false)}
    var ours by rememberSaveable { mutableStateOf(false) }
    var requestKeyboard by remember { mutableStateOf(false) }
    val searchScroll = key(state.query, state.interestId) { rememberLazyListState() }
    val publicScroll = rememberLazyListState()
    val showBar = onTab != null && !searching && !state.managing && !state.followersOpen
    var barHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val compact = with(density) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() < 560.dp || fontScale > 1.3f }
    val reserved = with(density) { if (showBar) barHeight.toDp() else 0.dp }
    val bottom = if (compact) 0.dp else reserved
    val topics = remember(state.interests, state.myInterests) {
        state.interests.sortedByDescending { it.label.lowercase() in state.myInterests }
    }
    val filterLabel = state.interests.firstOrNull { it.id == state.interestId }?.label
    val filtered = state.query.isNotBlank() || state.interestId != null
    var publicToday by rememberSaveable {mutableStateOf(false)}
    var selectedMoment by rememberSaveable(state.section) {mutableStateOf<Long?>(null)}
    var optionsFor by remember {mutableStateOf<ExploreCouple?>(null)}
    var confirmFollow by remember {mutableStateOf<ExploreCouple?>(null)}
    val focus=LocalFocusManager.current
    val back: () -> Unit = {
        when {
            state.followersOpen -> onFollowers(false)
            state.managing -> onManage(false)
            searching -> { searching=false; onQuery(""); onInterest(null); focus.clearFocus() }
            publicToday -> publicToday=false
            else -> onBack?.invoke()
        }
    }
    BackHandler(state.managing || state.followersOpen || searching || publicToday) {back()}
    val authorized=feed.fresh && state.active
    LaunchedEffect(state.active,feed.fresh,rows.map {it.couple}) {
        if(!state.active || !feed.fresh) {optionsFor=null;confirmFollow=null}
        else {optionsFor=optionsFor?.let {selected->rows.firstOrNull {it.couple.id==selected.id}?.couple};
            confirmFollow=confirmFollow?.takeIf {selected->rows.any {it.couple==selected}}}
    }
    val viewing=state.section=="faves" || publicToday
    val previews=remember(rows) { rows.flatMap {card->card.visiblePreviews.map {card to it}} }
    val selected=previews.firstOrNull {it.second.id==selectedMoment} ?: previews.firstOrNull()
    Surface(color=ExploreTokens.canvas(colors),modifier=Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter) { Column(Modifier.padding(bottom=if (compact) reserved else 0.dp).consumeWindowInsets(PaddingValues(bottom=reserved))
            .safeDrawingPadding().imePadding().widthIn(max=ExploreTokens.maxWidth).fillMaxSize()) {
            if(state.managing || state.followersOpen) {
                ExploreLibrary(state,back,onManage,onFollowers,onLibrary,onLoadFollowers,onSelect,onProfile,onMoment,onFave,onRetryFave,loadImage)
            } else {
                when {
                    searching -> Row(Modifier.fillMaxWidth().padding(10.dp, 4.dp), verticalAlignment=Alignment.CenterVertically) {
                        ExploreBack(back)
                        Spacer(Modifier.width(6.dp))
                        ExploreSearch(filterLabel ?: state.query, { text ->
                            if (state.interestId != null) onInterest(null)
                            onQuery(text)
                        }, Modifier.weight(1f), requestKeyboard)
                    }
                    publicToday -> Box(Modifier.fillMaxWidth().padding(10.dp,4.dp)) {
                        ExploreBack(back)
                        Row(Modifier.align(Alignment.Center),horizontalArrangement=Arrangement.spacedBy(6.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Icon(painterResource(Res.drawable.discover_public),null,Modifier.size(16.dp))
                            Text("Public today",style=MaterialTheme.typography.titleMedium)
                        }
                    }
                    else -> {
                        MomentsHeader(if (ours) "ours" else state.section,unreadCount,unseen,onCreate,onChat) { tab ->
                            focus.clearFocus()
                            ours = tab == "ours"
                            if (!ours) onSelect(tab)
                        }

                    }
                }
                if (ours) Box(Modifier.weight(1f).padding(bottom=bottom)) { youTwo() }
                else PullToRefreshBox(isRefreshing=feed.refreshing,onRefresh=onRefresh,modifier=Modifier.weight(1f).fillMaxWidth().testTag("explore-pull-refresh")) {
                    LazyColumn(state=when { searching -> searchScroll; publicToday -> publicScroll; state.section=="global" -> globalScroll; else -> favesScroll },
                        modifier=Modifier.fillMaxSize().testTag("explore-list"),contentPadding=PaddingValues(start=space.gutter,end=space.gutter,bottom=space.large+bottom),
                        verticalArrangement=Arrangement.spacedBy(space.small)) {
                        if (state.section=="faves") item("library-link") {
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                                TextButton(onClick={onManage(true)}, modifier=Modifier.semantics { contentDescription="Your Faves and followers" }) {
                                    Text("Your Faves" + (state.savedTotal?.let { " · $it" } ?: ""),style=MaterialTheme.typography.labelLarge)
                                    Spacer(Modifier.width(6.dp))
                                    Icon(painterResource(Res.drawable.discover_arrow),null,Modifier.size(14.dp))
                                }
                            }
                        }
                        if(!viewing) {
                            if(!searching) item("find") {
                                Column(verticalArrangement=Arrangement.spacedBy(space.compact)) {
                                    Text("Find couples",style=ExploreTokens.heading,modifier=Modifier.semantics {heading()})
                                    Surface(onClick={requestKeyboard=true;searching=true},shape=MaterialTheme.shapes.pill,color=ExploreTokens.paper(colors),border=BorderStroke(1.dp,colors.outlineVariant)) {
                                        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=space.medium),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(space.compact)) {
                                            Icon(painterResource(Res.drawable.discover_search),null,Modifier.size(20.dp))
                                            Text("Names, or what they love",Modifier.padding(vertical=8.dp),style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            if(!filtered && state.interestsLoading && state.interests.isEmpty()) item("interest-loading") {Text("Loading interests…",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)}
                            state.interestsError?.let {item("interest-error") {TextButton(onClick=onRetryInterests) {Text("Retry interests",style=MaterialTheme.typography.bodySmall)}}}
                            if(state.interests.isNotEmpty() && !filtered) item("interests") {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    if(searching) Text("Try",Modifier.padding(end=8.dp),style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                                    LazyRow(horizontalArrangement=Arrangement.spacedBy(space.small)) {
                                        items(topics,key={it.id}) {interest->
                                            Box(Modifier.heightIn(min=48.dp).clickable(role=Role.Button) {
                                                focus.clearFocus()
                                                requestKeyboard=false
                                                searching=true
                                                onInterest(interest.id)
                                            },contentAlignment=Alignment.Center) {
                                                Surface(shape=MaterialTheme.shapes.pill,color=ExploreTokens.paper(colors),shadowElevation=1.dp) {
                                                    Text(interest.label,Modifier.padding(16.dp,9.dp),style=ExploreTokens.topicStyle)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if(feed.loading && rows.isEmpty() || !feed.fresh && rows.isEmpty() && feed.error==null) item("loading") {ExploreSkeleton()}
                        feed.error?.let {item("error") {MomentError(it,onRefresh)}}
                        if(feed.fresh && !feed.loading && rows.isEmpty() && feed.error==null) {
                            item("empty") { ExploreEmpty(state.section,feed.emptyReason,filtered) }
                            item("empty-actions") {
                                FlowRow(horizontalArrangement=Arrangement.spacedBy(space.small)) {
                                    when {
                                        filtered -> TextButton(onClick={onQuery("");onInterest(null)}) {Text("Clear search")}
                                        state.section=="faves" -> Button(onClick={onSelect("global")}) {Text("Find couples")}
                                        else -> {
                                            TextButton(onClick=onRefresh) { Text("Try again") }
                                            TextButton(onClick=onBroader) { Text("Explore more widely") }
                                        }
                                    }
                                }
                            }
                        }
                        if(viewing && selected!=null) {
                            item("moment") {
                                ProtectedExploreContent(authorized) {
                                    key(authorized,state.imageRevision,selected.second.id) {
                                        ExploreMomentPaper(selected.first,selected.second,{if(authorized) onOpenMoment(selected.first.couple.id,selected.second.id)},
                                            {url->if(authorized) loadImage(url) else null},serverTime=feed.serverTime)
                                        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(space.small,Alignment.CenterHorizontally),
                                            itemVerticalAlignment=Alignment.CenterVertically) {
                                            Surface(onClick={onProfile(selected.first.couple.id)},enabled=authorized,
                                                modifier=if(LocalDensity.current.fontScale>1.25f) Modifier.fillMaxWidth() else Modifier.weight(1f),
                                                color=ExploreTokens.paper(colors),shape=MaterialTheme.shapes.pill,shadowElevation=1.dp) {
                                                Row(Modifier.heightIn(min=48.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                                    if(LocalDensity.current.fontScale<=1.15f) CoupleAvatars(selected.first.couple, {url->if(authorized) loadImage(url) else null},Modifier.size(32.dp,20.dp))
                                                    Text("Their page",Modifier.weight(1f),style=MaterialTheme.typography.labelMedium)
                                                    Icon(painterResource(Res.drawable.discover_forward),null,Modifier.size(16.dp))
                                                }
                                            }
                                            FaveControl(selected.first.couple.id,selected.first.isFaved,state.preferences[selected.first.couple.id],{id,value->if(authorized) onFave(id,value)},{id->if(authorized) onRetryFave(id)})
                                            IconButton(onClick={optionsFor=selected.first.couple;onLoadFollow(selected.first.couple.id)},enabled=authorized) {Icon(painterResource(Res.drawable.discover_more),"More couple actions",Modifier.background(ExploreTokens.paper(colors),CircleShape).padding(12.dp).size(20.dp))}
                                        }
                                    }
                                }
                            }
                            item("film-heading") {ExploreSection(if(state.section=="faves") "FROM YOUR FAVES" else "Couples today · ${rows.size}")}
                            item("film") {
                                ProtectedExploreContent(authorized) {
                                    val strip=rememberLazyListState()
                                    LaunchedEffect(selected.second.id) {
                                        val index = previews.indexOfFirst { it.second.id==selected.second.id }
                                        if(index>=0 && strip.layoutInfo.visibleItemsInfo.none {it.index==index}) strip.scrollToItem(index)
                                    }
                                    LazyRow(state=strip,modifier=Modifier.testTag("explore-filmstrip"),horizontalArrangement=Arrangement.spacedBy(space.small)) {
                                        itemsIndexed(previews,key={_,item->item.second.id}) {index,(card,moment)->
                                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                                if (index == 0 || previews[index-1].first.couple.id != card.couple.id) {
                                                    key(authorized,state.imageRevision) {
                                                        CoupleAvatars(card.couple,{url->if(authorized) loadImage(url) else null},Modifier.size(30.dp,19.dp))
                                                    }
                                                }
                                                val isSelected = moment.id == selected.second.id
                                                key(authorized,state.imageRevision) {
                                                    Surface(onClick={if(authorized) selectedMoment=moment.id},enabled=authorized,shape=MaterialTheme.shapes.small,
                                                        modifier=Modifier.semantics {
                                                            this.selected=isSelected
                                                            contentDescription=momentLabel(card.couple,moment,index,previews.size)
                                                        },
                                                        border=if(isSelected) BorderStroke(2.dp,colors.onSurface) else null) {
                                                        ExplorePreview(moment,{url->if(authorized) loadImage(url) else null},
                                                            Modifier.width(ExploreTokens.filmWidth).height(ExploreTokens.filmHeight)
                                                                .graphicsLayer {rotationZ=if(isSelected) 0f else -2f},null)
                                                    }
                                                }
                                                if (previews.getOrNull(index+1)?.first?.couple?.id != card.couple.id) {
                                                    val more = card.activeCount - card.visiblePreviews.size
                                                    if (more > 0) {
                                                        Text("+$more", style=MaterialTheme.typography.labelSmall,
                                                            modifier=Modifier.clickable(enabled=authorized,role=Role.Button,
                                                                onClickLabel="View all Moments from ${card.couple.label}") {
                                                                onMoment(card.couple.id)
                                                            }.padding(horizontal=8.dp,vertical=14.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if(state.section=="faves" && rows.none {it.hasUnopened}) item("seen") {Text("All caught up. Revisit a favourite.",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)}
                        } else if(!viewing && rows.isNotEmpty()) {
                            if(!searching && state.query.isBlank() && state.interestId==null) {
                                item("today-heading") {ExploreSection("PUBLIC TODAY","See all") {publicToday=true}}
                                item("today") {ProtectedExploreContent(authorized) {
                                    LazyRow(horizontalArrangement=Arrangement.spacedBy(space.small)) {
                                        items(previews.take(12),key={it.second.id}) {(card,moment)->
                                            key(authorized,state.imageRevision) {Surface(onClick={if(authorized) {selectedMoment=moment.id;publicToday=true}},enabled=authorized,
                                                color=ExploreTokens.paper(colors),shape=MaterialTheme.shapes.field) {
                                                Column(Modifier.width(ExploreTokens.thumbnailWidth).padding(space.tiny)) {
                                                    ExplorePreview(moment,{url->if(authorized) loadImage(url) else null},Modifier.fillMaxWidth().height(ExploreTokens.thumbnailHeight).clip(MaterialTheme.shapes.small),"Moment from ${card.couple.label}")
                                                    Row(Modifier.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                                        CoupleAvatars(card.couple,{url->if(authorized) loadImage(url) else null},Modifier.size(24.dp,15.dp))
                                                        Text(moment.caption.ifBlank {card.couple.label},style=ExploreTokens.printLabel,maxLines=1,overflow=TextOverflow.Ellipsis)
                                                    }
                                                }
                                            }}
                                        }
                                    }
                                }}
                            }
                            val groups = discoveryGroups(rows, searching, filtered, state.myInterests, feed.next != null)
                            groups.forEach { (title, cards) ->
                            item("heading-$title") { ExploreSection(title) }
                            items(cards,key={"couple-${it.couple.id}"},contentType={"couple"}) {card->
                                ProtectedExploreContent(authorized) {key(authorized,state.imageRevision) {
                                    ExploreCoupleCard(card,state.preferences[card.couple.id],{id,value->if(authorized) onFave(id,value)},{id->if(authorized) onRetryFave(id)},
                                        {id,moment->if(authorized) onOpenMoment(id,moment)}, {id->if(authorized) onProfile(id)},
                                        {url->if(authorized) loadImage(url) else null},compact=searching, interests=state.myInterests, search=filterLabel ?: state.query)
                                }}
                            }
                            }
                        }
                        if(rows.isNotEmpty() && feed.fresh) item("continuation") {
                            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
                                when {
                                    feed.cursorStale -> TextButton(onClick=onRefresh) {Text("Refresh for the latest couples")}
                                    feed.next!=null -> TextButton(onClick=onMore,enabled=!feed.loading) {Text(if(feed.loading) "Loading…" else "More couples")}
                                    !feed.paginationAvailable -> Text("More results are temporarily unavailable",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                                    else -> Unit
                                }
                                if(state.section=="global" && !viewing && !searching) TextButton(onClick=onPreferences) {Text("Your city & interests",style=MaterialTheme.typography.bodySmall)}
                            }
                        }
                    }
                }
            }
        }
        if (showBar && onTab != null) Box(Modifier.align(Alignment.BottomCenter).onSizeChanged {barHeight=it.height}) {
            AppBottomBar(onTab, BottomDestination.MOMENTS, true)
        }
    }
    }
    optionsFor?.let {couple->
        ModalBottomSheet(onDismissRequest={optionsFor=null},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
            PublicFollowActions(couple,state.following[couple.id],onFollow={desired->if(desired) {optionsFor=null;confirmFollow=couple} else onFollow(couple.id,false)},onRetry={onLoadFollow(couple.id)})
        }
    }
    confirmFollow?.let {couple->PublicFollowConfirmation(couple.label,{confirmFollow=null},{onFollow(couple.id,true);confirmFollow=null;optionsFor=couple})}
}

@Composable internal fun ProtectedExploreContent(authorized:Boolean,content:@Composable ()->Unit) {
    Column(if(authorized) Modifier else Modifier.graphicsLayer {alpha=0f}.clearAndSetSemantics {}) {content()}
}

internal fun interestCaption(card: ExploreCard, interests: Set<String>, search: String = ""): String {
    val shared = card.couple.sharedInterests
    if (search.isNotBlank()) shared.firstOrNull { it.contains(search.trim(), ignoreCase = true) }?.let { return "Love $it" }
    val match = shared.firstOrNull { it.trim().lowercase() in interests }
    return when {
        match != null -> "Also love $match"
        shared.isNotEmpty() -> "Love " + shared.take(2).joinToString(" · ")
        else -> ""
    }
}

internal fun discoveryGroups(cards: List<ExploreCard>, searching: Boolean, filtered: Boolean,
    interests: Set<String>, more: Boolean): List<Pair<String, List<ExploreCard>>> {
    if (!searching) return listOf("COUPLES FOR YOU" to cards)
    if (filtered) {
        val title = if (more) "RESULTS" else if (cards.size == 1) "1 COUPLE" else "${cards.size} COUPLES"
        return listOf(title to cards)
    }
    val (matched, other) = cards.partition { card ->
        card.couple.sharedInterests.any { it.trim().lowercase() in interests }
    }
    return listOf("LOVE WHAT YOU LOVE" to matched, "MORE COUPLES" to other).filter { it.second.isNotEmpty() }
}

@Composable private fun ExploreBack(back: () -> Unit) {
    Surface(shape = CircleShape, color = ExploreTokens.paper(MaterialTheme.colorScheme), shadowElevation = 1.dp) {
        NavigationBackButton(back)
    }
}

@Composable internal fun ExploreTab(label:String,selected:Boolean,onClick:()->Unit,modifier:Modifier=Modifier,dot:Boolean=false) {
    val colors=MaterialTheme.colorScheme
    Box(modifier.heightIn(min=44.dp).semantics {this.selected=selected}.clickable(role=Role.Tab,onClick=onClick),contentAlignment=Alignment.Center) {
        Surface(shape=MaterialTheme.shapes.pill,color=if(selected) colors.primary else ExploreTokens.paper(colors),contentColor=if(selected) colors.onPrimary else colors.onSurface) {
            Row(Modifier.padding(horizontal=9.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                val icon=when(label) {
                    "Faves" -> Res.drawable.discover_star
                    "Discover" -> Res.drawable.discover_globe
                    "You two" -> Res.drawable.discover_lock
                    else -> null
                }
                if(icon!=null) Icon(painterResource(icon),null,Modifier.size(14.dp))
                Text(label,style=ExploreTokens.tabStyle)
                if(dot) Box(Modifier.size(6.dp).background(HomeSpace.orange,CircleShape).semantics {contentDescription="New Moments"})
            }
        }
    }
}

@Composable private fun ExploreSearch(query:String,onQuery:(String)->Unit,modifier:Modifier=Modifier,focused:Boolean=false) {
    val focus=LocalFocusManager.current
    val requester=remember {FocusRequester()}
    val colors=MaterialTheme.colorScheme
    LaunchedEffect(focused) {if(focused) requester.requestFocus()}
    Surface(modifier,shape=MaterialTheme.shapes.pill,color=ExploreTokens.paper(colors),shadowElevation=1.dp) {
        BasicTextField(value=query,onValueChange=onQuery,
            modifier=Modifier.fillMaxWidth().focusRequester(requester).testTag("explore-search"),
            singleLine=true,textStyle=MaterialTheme.typography.bodyMedium.copy(color=colors.onSurface),
            cursorBrush=SolidColor(colors.onSurface),keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
            keyboardActions=KeyboardActions(onSearch={focus.clearFocus()}),
            decorationBox={ field ->
                Row(Modifier.heightIn(min=48.dp).padding(start=14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(painterResource(Res.drawable.discover_small_search),null,Modifier.size(16.dp))
                    Box(Modifier.weight(1f).padding(horizontal=8.dp)) {
                        if(query.isEmpty()) Text("Names, couple name, or what they love",style=MaterialTheme.typography.bodyMedium,
                            color=colors.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                        field()
                    }
                    if(query.isNotEmpty()) IconButton(onClick={onQuery("");requester.requestFocus()}) {
                        Icon(painterResource(Res.drawable.discover_clear),"Clear search",
                            Modifier.background(colors.surfaceContainerHigh,CircleShape).padding(6.dp).size(12.dp))
                    }
                }
            })
    }
}

@Composable internal fun CoupleAvatars(couple:ExploreCouple,loadImage:suspend(String)->ByteArray?,modifier:Modifier=Modifier) {
    val space=MaterialTheme.spacing
    Box(modifier.width(ExploreTokens.pairWidth).height(ExploreTokens.avatar)) {
        repeat(2) {index->
            ExploreAvatar(couple.avatars.getOrNull(index),loadImage,null,
                Modifier.fillMaxHeight().aspectRatio(1f,matchHeightConstraintsFirst=true).align(if(index==0) Alignment.CenterStart else Alignment.CenterEnd)
                    .clip(CircleShape).border(1.dp,ExploreTokens.paper(MaterialTheme.colorScheme),CircleShape))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ExploreCoupleCard(card:ExploreCard,status:FaveStatus?,onFave:(Long,Boolean)->Unit,onRetry:(Long)->Unit,
    onMoment:(Long,Long)->Unit,onProfile:(Long)->Unit,loadImage:suspend(String)->ByteArray?,compact:Boolean,interests:Set<String>,search:String) {
    val colors=MaterialTheme.colorScheme;val space=MaterialTheme.spacing
    Surface(shape=MaterialTheme.shapes.large,color=if(compact) ExploreTokens.canvas(colors) else ExploreTokens.paper(colors)) {
        Column(Modifier.padding(if(compact) 0.dp else space.compact),verticalArrangement=Arrangement.spacedBy(space.compact)) {
            val stack = LocalDensity.current.fontScale > 1.25f
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(space.small), itemVerticalAlignment=Alignment.CenterVertically) {
                Row((if(stack) Modifier.fillMaxWidth() else Modifier.weight(1f)).heightIn(min=48.dp).clickable(role=Role.Button,onClickLabel="Open couple profile") {onProfile(card.couple.id)},
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(space.small)) {
                    CoupleAvatars(card.couple,loadImage)
                    Column(Modifier.weight(1f)) {
                        Text(card.couple.label,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Text(interestCaption(card,interests,search).ifBlank {if(card.hasUnopened) "New public Moments" else "Public Moments"},
                            style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
                    }
                }
                FaveControl(card.couple.id,card.isFaved,status,onFave,onRetry)
            }
            if(!compact) Row(horizontalArrangement=Arrangement.spacedBy(space.tiny)) {
                val prints = card.visiblePreviews
                // One or two published photos fill the same strip as three prints.
                val ratio = when (prints.size) { 1 -> 2.4f; 2 -> 1.2f; else -> 0.8f }
                prints.forEachIndexed {index,moment->
                    ExplorePreview(moment,loadImage,Modifier.weight(1f).aspectRatio(ratio).clip(MaterialTheme.shapes.small)
                        .semantics {contentDescription=momentLabel(card.couple,moment,index,prints.size)}
                        .clickable(role=Role.Button,onClickLabel="Open Moment from ${card.couple.label}") {onMoment(card.couple.id,moment.id)},null)
                }
            }
        }
    }
}

private fun momentLabel(couple:ExploreCouple,moment:MomentPreview,index:Int,count:Int):String =
    "Moment ${index+1} of $count from ${couple.label}" + moment.caption.takeIf {it.isNotBlank()}?.let {": ${it.take(120)}"}.orEmpty()

@Composable internal fun ExplorePreview(moment:MomentPreview,loadImage:suspend(String)->ByteArray?,modifier:Modifier,description:String?) {
    val colors=MaterialTheme.colorScheme
    Box(modifier.background(colors.surfaceContainerHigh)) {
        if(moment.photos.isEmpty() && moment.posterUrl==null) {
            Column(Modifier.align(Alignment.Center).padding(MaterialTheme.spacing.small),horizontalAlignment=Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.FormatQuote,description,Modifier.size(MaterialTheme.spacing.icon))
                Text(moment.caption.ifBlank {"A little moment"},style=MaterialTheme.typography.bodySmall,maxLines=4,overflow=TextOverflow.Ellipsis)
            }
        } else GuardedMomentImage(moment.posterUrl ?: moment.photos.firstOrNull()?.image,loadImage,description,Modifier.fillMaxSize())
        if(moment.mediaKind=="video" || moment.photos.any {it.video!=null}) Surface(color=colors.mediaBackground.copy(alpha=.72f),contentColor=colors.onMedia,
            shape=MaterialTheme.shapes.pill,modifier=Modifier.align(Alignment.BottomEnd).padding(MaterialTheme.spacing.tiny)) {
            Icon(Icons.Outlined.PlayArrow,"Video",Modifier.padding(MaterialTheme.spacing.tiny).size(MaterialTheme.spacing.icon))
        }
    }
}

@Composable internal fun ExploreMomentPaper(card:ExploreCard,moment:MomentPreview,onOpen:()->Unit,loadImage:suspend(String)->ByteArray?,serverTime:String?=null) {
    val colors=MaterialTheme.colorScheme; val space=MaterialTheme.spacing
    Box(Modifier.fillMaxWidth().padding(horizontal=30.dp,vertical=22.dp)) {
        val paper = ExploreTokens.paper(colors)
        Surface(Modifier.matchParentSize().graphicsLayer {rotationZ=4f},shape=ExploreTokens.printShape,color=paper,shadowElevation=8.dp) {}
        Surface(Modifier.matchParentSize().graphicsLayer {rotationZ=1.5f},shape=ExploreTokens.printShape,color=paper,shadowElevation=6.dp) {}
        Surface(onClick=onOpen,modifier=Modifier.graphicsLayer {rotationZ=-1.5f}.testTag("explore-selected-moment"),
            shape=ExploreTokens.printShape,color=paper,shadowElevation=10.dp) {
            Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                ExplorePreview(moment,loadImage,Modifier.fillMaxWidth().aspectRatio(.80f),"Open Moment from ${card.couple.label}")
                if(moment.caption.isNotBlank()) Text(moment.caption,style=ExploreTokens.caption,maxLines=3,overflow=TextOverflow.Ellipsis)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(space.small)) {
                    CoupleAvatars(card.couple,loadImage,Modifier.size(34.dp,21.dp))
                    val age = moment.createdAt?.let { created->serverTime?.let {minutesBetween(created,it)} }?.let {ageLabel(it)}
                    Text(listOfNotNull(card.couple.label,age).joinToString(" · "),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                }
            }
        }
        Surface(Modifier.align(Alignment.TopEnd).offset((-12).dp,(-12).dp).graphicsLayer {rotationZ=3f},
            shape=ExploreTokens.stampShape,color=paper,shadowElevation=3.dp) {
            Row(Modifier.padding(8.dp,4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Icon(painterResource(Res.drawable.discover_stamp),null,Modifier.size(12.dp))
                Text("PUBLIC",style=MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable internal fun FaveControl(id:Long,fallback:Boolean,status:FaveStatus?,onFave:(Long,Boolean)->Unit,onRetry:(Long)->Unit) {
    val saved=status?.confirmed ?: fallback;val colors=MaterialTheme.colorScheme;val space=MaterialTheme.spacing
    Column(horizontalAlignment=Alignment.End) {
        FilledTonalButton(onClick={onFave(id,!saved)},enabled=status?.pending!=true,
            contentPadding=PaddingValues(horizontal=space.compact,vertical=space.small),
            colors=ButtonDefaults.filledTonalButtonColors(containerColor=if(saved) ExploreTokens.saved(colors) else colors.primary,contentColor=if(saved) colors.onSurface else colors.onPrimary),
            modifier=Modifier.semantics {contentDescription=if(saved) "Remove couple from your private Faves" else "Save couple to your private Faves"}) {
            Icon(painterResource(if(saved) Res.drawable.discover_faved else Res.drawable.discover_fave),null,Modifier.size(16.dp),tint=if(saved) HomeSpace.orange else LocalContentColor.current)
            Spacer(Modifier.width(space.tiny));Text(if(status?.pending==true) "Saving…" else if(saved) "Faved" else "Fave",style=MaterialTheme.typography.bodySmall)
        }
        if(status?.error!=null) TextButton(onClick={onRetry(id)}) {Text("Retry save",color=colors.error,style=MaterialTheme.typography.bodySmall)}
    }
}

@Composable internal fun ExploreSection(title:String,action:String?=null,onAction:()->Unit={}) {
    Row(Modifier.fillMaxWidth().heightIn(min=32.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f).semantics {heading()},style=ExploreTokens.sectionStyle,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(action!=null) TextButton(onClick=onAction,contentPadding=PaddingValues(horizontal=MaterialTheme.spacing.small)) {
            Text(action,style=MaterialTheme.typography.bodySmall);Spacer(Modifier.width(MaterialTheme.spacing.tiny));Icon(painterResource(Res.drawable.discover_arrow),null,Modifier.size(14.dp))
        }
    }
}

@Composable private fun ExploreSkeleton() {
    val colors=MaterialTheme.colorScheme;val space=MaterialTheme.spacing
    Column(Modifier.fillMaxWidth().semantics {contentDescription="Loading public couples"},verticalArrangement=Arrangement.spacedBy(space.medium)) {
        Row(horizontalArrangement=Arrangement.spacedBy(space.small)) {repeat(3) {Box(Modifier.weight(1f).height(150.dp).clip(MaterialTheme.shapes.field).background(colors.surfaceContainerHigh))}}
        repeat(2) {Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(ExploreTokens.paper(colors)).padding(space.compact),verticalArrangement=Arrangement.spacedBy(space.compact)) {
            Row(horizontalArrangement=Arrangement.spacedBy(space.compact)) {Box(Modifier.size(40.dp).clip(CircleShape).background(colors.surfaceContainerHigh));Box(Modifier.width(130.dp).height(16.dp).background(colors.surfaceContainerHigh))}
            Box(Modifier.fillMaxWidth().height(118.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHigh))
        }}
    }
}

@Composable private fun ExploreEmpty(section:String,reason:String?,filtered:Boolean) {
    val space=MaterialTheme.spacing
    Column(Modifier.fillMaxWidth().padding(vertical=space.section),verticalArrangement=Arrangement.spacedBy(space.compact)) {
        Icon(if(section=="faves") Icons.Outlined.StarBorder else Icons.Outlined.Public,null,Modifier.size(space.large))
        Text(when {filtered->"No couples found";section=="global"->"A quiet moment here";reason=="no_faves"->"Keep your favourites close";else->"Your Faves are still here"},style=ExploreTokens.editorial())
        Text(when {filtered->"Try another name or interest. Only details couples choose to share can be found."
            section=="global"->"There are no public Moments to explore right now."
            reason=="no_faves"->"Save couples you enjoy. Their public Moments will appear here, just for you."
            else->"No active public Moments right now. Your saved couples are still in Your Faves."},style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable internal fun ExploreAvatar(url:String?,loadImage:suspend(String)->ByteArray?,description:String?,modifier:Modifier) {
    val colors=MaterialTheme.colorScheme
    MaterialTheme(colorScheme=colors.copy(secondaryContainer=colors.surfaceContainerHigh,onSecondaryContainer=colors.onSurfaceVariant)) {
        GuardedMomentImage(url,loadImage,description,modifier,avatar=true)
    }
}
