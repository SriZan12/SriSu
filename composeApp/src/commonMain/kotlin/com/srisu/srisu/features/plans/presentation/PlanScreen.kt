package com.srisu.srisu.features.plans.presentation

import com.srisu.srisu.core.identity.partnerDisplayName

import com.srisu.srisu.theme.sriSuFilterChipColors

import com.srisu.srisu.components.NavigationBackButton
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextDecoration
import com.srisu.srisu.theme.PlanTicketStyle as Style
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.srisu.srisu.components.*
import com.srisu.srisu.features.chat.matrix.ChatPartnerIdentity
import com.srisu.srisu.features.chat.matrix.presentation.PartnerAvatar
import com.srisu.srisu.features.couplechat.presentation.ProtectConversation
import com.srisu.srisu.features.moments.presentation.MomentLifecycle
import com.srisu.srisu.features.moments.presentation.MomentError
import com.srisu.srisu.features.plans.data.*
import com.srisu.srisu.theme.*
import com.srisu.srisu.components.DraftOutlinedTextField
import kotlinx.datetime.*
import kotlinx.serialization.json.*
import kotlin.time.Clock
import kotlin.time.Instant
import org.koin.compose.viewmodel.koinViewModel

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable fun PlanScreen(id:Long?,onBack:()->Unit,onChat:()->Unit,onMoment:(Long)->Unit,vm:PlanViewModel=koinViewModel(),initialCreate:Boolean=false,initialInvitations:Boolean=false, initialIdea:String?=null, initialEdit:Boolean=false,profileTitle: ((Long?,Long?) -> String?)?=null,onConnect:(()->Unit)?=null) {
    val state by vm.state.collectAsStateWithLifecycle()
    val reminders by vm.reminders.state.collectAsStateWithLifecycle()
    var creationOpened by rememberSaveable {mutableStateOf(false)}
    LaunchedEffect(state.canAct) {if((initialCreate || initialIdea!=null || initialEdit) && state.canAct && !creationOpened) {
        creationOpened=true
        if(initialIdea!=null) vm.fromIdea(initialIdea) else {
            val title = if(initialCreate && state.draft==null) profileTitle?.invoke(state.account,state.home?.couple) else null
            vm.editPlan(change=initialEdit, suggestedTitle=title)
        }
    }}
    LaunchedEffect(id,initialInvitations) { vm.open(id,initialInvitations) };MomentLifecycle(vm::visible);ProtectConversation()
    var detailFromList by rememberSaveable { mutableStateOf(false) }
    val openedInside = id==null && !initialCreate && initialIdea==null
    LaunchedEffect(state.plan?.id) {
        if(openedInside && state.plan!=null) detailFromList=true
    }
    val back: () -> Unit = {
        if (detailFromList && !state.busy && state.pending == null) {
            vm.browse(); detailFromList = false
        } else if(state.plan==null && state.tab in listOf("ideas","calendar")) vm.browse("upcoming")
        else onBack()
    }
    BackHandler(enabled = (detailFromList || state.tab in listOf("ideas","calendar")) && !state.editing, onBack = back)
    val screens = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    if(state.editing && state.draft!=null) {
        BackHandler { if (!state.busy) vm.closeEditor() }
        PlanEditor(state,vm::edit,vm::save,vm::closeEditor,vm::discardDraft,vm::retry)
    } else screens.SaveableStateProvider("agenda") {
    PlanContent(state,reminders,back,onChat,onMoment,vm::retry,
        { if (!state.busy && state.pending == null) { vm.browse(it); detailFromList = false } },
        { if (!state.busy && state.pending == null) { detailFromList = true; vm.detail(it) } },vm::more,{vm.editPlan(it)},
        vm::resumeDraft,vm::action,vm::reminder,vm::calendar,vm::place,vm::publishCard,
        vm::selectDay,{vm.editPlan(day=it)},{vm.editPlan(repeat=it)},vm::updateIdea,vm::fromIdea,onConnect)
    }
}

