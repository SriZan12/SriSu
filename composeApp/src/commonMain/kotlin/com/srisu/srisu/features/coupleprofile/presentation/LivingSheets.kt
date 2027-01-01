package com.srisu.srisu.features.coupleprofile.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.coupleprofile.data.*
import com.srisu.srisu.features.coupleprofile.navigation.*
import com.srisu.srisu.navigation.graph.*
import com.srisu.srisu.theme.livingStyle
import kotlinx.serialization.json.*
import org.jetbrains.compose.resources.DrawableResource
import srisu.composeapp.generated.resources.*
import androidx.compose.foundation.selection.toggleable
import com.srisu.srisu.components.DraftOutlinedTextField

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable internal fun ProfileSheet(
    id:String, p:LivingProfile, current:LivingProfile, name:String, state:LivingState,
    link:LivingLink, save:(JsonObject)->Unit, refresh:()->Unit
) {
    val s=livingStyle()
    val linked=p.couple!=null
    val kind=id.substringBefore("/")
    val key=id.substringAfter("/")
    val item=keepsakes.find { it.key==key }
    val detail=p.me.details[key]
    val phrase=p.phrases.find { it.id==key }
    val durationLabel=durations.keys
    var duration by remember { mutableStateOf(p.me.duration.takeIf { it in durationLabel } ?: "week") }
    var text by remember { mutableStateOf(when(kind) {
        "mine" -> detail?.text
        "wish" -> p.me.note
        "write" -> p.sent
        else -> null
    }.orEmpty()) }
    var shared by remember { mutableStateOf(detail?.shared == true) }
    var art by remember { mutableIntStateOf(0) }
    var meaning by remember { mutableStateOf("") }
    var origin by remember { mutableStateOf("") }
    val title=when(kind) {
        "wish" -> if(linked) "A note for $name" else "A note for later"
        "mine","theirs" -> item?.label.orEmpty()
        "preview","privacy" -> "Who can see this?"
        "write" -> "Something I notice"
        "letter" -> "Through $name’s eyes"
        "new" -> "Add to our language"
        "story" -> phrase?.title.orEmpty()
        "first" -> when { current.sealed -> "Your picks are sealed"; current.resolved && current.matches.isEmpty() -> "Different picks"; else -> "Our next first" }
        "compare" -> "Our interests"
        "interest" -> key
        "history" -> "Edit history"
        "photo" -> "Only me"
        "nick" -> "Partner nickname"
        "find" -> "Find Partner visibility"
        "bio" -> "About $name"
        "about" -> "About me"
        else -> "Our profile"
    }
    fun send(action:String, fields:JsonObjectBuilder.()->Unit) = save(p.edit(action,buildJsonObject(fields)))
    fun note(value:String)=send("note") { put("text",value.trim()); put("duration",duration) }
    fun keep(value:String)=send("detail") { put("key",key); put("text",value.trim()); put("share",shared) }
    fun letter(value:String)=send("letter") { put("text",value.trim()) }
    fun section(page:CoupleSection) = link.open(CoupleProfileDestination(p.couple?.id,page))
    ModalBottomSheet(onDismissRequest={ if(!state.saving) link.sheet("") },
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=s.paper,contentColor=s.ink) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(start=20.dp,end=20.dp,bottom=22.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(title,style=s.name)
            if(state.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(state.error!=null) Text(state.error,color=MaterialTheme.colorScheme.error)
            when(kind) {
                "wish" -> {
                    Entry("Something I’d love you to ask or do",text,125) { text=it }
                    Text("Show for",style=s.label)
                    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        durations.forEach { (key,label) ->
                            FilterChip(duration==key,{ duration=key },{ Text(label,style=s.small) },
                                colors=FilterChipDefaults.filterChipColors(selectedContainerColor=s.mint,selectedLabelColor=s.green))
                        }
                    }
                    val time=when(duration) { "tonight"->12; "today"->24; else->168 }
                    Text((if(linked) "Only you and $name can see this." else "Only you can see this draft.")+" Expires in $time hours.",style=s.small)
                    MainAction(if(linked) "Share with $name" else "Save draft",!state.saving && text.isNotBlank()) { note(text) }
                    if(p.me.note.isNotEmpty()) RemoveAction("Remove note") { note("") }
                }
                "mine" -> if(item!=null) {
                    Art(item.art,Modifier.align(Alignment.CenterHorizontally).size(90.dp))
                    Entry(item.prompt,text,160) { text=it }
                    if(linked) Row(Modifier.fillMaxWidth().toggleable(shared,role=Role.Checkbox) { shared=it }.heightIn(min=48.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(shared,null)
                        Text("Share with $name",Modifier.padding(start=12.dp),style=s.label)
                    } else Text("Private draft",style=s.small)
                    MainAction("Save",!state.saving && text.isNotBlank()) { keep(text) }
                    if(detail!=null) RemoveAction("Remove detail") { keep("") }
                }
                "theirs" -> if(item!=null) {
                    val value=current.partner?.details?.get(key)
                    if(value!=null) {
                        Slip(item.art,value.text)
                        Text("Only you two",style=s.small)
                        MainAction("Write to $name") {
                            link.chat(when(key) {
                                "usual" -> "Want your usual?"
                                "comfort" -> "What would feel good right now?"
                                else -> ""
                            })
                        }
                    } else Text("This detail is no longer shared.")
                }
                "preview" -> {
                    if(linked) {
                        Text("$name can see",style=s.label)
                        val visible=current.me.details.filterValues { it.shared }
                        if(current.me.note.isNotEmpty()) Slip(Res.drawable.living_mail,current.me.note)
                        if(visible.isEmpty() && current.me.note.isEmpty()) Text("No little things or notes shared.",style=s.body)
                        for(item in keepsakes) visible[item.key]?.let { Slip(item.art,it.text) }
                    } else Text("Your drafts stay private when you connect.")
                    Text("Little things, notes and letters never appear in Find Partner or on your public couple page.",style=s.small)
                    LivingRow("Find Partner visibility",icon=Icons.Outlined.Visibility) { link.sheet("find") }
                }
                "letter" -> p.received?.let { msg ->
                    Slip(Res.drawable.living_mail,msg.text+"\n— $name")
                    Text("Only you and $name can read this.",style=s.small)
                    MainAction("Write one back") { link.sheet("write") }
                    RemoveAction("Hide from my profile") { send("hide") { put("id",msg.id) } }
                }
                "write" -> {
                    Entry("A little thing $name does",text,240) { text=it }
                    Text("This note appears on $name’s personal page. Only you two can read it.",style=s.small)
                    MainAction(if(p.sent.isEmpty()) "Leave a note" else "Update note",
                        text.isNotBlank() && text.trim()!=p.sent && !state.saving) { letter(text) }
                    if(p.sent.isNotEmpty()) RemoveAction("Remove my note") { letter("") }
                }
                "new" -> {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        illustrations.forEachIndexed { i,image ->
                            val selected=art==i
                            Art(image,Modifier.weight(1f).height(80.dp).clip(s.card)
                                .then(if(selected) Modifier.border(2.dp,s.coral,s.card) else Modifier)
                                .semantics { this.selected=selected }.clickable { art=i }.padding(6.dp),listOf("Walk","Radio","Momos")[i])
                        }
                    }
                    Entry("A phrase only we understand",text,45) { text=it }
                    Entry("What we mean",meaning,110) { meaning=it }
                    Entry("Where it came from",origin,200) { origin=it }
                    Text("Just between you two. You can remove your entry later.",style=s.small)
                    MainAction("Add for us",!state.saving && listOf(text,meaning,origin).all { it.isNotBlank() } && p.phrases.size<100) {
                        send("phrase") { put("title",text.trim()); put("meaning",meaning.trim()); put("origin",origin.trim()); put("art",art) }
                    }
                    if(p.phrases.size>=100) Text("Your book is full. Remove a phrase to add another.")
                }
                "story" -> if(phrase!=null) {
                    Slip(illustrations.getOrElse(phrase.art){illustrations.first()},phrase.meaning)
                    Text("How it started",style=s.title)
                    Text(phrase.origin,style=s.body)
                    Text("Only you two",style=s.small)
                    MainAction("Make a date of it") { link.plan(phrase.title) }
                    TextButton({ link.chat(phrase.asQuestion()) },Modifier.fillMaxWidth()) { Text("Say it in Chat") }
                    if(phrase.author==p.account) RemoveAction("Remove my phrase") { send("remove") { put("id",phrase.id) } }
                }
                "first" -> FirstSheet(current,state,link,save,refresh)
                "compare" -> {
                    val partnerLikes=p.couple?.interests?.partner.orEmpty()
                    val common=p.couple?.interests?.shared.orEmpty()
                    listOf("We both love" to common,"Only on your list" to (p.interests-common.toSet()),
                        "Only on $name’s list" to (partnerLikes-common.toSet())).forEach { (group,likes) ->
                        Text(group,style=s.label)
                        Text(likes.joinToString(" · ").ifEmpty { "Nothing here yet" },style=s.body)
                    }
                    MainAction("Edit my interests") { link.open(ProfileNav.EditProfileDetails) }
                }
                "interest" -> {
                    val idea=interestDate(key)
                    Slip(interestImage(key),if (key in p.couple?.interests?.shared.orEmpty()) "You both love this" else "One of your interests")
                    if (linked) {
                        Text(idea,style=s.title)
                        MainAction("Plan a date") { link.plan(idea) }
                    } else MainAction("Edit interests") { link.open(ProfileNav.EditProfileDetails) }
                }
                "history" -> ProfileHistory(current,link)
                "photo" -> current.album.getOrNull(key.toIntOrNull() ?: -1)?.let { url ->
                    AlbumPhoto(url,link,Modifier.fillMaxWidth().aspectRatio(1f).clip(s.card),full=true)
                    MainAction("Manage private photos") { link.open(ProfileNav.EditProfileDetails) }
                }
                "nick" -> p.couple?.let { CoupleProfileNickname(it.id) }
                "find","about","bio" -> {
                    val find=kind=="find"
                    val his=kind=="bio"
                    var asPartner by remember { mutableStateOf(false) }
                    if(find && linked) {
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            FilterChip(!asPartner,{ asPartner=false },{Text("Find Partner")})
                            FilterChip(asPartner,{ asPartner=true },{Text("Partner")})
                        }
                    }
                    if(find) {
                        val portrait=p.self?.photoUrl
                        if (portrait!=null) ProtectedImage(state.images[portrait],"Portrait",Modifier.size(76.dp).clip(CircleShape),avatar=true)
                        else if (p.portrait!=null) coil3.compose.AsyncImage(p.portrait,"Portrait",Modifier.size(76.dp).clip(CircleShape),contentScale=ContentScale.Crop)
                        Text(p.name+" · @"+p.username,style=s.label)
                        Text(when {
                            asPartner -> "Your linked partner also sees your bio, interests and the little things you share."
                            p.findDetails -> "Search by phone number also shows your bio and interests."
                            else -> "Search by phone number shows your portrait, name and username."
                        },style=s.body)
                    }
                    if(!find || p.findDetails || asPartner) {
                        Text((if(his) p.partnerBio else p.bio).ifBlank { "No bio yet." },style=s.body)
                        Text("Interests",style=s.label)
                        val interests=if(his) p.couple?.interests?.partner.orEmpty() else p.interests
                        if(!his && !find && interests.isNotEmpty()) Interests(interests,link)
                        else Text(interests.joinToString(" · ").ifEmpty { "No interests yet." },style=s.body)
                    }
                    if(!his) {
                        if (!find) {
                            Text("My photos · Only me",style=s.label)
                            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                current.album.forEachIndexed { i,url ->
                                    AlbumPhoto(url,link,Modifier.size(78.dp).clip(s.card).clickable { link.sheet("photo/$i") })
                                }
                                IconButton({link.open(ProfileNav.EditProfileDetails)},Modifier.size(78.dp).background(s.wash,s.card)) {
                                    Icon(Icons.Outlined.Add,"Manage photos")
                                }
                            }
                        }
                        Text("Extra photos stay out of Find Partner.",style=s.small)
                        MainAction(if(find) "Edit visibility" else "Edit details and private photos") { link.open(ProfileNav.EditProfileDetails) }
                    } else MainAction("Compare interests") { link.sheet("compare") }
                }
                "options","privacy" -> {
                    Text("Notes, little things, letters, our language and secret picks never appear on the public page.",style=s.body)
                    if(kind=="options") {
                        LivingRow("Change cover",icon=Icons.Outlined.PhotoCamera) { section(CoupleSection.COVER) }
                        LivingRow("Together since",icon=Icons.Outlined.DateRange) { section(CoupleSection.DATE) }
                        LivingRow("Edit history","Who changed what",Icons.Outlined.History) { link.sheet("history") }
                        LivingRow("Partner nickname",icon=Icons.Outlined.Edit) { link.sheet("nick") }
                    }
                    LivingRow("Profile sharing",if(p.couple?.publishedSections.isNullOrEmpty()) "Just us" else "Review public sections",Icons.Outlined.Lock) { section(CoupleSection.SHARING) }
                    LivingRow("View as a visitor",icon=Icons.Outlined.Visibility) { section(CoupleSection.PREVIEW) }
                    if(kind=="options") LivingRow("Settings",icon=Icons.Outlined.Settings) { link.open(ProfileNav.Settings) }
                }
            }
            if(state.error!=null) TextButton({link.sheet("");refresh()}) { Text("Reload profile") }
        }
    }
}

