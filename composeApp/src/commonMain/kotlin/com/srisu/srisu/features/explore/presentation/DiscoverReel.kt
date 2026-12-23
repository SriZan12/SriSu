package com.srisu.srisu.features.explore.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.moments.presentation.MomentError
import com.srisu.srisu.theme.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest

@Composable internal fun DiscoverHeader(
    linked: Boolean, dark: Boolean, back: ()->Unit, search: ()->Unit, select: (String)->Unit,
    unseen: Boolean, preferences: ()->Unit, onCreate: ()->Unit, onChat: ()->Unit, unread: Int?,
) {
    val ink = if (dark) MaterialTheme.colorScheme.onMedia else MaterialTheme.colorScheme.onSurface
    var menu by remember {mutableStateOf(false)}
    CompositionLocalProvider(LocalContentColor provides ink) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            if(linked) IconButton(onClick=back,modifier=Modifier.width(44.dp)) {
                Icon(Icons.Outlined.ChevronLeft,"Back to You two")
            }
            Box(Modifier.weight(1f)) {
                Row(Modifier.heightIn(min=48.dp).clickable(role=Role.Button) {menu=true}
                    .padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("Discover",Modifier.weight(1f,false),style=MaterialTheme.typography.titleMedium)
                    Icon(Icons.Outlined.KeyboardArrowDown,null,Modifier.size(18.dp))
                    if(unseen) Box(Modifier.size(6.dp).background(HomeSpace.orange,MaterialTheme.shapes.pill))
                }
                DropdownMenu(menu,{menu=false}) {
                    DropdownMenuItem(text={Text("You two")},onClick={menu=false;select("ours")})
                    DropdownMenuItem(text={Text("Faves")},onClick={menu=false;select("faves")})
                    DropdownMenuItem(text={Text("City & interests")},onClick={menu=false;preferences()})
                    DropdownMenuItem(text={Text("New Moment")},onClick={menu=false;onCreate()})
                    DropdownMenuItem(text={Text("Chat"+(unread?.takeIf{it>0}?.let{" · $it"}?:""))},onClick={menu=false;onChat()})
                }
            }
            Box(Modifier.heightIn(min=48.dp).widthIn(min=48.dp).clickable(role=Role.Button,onClick=search)
                .semantics {contentDescription="Search couples or interests"},contentAlignment=Alignment.Center) {
                Row(Modifier.background(ink.copy(alpha=.12f),MaterialTheme.shapes.pill).padding(12.dp,9.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Search,null,Modifier.size(18.dp))
                    if(LocalDensity.current.fontScale<=1.15f && (!linked || androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width / LocalDensity.current.density >= 348f)) Text("Explore",style=MaterialTheme.typography.labelLarge)
                }
            }
            IconButton(onClick={select("faves")}) {Icon(Icons.Outlined.StarBorder,"Faves")}
        }
    }
}