internal fun planTime(value:String):String = runCatching {
    val d=Instant.parse(value).toLocalDateTime(TimeZone.currentSystemDefault())
    "${d.dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase)}, ${d.day} ${d.month.name.lowercase().take(3).replaceFirstChar(Char::uppercase)} ${d.year} · ${d.hour.toString().padStart(2,'0')}:${d.minute.toString().padStart(2,'0')}"
}.getOrDefault("Time unavailable")
internal fun planStatus(plan:Plan):String=when(plan.state) {
    "agreed"->"Both going";"invited"->"Waiting for a reply";"change_proposed"->"New details suggested"
    "cancelled"->"Cancelled";"declined"->"Not this time";"completed"->"Done together";else->"Time has passed"
}

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable internal fun PlanContent(state:PlanState,reminders:ReminderState,onBack:()->Unit,onChat:()->Unit,
    onMoment:(Long)->Unit,onRetry:()->Unit,onBrowse:(String)->Unit,onOpen:(Long)->Unit,onMore:()->Unit,
    onEdit:(Boolean)->Unit,onResumeDraft:()->Unit,onAction:(String,JsonObject)->Unit,onReminder:(Int?)->Unit,
    onCalendar:()->Unit,onPlace:()->Unit,onCard:()->Unit,
    selectDay:(LocalDate)->Unit={},createDay:(LocalDate)->Unit={},repeat:(Plan)->Unit={},
    updateIdea:(String,DateIdea?)->Unit={_,_->},convert:(String)->Unit={},onConnect:(()->Unit)?=null) {
    val space=MaterialTheme.spacing;val colors=MaterialTheme.colorScheme;val plan=state.plan
    val focus=LocalFocusManager.current;val keyboard=LocalSoftwareKeyboardController.current
    fun finishTyping() {focus.clearFocus();keyboard?.hide()}
    val upcomingScroll=rememberLazyListState()
    val invitationsScroll=rememberLazyListState()
    val pastScroll=rememberLazyListState()
    val detailScroll=rememberLazyListState()
    val calendarScroll=rememberLazyListState()
    val ideaScroll=rememberLazyListState()
    val scroll=if(plan!=null) detailScroll else when(state.tab) {
        "invitations" -> invitationsScroll
        "calendar" -> calendarScroll
        "ideas" -> ideaScroll
        "past" -> pastScroll
        else -> upcomingScroll
    }
    val snackbar=remember {SnackbarHostState()}
    LaunchedEffect(state.notice,state.editing) {if(!state.editing && state.notice!="Invitation sent") state.notice?.let {snackbar.showSnackbar(it,duration=SnackbarDuration.Long)}}
    LaunchedEffect(plan?.id) { if(plan!=null) detailScroll.scrollToItem(0) }
    var cancel by remember(plan?.id) { mutableStateOf(false) }
    var remove by remember(plan?.id) { mutableStateOf<String?>(null) }
    var itemText by rememberSaveable(plan?.id) { mutableStateOf("") }
    var assigned by rememberSaveable(plan?.id) { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable(plan?.id) { mutableStateOf(false) }
    var acknowledgedItem by remember(plan?.id) {mutableStateOf(state.addedItemRequest)}
    LaunchedEffect(state.addedItemRequest) {
        if(state.addedItemRequest!=acknowledgedItem) {itemText="";adding=false;assigned=null;acknowledgedItem=state.addedItemRequest}
    }
    fun act(action:String)=onAction(action,buildJsonObject {})
    var showSent by rememberSaveable(plan?.id) {mutableStateOf(state.notice=="Invitation sent")}
    LaunchedEffect(state.notice,plan?.id) { if(state.notice=="Invitation sent") showSent=true }
    var menu by remember(plan?.id) { mutableStateOf(false) }
    var calendarCopy by remember(plan?.id) {mutableStateOf(false)}
    var alarm by remember(plan?.id) { mutableStateOf(false) }
    val selected=reminders.choices.firstOrNull {it.plan==plan?.id}?.minutes
    val inCalendar=state.tab=="calendar"
    val title=when {
        plan==null -> if(state.tab=="ideas") "Shared ideas" else "Our plans"
        plan.change!=null -> "Change request"
        plan.ended -> planStatus(plan)
        plan.response!="yes" -> "Invitation"
        else -> "Our date"
    }
    val t=MaterialTheme.typography
    Scaffold(modifier=Modifier.imePadding(),containerColor=colors.surface,snackbarHost={SnackbarHost(snackbar)},topBar={
        CenterAlignedTopAppBar(title={Text(title,style=t.titleLarge)},navigationIcon={NavigationBackButton(onBack)},
            actions={
                if(plan==null) {
                    if(state.tab!="ideas") IconButton({
                        if(inCalendar) onBrowse("upcoming") else selectDay(state.selectedDay ?: today())
                    },enabled=state.canAct && state.home?.couple!=null) {
                        if(inCalendar) Icon(Icons.Outlined.List,"Show agenda")
                        else Icon(Icons.Outlined.CalendarMonth,"Circle a day")
                    }
                } else Box {
                    IconButton({menu=true}) {Icon(Icons.Outlined.MoreHoriz,"Plan options")}
                    DropdownMenu(menu,{menu=false}) {
                        DropdownMenuItem({Text("Plan something similar")},{menu=false;repeat(plan)},enabled=state.canAct)
                        DropdownMenuItem({Text("All plans")},{menu=false;onBrowse("upcoming")})
                        if(plan.allows("propose",state.account)) DropdownMenuItem({Text("Suggest a change")},{menu=false;onEdit(true)},enabled=state.canAct)
                        if(plan.allows("cancel",state.account)) DropdownMenuItem({Text("Cancel plan",color=colors.error)},{menu=false;cancel=true},enabled=state.canAct)
                        DropdownMenuItem({Text("Refresh")},{menu=false;onRetry()},enabled=!state.busy)
                    }
                }
            },colors=TopAppBarDefaults.topAppBarColors(containerColor=colors.surface))
    },bottomBar={
        if(state.home?.couple!=null && state.pending==null && state.fresh) {
            if(plan==null) PlanBar {
                if(state.tab!="ideas") PlanPill("Ideas",{onBrowse("ideas")},Modifier.weight(1f),Icons.Outlined.AutoAwesome,false,state.canAct)
                PlanPill("Plan a date",{
                    val day=state.selectedDay
                    if(inCalendar && day!=null && day>=today()) createDay(day) else onEdit(false)
                },Modifier.weight(1.3f),Icons.Outlined.Add,enabled=state.canAct)
            } else PlanActions(state,::act,{onEdit(true)},onChat,{calendarCopy=true},onMoment,{repeat(plan)},onCard)
        }
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),contentAlignment=Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max=596.dp).fillMaxSize(),state=scroll,
            contentPadding=PaddingValues(start=18.dp,end=18.dp,top=6.dp,bottom=24.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(state.loading || state.busy) item("loading") {LinearProgressIndicator(Modifier.fillMaxWidth().semantics {contentDescription="Updating Plans"})}
            state.error?.let { item("error") {MomentError(it,onRetry)} }
            if(state.pending!=null) item("pending") {PlanSurface {
                Text("Checking your last action",style=MaterialTheme.typography.titleMedium)
                Text("It may already be saved. Retry checks the same request.",style=MaterialTheme.typography.bodyMedium)
                SriSuButton("Check and retry",onRetry,enabled=!state.busy)
            } }
            if(!state.loading && state.home?.couple==null && state.error==null) item("unpaired") {
                Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    androidx.compose.foundation.Image(org.jetbrains.compose.resources.painterResource(DateScene.Walk.image),null,
                        Modifier.fillMaxWidth().aspectRatio(360f/170).clip(Style.ticket))
                    Text("Someone to plan with",style=t.headlineMedium)
                    Text("Connect with your partner to share ideas and choose a date together.")
                    if(onConnect!=null) PlanPill("Find partner",onConnect,Modifier.fillMaxWidth())
                }
            }
            else if(plan==null && state.home?.couple!=null) {
                agenda(state,onBrowse,onOpen,onMore,onResumeDraft,selectDay,createDay,updateIdea,convert)
            } else if(plan!=null) {
                item("ticket") { Ticket(plan,state,tag=plan.startsAt.localDateTime().date.shortDate()) }
                if(plan.change!=null) item("compare") {CompareDates(plan,state)}
                state.cardError?.let {item("cardError") {Text(it,color=colors.error)}}
                if(plan.responseNote.isNotBlank()) item {Text(plan.responseNote)}
                if(plan.timeZone.isNotBlank() && plan.timeZone!=TimeZone.currentSystemDefault().id) item {
                    Text("Shown in ${TimeZone.currentSystemDefault().id} · Planned in ${plan.timeZone}",style=t.bodySmall,color=colors.onSurfaceVariant)
                }
                item("details") {
                    Column {
                        if(plan.place.isNotBlank()) {
                            PlanLine(plan.place,if(plan.place.startsWith("https://")) "Open video link" else "Open in Maps",onPlace,icon=Icons.Outlined.Place)
                            HorizontalDivider(color=colors.outlineVariant.copy(alpha=.5f))
                        }
                        if(plan.response=="yes" && !plan.ended && plan.instant>Clock.System.now()) {
                            val label=reminderTimes.firstOrNull {it.first==selected}?.second ?: "Off"
                            val hint=when {
                                selected==null -> "Off · On this phone"
                                reminders.permission=="denied" -> "Notifications are disabled"
                                plan.id in reminders.scheduled -> "$label before · On this phone"
                                plan.instant.toEpochMilliseconds()-selected*60_000L<=Clock.System.now().toEpochMilliseconds() -> "Reminder time passed"
                                else -> "Not scheduled yet"
                            }
                            PlanLine("Remind me",hint,{if(state.fresh)alarm=true},icon=Icons.Outlined.NotificationsNone)
                            reminders.error?.let {Text(it,color=colors.error,style=t.bodySmall)}
                        }
                        if(plan.change!=null || plan.response!="yes" || plan.ended) {
                            PlanLine("Talk about it","Open your chat with ${state.partnerLabel()}",onChat,icon=Icons.Outlined.ChatBubbleOutline)
                        }
                    }
                }
                if(plan.response=="yes" && !plan.ended) {
                    item("bring") {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("Bring along",Modifier.weight(1f),style=t.titleMedium)
                            TextButton({adding=!adding},enabled=state.canAct && plan.checklist.size<30) {
                                Text(if(adding)"Close" else "+  Add",color=Style.accent(colors))
                            }
                        }
                        if(plan.checklist.isEmpty() && !adding) Text("Add something either of you can bring.",style=t.bodyMedium,color=colors.onSurfaceVariant)
                    }
                    if(adding) item("add") { Column {
                        OutlinedTextField(itemText,{if(it.length<=120)itemText=it},label={Text("Add something to bring")},modifier=Modifier.fillMaxWidth(),enabled=state.canAct,
                            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={finishTyping()}),maxLines=3)
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(space.small)) {
                            FilterChip(assigned==null,{assigned=null},label={Text("Either of us")}, colors = sriSuFilterChipColors())
                            state.home?.members.orEmpty().forEach {m->FilterChip(assigned==m.id,{assigned=m.id},label={Text(partnerDisplayName(m.id,m.name,state.home?.couple))}, colors = sriSuFilterChipColors())}
                        }
                        TextButton(onClick={finishTyping();onAction("add_item",buildJsonObject {put("text",itemText.trim());put("assigned_to",assigned)})},enabled=state.canAct && itemText.isNotBlank()) {Icon(Icons.Outlined.Add,null);Text("Add item")}
                    } }
                    items(plan.checklist,key={it.id}) { item ->
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            IconToggleButton(item.checked,{value->onAction("set_item",buildJsonObject {put("item_id",item.id);put("checked",value)})},
                                enabled=state.canAct,modifier=Modifier.semantics {contentDescription=item.text}) {
                                Icon(if(item.checked)Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    null,tint=if(item.checked)Style.ready else colors.onSurfaceVariant)
                            }
                            Text(item.text,Modifier.weight(1f),style=t.bodyMedium,
                                textDecoration=if(item.checked)TextDecoration.LineThrough else null)
                            state.home?.members?.find {it.id==item.assignedTo}?.let {PlanFace(it,plan.couple)}
                            IconButton({remove=item.id},enabled=state.canAct) {Icon(Icons.Outlined.Close,"Remove ${item.text}",Modifier.size(18.dp))}
                        }
                    }
                }
                if(plan.state=="completed") item {
                    Column {
                        Text("Marked done by "+(if(plan.completedBy==state.account)"you" else state.partnerLabel()),style=t.titleMedium)
                        plan.checklist.forEach {Text("${if(it.checked)"Ready" else "Not checked"} · ${it.text}")}
                        Text("Your Moment starts blank. You choose what to share.",style=t.bodyMedium)
                    }
                }
                item("actions") {Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.fillMaxWidth()) {
                    if(plan.creator==state.account && !plan.ended && plan.response!="yes" && plan.cardEventId.isBlank())
                        TextButton(onClick=onCard,enabled=!state.cardBusy && state.fresh) {Text(if(state.cardBusy)"Sending invitation…" else "Send invitation to chat")}
                    if(plan.allows("decline",state.account) && plan.change==null)
                        TextButton({act("decline")},enabled=state.canAct) {Text("Can’t this time")}
                    if(plan.allows("propose",state.account) && (plan.response=="yes" || plan.change!=null))
                        TextButton({onEdit(true)},enabled=state.canAct) {Text(if(plan.change==null)"Change time or place" else "Edit my suggestion",color=Style.accent(colors))}
                    if(plan.allows("cancel",state.account)) TextButton({cancel=true},enabled=state.canAct) {Text("Cancel plan",color=colors.error)}
                }}
            }
        }
        }
    }
    if(showSent && plan!=null && plan.state=="invited" && state.cardError==null) {
        ModalBottomSheet(onDismissRequest={showSent=false}) {
            Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("Invitation sent",style=t.titleLarge)
                Text("${state.partnerLabel()} can respond in Plans or Chat.")
                PlanPill("See it in Chat",{showSent=false;onChat()},Modifier.fillMaxWidth(),Icons.Outlined.ChatBubbleOutline,enabled=plan.cardEventId.isNotBlank())
                PlanPill("View invitation",{showSent=false},Modifier.fillMaxWidth(),primary=false)
            }
        }
    }
    if(calendarCopy && plan!=null && !plan.ended && plan.response=="yes")
        AlertDialog(onDismissRequest={calendarCopy=false},title={Text("Add to calendar?")},
            text={Text("Your calendar will open for review. A saved copy won’t follow later changes in SriSu.")},
            confirmButton={TextButton({calendarCopy=false;onCalendar()},enabled=state.canAct){Text("Open calendar")}},
            dismissButton={TextButton({calendarCopy=false}){Text("Cancel")}})
    if(alarm && plan!=null && !plan.ended && plan.response=="yes")
        ReminderSheet(plan,selected,reminders,onReminder){alarm=false}
    if(cancel) AlertDialog(onDismissRequest={cancel=false},title={Text("Cancel this plan?")},text={Text("Both of you will see it as cancelled. It stays in Past.")},confirmButton={TextButton(onClick={cancel=false;act("cancel")}) {Text("Cancel plan")}},dismissButton={TextButton(onClick={cancel=false}) {Text("Keep plan")}})
    remove?.let {id->AlertDialog(onDismissRequest={remove=null},title={Text("Remove this checklist item?")},confirmButton={TextButton(onClick={remove=null;onAction("remove_item",buildJsonObject {put("item_id",id)})}) {Text("Remove")}},dismissButton={TextButton(onClick={remove=null}) {Text("Keep")}})}
}