@Composable private fun Entry(label:String,value:String,limit:Int,change:(String)->Unit) {
    DraftOutlinedTextField(value,change,Modifier.fillMaxWidth(),label={Text(label)},maxLines=5,maxLength=limit,shape=livingStyle().card)
}

@Composable private fun MainAction(label:String,enabled:Boolean=true,click:()->Unit) {
    val s=livingStyle()
    Button(click,Modifier.fillMaxWidth().heightIn(min=48.dp),enabled=enabled,colors=ButtonDefaults.buttonColors(containerColor=s.ink,contentColor=s.paper)) {
        Text(label,style=s.label)
    }
}

@Composable private fun RemoveAction(label:String,click:()->Unit) {
    var confirm by remember { mutableStateOf(false) }
    TextButton({confirm=true},Modifier.fillMaxWidth()) { Text(label,color=MaterialTheme.colorScheme.error) }
    if(confirm) AlertDialog(onDismissRequest={confirm=false}, title={Text("$label?")},
        confirmButton={TextButton({confirm=false; click()}) {Text(label)}},
        dismissButton={TextButton({confirm=false}) { Text("Cancel") }})
}

@Composable private fun Slip(art:DrawableResource,message:String) {
    val s=livingStyle()
    Row(Modifier.fillMaxWidth().background(s.wash,s.card).padding(14.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Art(art,Modifier.size(66.dp))
        Text(message,Modifier.weight(1f),style=s.label)
    }
}

@Composable private fun FirstSheet(p:LivingProfile,state:LivingState,link:LivingLink,save:(JsonObject)->Unit,refresh:()->Unit) {
    val s=livingStyle()
    val ready=!state.saving && !state.loading
    fun submit(action:String,values:JsonObject=buildJsonObject {})=save(p.edit(action,values))
    when {
        p.resolved -> {
            if(p.matches.isEmpty()) {
                Slip(Res.drawable.living_match,"No overlap this time.")
                Text("Your choices stay private. You can try again another day.")
            } else {
                Text("You both picked",style=s.label)
                p.matches.forEach { id -> firsts[id]?.let { (title,art) ->
                    LivingRow(title,"Suggest in Plans",art=art) { link.plan(title) }
                } }
                Text("Only matches are shown. Other picks stay private.",style=s.small)
            }
            RemoveAction(if(p.matches.isEmpty()) "Pick again" else "Start a new round") { submit("restart") }
        }
        p.sealed -> {
            Slip(Res.drawable.living_mail,"Waiting for your partner")
            Text("Nothing is revealed unless you both choose it. No reminders are sent.")
            MainAction("Check for a match",ready,refresh)
            RemoveAction("Withdraw my picks") { submit("withdraw") }
        }
        else -> {
            var picks by remember(p.roundId) { mutableStateOf(setOf<String>()) }
            Text("Choose one or two things you’ve never done together. Only matches will be revealed.",style=s.body)
            firsts.forEach { (id,idea) ->
                val picked=id in picks
                val enabled=picked || picks.size<2
                Row(Modifier.fillMaxWidth().clip(s.card).background(if(picked) s.mint else s.wash)
                    .toggleable(picked,enabled,role=Role.Checkbox) { picks=if(it) picks+id else picks-id }
                    .padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Art(idea.second,Modifier.size(48.dp))
                    Text(idea.first,Modifier.weight(1f),style=s.label)
                    Icon(if(picked) Icons.Outlined.Check else Icons.Outlined.Add,null,tint=if(enabled) s.ink else s.muted)
                }
            }
            MainAction("Seal my picks",ready && picks.isNotEmpty()) {
                submit("seal",buildJsonObject { putJsonArray("picks") { picks.forEach { add(it) } } })
            }
        }
    }
}