@Composable internal fun DiscoverReel(
    rows: List<ExploreCard>, state: ExploreState, selectedId: Long?, selected: (Long)->Unit,
    partner: String?, load: suspend (String)->ByteArray?, open: (Long,Long)->Unit,
    sequence: (Long)->Unit, profile: (Long)->Unit, save: (Long,Boolean)->Unit, retry: (Long)->Unit,
    share: (Long,Long)->Unit, more: ()->Unit, refresh: ()->Unit,
    header: @Composable ()->Unit,
) {
    val ink=MaterialTheme.colorScheme.onMedia
    val night=ExploreTokens.cinema
    val pager=rememberPagerState(initialPage=rows.indexOfFirst {it.couple.id==selectedId}.coerceAtLeast(0),
        pageCount={rows.size})
    val rail=rememberLazyListState()
    val scope=rememberCoroutineScope()
    val feed=state.feed
    val canLoad=feed.next!=null && !feed.cursorStale
    // Moving the rail while the pager is still settling creates competing flings.
    // Keep the continuous motion on the thumbnail layers, then align once per selection.
    val onSettled by rememberUpdatedState(selected)
    LaunchedEffect(pager,rows) {
        snapshotFlow { pager.settledPage }.collect { index ->
            rows.getOrNull(index)?.let {onSettled(it.couple.id)}
        }
    }
    LaunchedEffect(pager,rail,rows.size) {
        snapshotFlow { pager.settledPage }.collectLatest { index ->
            val target=(index-2).coerceIn(0,(rows.size-5).coerceAtLeast(0))
            if(target!=rail.firstVisibleItemIndex) rail.animateScrollToItem(target)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(night).testTag("explore-list")) {
        val scale=LocalDensity.current.fontScale
        val short=maxHeight<540.dp || scale>1.25f
        val height=maxHeight
        val width=maxWidth
        val railHeight=if(short) 92.dp else 112.dp
        val actionSpace=if(short) 84.dp else 64.dp
        val photoHeight=(height-railHeight-actionSpace).coerceAtLeast(if(scale>1.6f) 340.dp else 300.dp)
        val thumbWidth=(width/5.4f).coerceIn(50.dp,80.dp)
        CompositionLocalProvider(LocalContentColor provides ink) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Box {
                    HorizontalPager(pager,Modifier.fillMaxWidth().height(photoHeight).testTag("discover-pager"),
                        // Only adjacent authorized covers. The protected viewer still owns view receipts.
                        beyondViewportPageCount=1,key={rows[it].couple.id}) { index ->
                        val card=rows[index]
                        val id=card.couple.id
                        val previews=remember(card) { card.visiblePreviews }
                        val first=previews.first()
                        val count=maxOf(previews.size,card.activeCount)
                        Box(Modifier.fillMaxSize().graphicsLayer {}) {
                            Box(Modifier.fillMaxSize().testTag("moment-$id-${first.id}")
                                .semantics {contentDescription=previewDescription(card,0,first)}
                                .clickable(role=Role.Button,onClickLabel="Open Moment") {open(id,first.id)}) {
                                if(first.photos.isNotEmpty() || first.posterUrl!=null) {
                                    ExplorePreview(first,load,Modifier.fillMaxSize(),null)
                                }
                                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                                    0f to night.copy(alpha=.76f),.29f to night.copy(alpha=.04f),
                                    .46f to night.copy(alpha=.2f),.78f to night.copy(alpha=.87f),1f to night)))
                            }
                            if(count>1) TextButton(onClick={sequence(id)}, modifier=Modifier.align(Alignment.TopEnd)
                                .padding(end=12.dp,top=60.dp).background(night.copy(alpha=.68f),MaterialTheme.shapes.pill)
                                .semantics {contentDescription="All $count Moments from ${card.couple.label}"}) {
                                Text("+${count-1}",color=ink)
                            }
                            Column(Modifier.align(Alignment.BottomStart).padding(horizontal=18.dp),
                                verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                val video=first.mediaKind=="video" || first.photos.any { it.video!=null }
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Icon(if(video) Icons.Outlined.PlayCircleOutline else Icons.Outlined.Public,
                                        if(video) "Video" else null,Modifier.size(16.dp))
                                    Text(listOfNotNull("Public",card.couple.sharedInterests.firstOrNull(),momentTime(first.createdAt))
                                        .joinToString(" · "),style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                                }
                                if(first.caption.isNotBlank())
                                    Text(first.caption,Modifier.clickable(onClickLabel="Open caption"){open(id,first.id)},
                                        style=if(short) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                                        maxLines=if(short) 2 else 3,overflow=TextOverflow.Ellipsis)
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Row(Modifier.weight(1f).heightIn(min=48.dp).clickable(role=Role.Button,onClickLabel="Open couple profile"){profile(id)},
                                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                                        CoupleAvatars(card.couple,load,Modifier.size(48.dp,30.dp))
                                        Text(card.couple.label,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                                    }
                                    PrivateStar(card,state.preferences[id],true,true) {save(id,it)}
                                }
                            }
                        }
                    }
                    header()
                }
                PagerAction(pager,rows) { card ->
                    if(state.preferences[card.couple.id]?.error!=null)
                        TextButton(onClick={retry(card.couple.id)}) { Text("Retry save",color=ink) }
                }
                LazyRow(state=rail,modifier=Modifier.fillMaxWidth().height(railHeight).testTag("discover-fan"),
                    contentPadding=PaddingValues(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(3.dp,Alignment.CenterHorizontally)) {
                    itemsIndexed(rows,key={_,card->card.couple.id}) { i,card ->
                        val chosen by remember(pager,i) { derivedStateOf { pager.currentPage==i } }
                        val first=remember(card) { card.visiblePreviews.first() }
                        Box(Modifier.width(thumbWidth).height(if(short) 62.dp else 79.dp).graphicsLayer {
                            val d=(i-pager.currentPage-pager.currentPageOffsetFraction).coerceIn(-2f,2f)
                            val strength=(1f-kotlin.math.abs(d)).coerceAtLeast(0f)
                            rotationZ=d*6f
                            translationY=(kotlin.math.abs(d)*4f-strength*6f).dp.toPx()
                            scaleX=.94f+strength*.12f
                            scaleY=scaleX
                        }.clip(MaterialTheme.shapes.small)
                            .border(2.dp,if(chosen) ink else night,MaterialTheme.shapes.small)
                            .semantics { this.selected=chosen;contentDescription=card.couple.label }
                            .testTag("pick-${card.couple.id}")
                            .clickable(role=Role.Button){scope.launch {pager.animateScrollToPage(i)}}) {
                            ExplorePreview(first,load,Modifier.fillMaxSize(),null)
                        }
                    }
                    if (canLoad || feed.cursorStale) item(key="more") {
                        TextButton(onClick=if(feed.cursorStale) refresh else more,enabled=!feed.loading) {
                            Text(when {
                                feed.loading -> "Loading…"
                                feed.cursorStale -> "Refresh"
                                else -> "More couples"
                            },color=ink)
                        }
                    }
                }
                PagerAction(pager,rows) { current ->
                    Button(onClick={share(current.couple.id,current.visiblePreviews.first().id)},enabled=!pager.isScrollInProgress,
                        modifier=Modifier.padding(horizontal=18.dp).fillMaxWidth().heightIn(min=48.dp).testTag("share-moment"),
                        colors=ButtonDefaults.buttonColors(containerColor=ink,contentColor=night)) {
                        Icon(Icons.Outlined.Send,null,Modifier.size(19.dp))
                        Text(if(partner==null) "Find partner" else "Show $partner",Modifier.padding(start=8.dp),maxLines=2,overflow=TextOverflow.Ellipsis)
                    }
                }
                feed.error?.let { MomentError(it, refresh) }
                if(!feed.paginationAvailable) Text("More unavailable",style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}


// Isolate the changing pager state from composition of the images and header.
@Composable private fun PagerAction(
    pager: PagerState,
    rows: List<ExploreCard>,
    action: @Composable (ExploreCard) -> Unit,
) {
    action(rows[pager.currentPage.coerceIn(rows.indices)])
}
