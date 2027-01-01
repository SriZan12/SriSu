package com.srisu.srisu.features.explore.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.moments.presentation.MomentError
import com.srisu.srisu.theme.*

@Composable internal fun DiscoverGallery(
    rows: List<ExploreCard>, state: ExploreState, scroll: LazyStaggeredGridState,
    load: suspend (String)->ByteArray?, open: (Long,Long)->Unit,
    profile: (Long)->Unit, save: (Long,Boolean)->Unit, retry: (Long)->Unit,
    more: ()->Unit, refresh: ()->Unit, preferences: ()->Unit,
) {
    val colors=MaterialTheme.colorScheme
    val feed=state.feed
    val single=LocalDensity.current.fontScale>1.4f
    LazyVerticalStaggeredGrid(
        columns=StaggeredGridCells.Fixed(if(single) 1 else 2),state=scroll,
        modifier=Modifier.fillMaxSize().testTag("explore-list"),
        contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=18.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalItemSpacing=12.dp
    ) {
        itemsIndexed(rows,key={_,card -> card.couple.id}) { index, card ->
            val id=card.couple.id
            val first=remember(card) { card.visiblePreviews.first() }
            val count=maxOf(card.activeCount,card.visiblePreviews.size)
            val status=state.preferences[id]
            Column {
                Box(Modifier.fillMaxWidth().aspectRatio(when {
                    single -> 1.18f
                    // The staggered grid fills the shorter column next.
                    index%2==0 -> .76f
                    else -> 1.12f
                }).clip(ExploreTokens.roundPhoto)) {
                    ExplorePreview(first,load,Modifier.matchParentSize().testTag("moment-$id-${first.id}")
                        .semantics {contentDescription=previewDescription(card,0,first)}
                        .clickable(role=Role.Button,onClickLabel="Open public Moment") {open(id,first.id)},null)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                        0f to colors.transparent,.52f to colors.transparent,1f to colors.mediaBackground.copy(.82f))))
                    if(count>1) Row(Modifier.align(Alignment.TopStart).padding(10.dp)
                        .background(colors.mediaBackground.copy(.55f),MaterialTheme.shapes.pill).padding(7.dp,4.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.Collections,"Public Moments",Modifier.size(14.dp),tint=colors.onMedia)
                        Text(count.toString(),style=MaterialTheme.typography.labelSmall,color=colors.onMedia)
                    }
                    Box(Modifier.align(Alignment.TopEnd)) {
                        PrivateStar(card,status,true,true) { save(id,it) }
                    }
                    val topic=card.couple.sharedInterests.firstOrNull { it.lowercase() in state.myInterests }
                        ?: card.couple.sharedInterests.firstOrNull() ?: "Public Moment"
                    Text(topic,Modifier.align(Alignment.BottomStart).padding(12.dp).padding(end=if(first.mediaKind=="video" || first.photos.any {it.video!=null}) 30.dp else 0.dp),
                        style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,color=colors.onMedia,
                        maxLines=2,overflow=TextOverflow.Ellipsis)
                }
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(role=Role.Button,onClickLabel="Open couple profile") {profile(id)},
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    CoupleAvatars(card.couple,load,Modifier.size(40.dp,24.dp))
                    Text(card.couple.label,style=MaterialTheme.typography.labelMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
                if(status?.error!=null) TextButton({retry(id)}) {Text("Retry save",color=colors.error)}
            }
        }
        item(key="continuation",span=StaggeredGridItemSpan.FullLine) {
            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
                feed.error?.let { MomentError(it,refresh) }
                when {
                    feed.cursorStale -> TextButton(refresh) {Text("Refresh for the latest couples")}
                    feed.next!=null -> TextButton(more,enabled=!feed.loading) {Text(if(feed.loading) "Loading…" else "More couples")}
                    !feed.paginationAvailable -> Text("More results are temporarily unavailable",style=MaterialTheme.typography.bodySmall)
                }
                TextButton(preferences) {Text("Your city & interests")}
            }
        }
    }
}
