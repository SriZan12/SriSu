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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.Crossfade
import kotlinx.datetime.LocalDate

internal data class Keepsake(val key:String, val label:String, val prompt:String, val art:DrawableResource)
internal val keepsakes = listOf(
    Keepsake("usual","My usual","The order I’d pick every time",Res.drawable.living_coffee),
    Keepsake("comfort","Hard days","When I go quiet",Res.drawable.living_rain),
    Keepsake("joy","Tiny joys","The smallest thing that makes my day",Res.drawable.living_flower),
    Keepsake("birthday","Birthdays","How I like to celebrate",Res.drawable.living_cake)
)
internal val durations = mapOf("tonight" to "Tonight","today" to "Today","week" to "This week")
internal val illustrations = listOf(Res.drawable.living_walk,Res.drawable.living_radio,Res.drawable.living_momos)
internal val firsts = mapOf(
    "pottery" to ("Try a pottery wheel" to Res.drawable.living_pot),
    "bus" to ("Catch the first bus to somewhere new" to Res.drawable.living_walk),
    "momos" to ("Make momos from scratch" to Res.drawable.living_momos),
    "sunrise" to ("Watch the sunrise from a rooftop" to Res.drawable.living_hiking)
)

@Composable internal fun PersonalPage(p:LivingProfile, his:Boolean, full:String, name:String, link:LivingLink) {
    val s=livingStyle()
    val side = if(his) p.partner ?: return else p.me
    val handle = if(his) p.partnerHandle else p.username
    val linked = p.couple!=null
    Text(if(his) full else p.name.ifBlank { p.username.ifBlank { "Me" } },style=s.name,textAlign=TextAlign.Center)
    Row(verticalAlignment=Alignment.CenterVertically) {
        if(handle.isNotBlank()) Text("@$handle · ",Modifier.weight(1f,false),style=s.small,color=s.muted,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(if(his) "Nickname" else "Edit profile",Modifier.clickable {
            if(his) link.sheet("nick") else link.open(ProfileNav.EditProfileDetails)
        }.heightIn(min=40.dp).padding(vertical=10.dp),style=s.mini,color=s.coral)
    }
    if(!linked) LivingRow("Find your partner","Your drafts stay private when you link.",Icons.Outlined.FavoriteBorder) {
        link.open(ChatNav.PartnerFlow)
    }
    if(!his || side.note.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().clip(s.card).background(if(his) s.mint else s.wash)
            .clickable { if(his) link.chat("About your note… ") else link.sheet("wish") }
            .padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                val duration=durations[side.duration] ?: "This week"
                Text(duration.uppercase()+" · "+if(linked) "JUST US" else "PRIVATE DRAFT",style=s.kicker,color=if(his) s.green else s.coral)
                Text(side.note.ifBlank { "What would you love them to ask about?" },Modifier.padding(top=5.dp,bottom=8.dp),style=s.label)
                Text(when { his -> "Reply in Chat →"; side.note.isBlank() -> "Write a note +"; else -> "Change note ✎" },style=s.mini)
            }
            Art(when { his -> Res.drawable.living_walk; side.note.contains("film",true) || side.note.contains("photo",true) -> Res.drawable.living_camera
                else -> Res.drawable.living_mail },Modifier.size(64.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top=12.dp).heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(if(his) "Little things about $name" else "My little things",Modifier.weight(1f),style=s.title)
        if(his) {
            Icon(Icons.Outlined.Lock,null,Modifier.padding(horizontal=5.dp).size(14.dp),tint=s.muted)
            Text("Just us",style=s.small,color=s.muted)
        } else Text("View as",Modifier.clickable { link.sheet("preview") }.padding(vertical=13.dp),style=s.mini,color=s.coral)
    }
    if(his && side.details.isEmpty()) Text("When $name shares a little thing, it’ll appear here.",style=s.small,color=s.muted)
    else {
        val columns=if(LocalDensity.current.fontScale>1.28f) 2 else 4
        keepsakes.filter { !his || it.key in side.details }.chunked(columns).forEach { group ->
            Row(Modifier.fillMaxWidth()) {
                group.forEach { item ->
                    val detail=side.details[item.key]
                    Column(Modifier.weight(1f).clip(s.card).clickable { link.sheet((if(his) "theirs/" else "mine/")+item.key) }.padding(bottom=4.dp),
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        Box {
                            Art(item.art,Modifier.size(64.dp))
                            if(detail==null || !detail.shared) Icon(if(detail==null) Icons.Outlined.Add else Icons.Outlined.Lock,
                                if(detail==null) "Add" else "Only me",Modifier.align(Alignment.BottomEnd).background(s.paper,CircleShape).padding(2.dp).size(15.dp))
                        }
                        Text(if(his && item.key=="usual") "Usual order" else item.label,style=s.small,textAlign=TextAlign.Center)
                    }
                }
                repeat(columns-group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Spacer(Modifier.height(15.dp))
    if(his) {
        LivingRow(if(p.sent.isBlank()) "Something I notice about you" else "Your note to $name",
            if(p.sent.isBlank()) "Leave a little note for $name" else "Read what you wrote",art=Res.drawable.living_mail) { link.sheet("write") }
        LivingRow("More about $name","Bio and interests",Icons.Outlined.Person) { link.sheet("bio") }
    } else {
        if(p.received!=null) LivingRow("Through $name’s eyes","A note for you · Open it",art=Res.drawable.living_mail) { link.sheet("letter") }
        LivingRow("About me","Bio, interests and private photos",Icons.Outlined.Person) { link.sheet("about") }
        LivingRow("Find Partner visibility",if(p.findDetails) "Bio and interests visible" else "Basic profile only",Icons.Outlined.Visibility) { link.sheet("find") }
    }
}

internal fun friendlyDate(raw:String?):String? = raw?.let {
    runCatching { val d=LocalDate.parse(it)
        "${d.day} ${d.month.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }} ${d.year}"
    }.getOrNull()
}

@Composable internal fun SharedPage(state:LivingState, name:String, link:LivingLink) {
    val s=livingStyle()
    val p=state.profile ?: return
    val c=p.couple
    val empty=if(s.dark) Res.drawable.living_empty_dark else Res.drawable.living_empty
    if(c==null) {
        Art(empty,Modifier.fillMaxWidth().height(170.dp))
        Text("Your space for two",style=s.name)
        Text("Connect to keep your inside jokes, share little things and pick something new to try together.",
            Modifier.padding(18.dp),textAlign=TextAlign.Center,style=s.body)
        Button({link.open(ChatNav.PartnerFlow)}) { Text("Find your partner") }
        return
    }
    fun section(id:CoupleSection) = link.open(CoupleProfileDestination(c.id,id))
    Box(Modifier.fillMaxWidth().padding(top=4.dp,bottom=50.dp)) {
        val frame=Modifier.fillMaxWidth().heightIn(min=125.dp,max=178.dp).aspectRatio(2.5f).clip(MaterialTheme.shapes.extraLarge)
        if(c.cover?.url==null) Art(empty,frame,scale=ContentScale.Crop)
        else ProtectedImage(state.images[c.cover.url],"Our cover",frame,BiasAlignment(0f,c.cover.focalY*2-1))
        Row(Modifier.align(Alignment.TopEnd).padding(7.dp).clip(CircleShape).background(s.scrim)
            .clickable { section(CoupleSection.COVER) }.padding(horizontal=12.dp,vertical=9.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            Icon(Icons.Outlined.PhotoCamera,null,Modifier.size(16.dp),tint=s.white)
            Text("Cover",style=s.mini,color=s.white)
        }
        Box(Modifier.align(Alignment.BottomCenter).offset(y=42.dp)) {
            Row {
                Portrait(state,p.self,true)
                Portrait(state,p.other,true)
            }
            Art(Res.drawable.living_heart,Modifier.align(Alignment.BottomCenter).size(34.dp))
        }
    }
    Text(p.name.substringBefore(" ").ifBlank { "Me" }+" & "+name,style=s.name,textAlign=TextAlign.Center)
    val date=friendlyDate(c.anniversaryDate)
    Row(Modifier.clickable { section(CoupleSection.DATE) }.heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(Icons.Outlined.FavoriteBorder,null,Modifier.padding(end=5.dp).size(15.dp),tint=s.muted)
        Text(if(date==null) "Set our anniversary" else c.daysTogether?.let { "Day ${it+1} · " }.orEmpty()+"Together since $date",style=s.small,color=s.muted)
    }
    PhraseBook(p,link)
    Spacer(Modifier.height(10.dp))
    LivingRow("Our next first",when {
        p.matches.isNotEmpty() -> firsts[p.matches.first()]?.first ?: "See what you both picked"
        p.resolved -> "No match this round. Pick again?"
        p.sealed -> "Your picks are sealed."
        else -> "Pick in secret. Reveal what you both want to try."
    },art=Res.drawable.living_match) { link.sheet("first") }
    if(p.phrases.isNotEmpty()) LivingRow("Add to our language","Save a phrase or a ritual",Icons.Outlined.Add) { link.sheet("new") }
    LivingRow("Where we began","Our two sides of the story",Icons.Outlined.FavoriteBorder) { section(CoupleSection.STORY) }
    LivingRow(if(c.song==null) "Choose our song" else "Our song",
        c.song?.let { listOf(it.title,it.artist).filter(String::isNotBlank).joinToString(" · ") } ?: "What takes you back?",
        art=Res.drawable.living_song) { section(CoupleSection.SONG) }
    HorizontalDivider(color=s.line)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text("We both love",Modifier.weight(1f),style=s.title)
        TextButton({ link.sheet("compare") }) { Text("Compare",color=s.coral) }
    }
    if (c.interests?.shared.isNullOrEmpty()) {
        LivingRow("Explore your interests","Find one you share",Icons.Outlined.FavoriteBorder) { link.sheet("compare") }
    } else Interests(c.interests.shared,link)
    LivingRow("Our plans","Open Plans",Icons.Outlined.DateRange) { link.open(PlansDestination()) }
    if(c.canViewMoments || c.visibleMomentCount>0) LivingRow("Our Moments","See what’s live today",Icons.Outlined.PhotoCamera) {
        link.open(MomentViewerDestination(coupleId=c.id))
    }
    LivingRow("Partner nickname",name,Icons.Outlined.Edit) { link.sheet("nick") }
    LivingRow("Profile sharing",if(c.publishedSections.isEmpty()) "Just us" else "Only approved sections are public",
        Icons.Outlined.Lock) { link.sheet("privacy") }
}

@Composable private fun PhraseBook(p:LivingProfile,link:LivingLink) {
    val s=livingStyle()
    val words=p.phrases
    var index by remember(words.firstOrNull()?.id) { mutableIntStateOf(0) }
    val i=index.coerceIn(0,words.lastIndex.coerceAtLeast(0))
    fun turn(delta:Int) { index=(index+delta+words.size)%words.size }
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
        Text("Our language",Modifier.weight(1f),style=s.title)
        if(words.size>1) {
            IconButton({ turn(-1) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft,"Previous phrase") }
            Text("${i+1} / ${words.size}",style=s.mini)
            IconButton({ turn(1) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,"Next phrase") }
        }
    }
    if(words.isEmpty()) {
        Column(Modifier.fillMaxWidth().background(s.wash,s.card).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Art(illustrations.first(),Modifier.size(80.dp))
            Text("What do only you two say?",style=s.title,textAlign=TextAlign.Center)
            Text("Save an inside joke or a phrase that means something different to you.",Modifier.padding(vertical=10.dp),style=s.body,textAlign=TextAlign.Center)
            Button({ link.sheet("new") }) { Text("Add a phrase") }
        }
        return
    }
    Box(Modifier.fillMaxWidth().shadow(3.dp,s.page).background(s.ribbon).padding(start=6.dp).background(s.wash)
        .pointerInput(words) {
            var distance=0f
            detectHorizontalDragGestures(onDragStart={distance=0f},onDragEnd={
                if(kotlin.math.abs(distance)>42.dp.toPx()) turn(if(distance<0) 1 else -1)
            }) { _,dx -> distance+=dx }
        }) {
        Crossfade(words[i]) { word ->
            Column(Modifier.padding(horizontal=14.dp)) {
                Row(Modifier.fillMaxWidth().clickable { link.sheet("story/"+word.id) }.padding(vertical=15.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("ONLY WE KNOW",style=s.kicker,color=s.coral)
                        Text(word.title,Modifier.padding(vertical=5.dp),style=s.title)
                        Text(word.meaning,style=s.small)
                    }
                    Art(illustrations.getOrElse(word.art){illustrations.first()},Modifier.size(88.dp))
                }
                HorizontalDivider(color=s.line)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                    Text("Say it in Chat",Modifier.weight(1f).clickable { link.chat(word.asQuestion()) }.padding(vertical=15.dp),style=s.mini)
                    Text("Our story  →",Modifier.weight(1f).clickable { link.sheet("story/"+word.id) }.padding(vertical=15.dp),style=s.mini,textAlign=TextAlign.End)
                }
            }
        }
    }
}