@Composable internal fun PlanSurface(content:@Composable ColumnScope.()->Unit) {
    Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(MaterialTheme.spacing.medium),verticalArrangement=Arrangement.spacedBy(MaterialTheme.spacing.small),content=content)
    }
}
@Composable internal fun PlanSummary(plan:Plan,onOpen:()->Unit) {
    Surface(onClick=onOpen,shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(MaterialTheme.spacing.medium),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(MaterialTheme.spacing.medium)) {
            PlanDateTile(plan.startsAt)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(MaterialTheme.spacing.tiny)) {
                Text(plan.title,style=MaterialTheme.typography.titleMedium)
                Text(planTime(plan.startsAt),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text(planStatus(plan),style=MaterialTheme.typography.labelMedium)
            }
            Icon(Icons.AutoMirrored.Outlined.ArrowForward,null)
        }
    }
}
@Composable internal fun PlanDateTile(value:String) {
    val date=runCatching {Instant.parse(value).toLocalDateTime(TimeZone.currentSystemDefault()).date}.getOrNull()
    Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(horizontal=MaterialTheme.spacing.medium,vertical=MaterialTheme.spacing.small),horizontalAlignment=Alignment.CenterHorizontally) {
            Text(date?.month?.name?.take(3) ?: "—",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.planner)
            Text(date?.day?.toString() ?: "—",style=MaterialTheme.typography.headlineMedium)
            Text(date?.dayOfWeek?.name?.take(3)?.lowercase()?.replaceFirstChar(Char::uppercase).orEmpty(),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
