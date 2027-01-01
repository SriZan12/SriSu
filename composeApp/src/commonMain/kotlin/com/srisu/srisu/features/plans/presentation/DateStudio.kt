package com.srisu.srisu.features.plans.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.plans.data.*
import com.srisu.srisu.theme.PlanTicketStyle as Style
import kotlinx.datetime.*
import kotlin.time.Clock
import kotlin.time.Instant
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.input.key.*
import com.srisu.srisu.components.*
import kotlinx.coroutines.launch

internal fun dateShortcuts(today: LocalDate): List<Pair<String, Int>> {
    val saturday = (DayOfWeek.SATURDAY.isoDayNumber - today.dayOfWeek.isoDayNumber + 7) % 7
    return listOf("Today" to 0, "Tomorrow" to 1, "Next Sat" to if (saturday == 0) 7 else saturday)
        .distinctBy { it.second }
}

@Composable private fun StudioField(label:String, value:String, change:(String)->Unit, limit:Int,
    enabled:Boolean, ime:ImeAction, onAdvance:()->Unit, modifier:Modifier=Modifier, hint:String="") {
    val editor=rememberDraftEditor(value)
    val c=MaterialTheme.colorScheme
    Text(label,style=MaterialTheme.typography.labelLarge)
    BasicTextField(editor.value,{ if(it.text.length<=limit && editor.edit(it)) change(it.text) },
        modifier.fillMaxWidth().padding(top=5.dp).clip(Style.tile).background(c.surfaceContainer)
            .heightIn(min=48.dp).semantics {contentDescription=label}
            .onPreviewKeyEvent { event ->
                val advance = event.key == Key.Enter || event.key == Key.NumPadEnter ||
                    (event.key == Key.Tab && !event.isShiftPressed)
                if (enabled && advance && event.type == KeyEventType.KeyDown) {
                    onAdvance()
                    true
                } else false
            },
        enabled=enabled,maxLines=3,keyboardOptions=KeyboardOptions(imeAction=ime),
        keyboardActions=KeyboardActions(onNext={onAdvance()}, onDone={onAdvance()}),
        textStyle=MaterialTheme.typography.bodyLarge.copy(color=c.onSurface),
        cursorBrush=androidx.compose.ui.graphics.SolidColor(c.onSurface),
        decorationBox={field->Box(Modifier.padding(horizontal=14.dp,vertical=10.dp),contentAlignment=Alignment.CenterStart) {
            if(editor.value.text.isEmpty()) Text(hint,color=c.onSurfaceVariant)
            field()
        }})
}

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable internal fun PlanEditor(state:PlanState,onEdit:(PlanDraft)->Unit,onSave:()->Unit,onClose:()->Unit,onDiscard:()->Unit,onRetry:()->Unit) {
    val draft=state.draft ?: return
    val placeFocus=remember {FocusRequester()}
    var datePicker by remember {mutableStateOf(false)}
    var timePicker by remember {mutableStateOf(false)}
    var discard by remember {mutableStateOf(false)}
    var dateError by remember {mutableStateOf<String?>(null)}
    val zone=runCatching {TimeZone.of(draft.timeZone)}.getOrDefault(TimeZone.currentSystemDefault())
    val now=Clock.System.now().toLocalDateTime(zone)
    val current=runCatching {Instant.parse(draft.startsAt).toLocalDateTime(zone)}.getOrNull() ?: now
    fun setDate(date:LocalDate,time:LocalTime) {
        val local=LocalDateTime(date,time)
        val instant=local.toInstant(zone)
        if(instant.toLocalDateTime(zone)!=local) {dateError="That time doesn’t exist because the clocks change.";return}
        dateError=null
        onEdit(draft.copy(startsAt=instant.toString()))
    }
    val scenes=DateScene.entries
    val pager=rememberPagerState(initialPage=dateScene(draft.artwork,draft.title).ordinal){scenes.size}
    val scope=rememberCoroutineScope()
    val partner=state.partnerLabel()
    val c=MaterialTheme.colorScheme
    val t=MaterialTheme.typography
    val canEdit=!state.busy && state.pending==null
    fun move(delta:Int) {scope.launch {pager.animateScrollToPage((pager.currentPage+delta+scenes.size)%scenes.size)}}
    LaunchedEffect(pager.settledPage) {
        val old=dateScene(draft.artwork,draft.title)
        val scene=scenes[pager.settledPage]
        if(scene!=old && canEdit) {
            val automatic=draft.planId==null && draft.ideaId==null
            val start=if(automatic && current.time==old.time)
                LocalDateTime(current.date,scene.time).toInstant(zone).toString() else draft.startsAt
            onEdit(draft.copy(artwork=scene.key,startsAt=start,title=if(automatic && draft.title==old.title)scene.title else draft.title))
        }
    }
    Box(Modifier.fillMaxSize()) {
        Surface(Modifier.fillMaxSize(),color=c.surface) {
            val focus=LocalFocusManager.current
            val keyboard=LocalSoftwareKeyboardController.current
            fun finishTyping() {focus.clearFocus();keyboard?.hide()}
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding(),horizontalAlignment=Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max=596.dp).fillMaxWidth().heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically) {
                    NavigationBackButton(onClose,enabled=!state.busy,label="Save draft and close")
                    Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                        Text(if(draft.planId==null)"Plan a date" else "Suggest a change",style=t.titleLarge)
                    }
                    IconButton({move((1 until scenes.size).random())},enabled=canEdit) {Icon(Icons.Outlined.AutoAwesome,"Surprise me")}
                }
                Column(Modifier.weight(1f).widthIn(max=596.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal=18.dp,vertical=6.dp)) {
                    Box(Modifier.fillMaxWidth().clip(Style.ticket)) {
                        HorizontalPager(pager,userScrollEnabled=canEdit,modifier=Modifier.fillMaxWidth().aspectRatio(360f/170)) {
                            Image(painterResource(scenes[it].image),scenes[it].key.cap()+" illustration",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                        }
                        PlanTag("For $partner",Icons.Outlined.MailOutline)
                        listOf(-1,1).forEach { dir ->
                            val left=dir<0
                            IconButton({move(dir)},Modifier.align(if(left)Alignment.CenterStart else Alignment.CenterEnd)
                                .padding(horizontal=10.dp).background(Style.tag.copy(alpha=.92f),CircleShape),enabled=canEdit) {
                                Icon(if(left) Icons.Outlined.ChevronLeft else Icons.Outlined.ChevronRight,
                                    if(left)"Previous illustration" else "Next illustration",tint=Style.ink)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(5.dp,Alignment.CenterHorizontally)) {
                        scenes.indices.forEach { index ->
                            val selected=pager.currentPage==index
                            Box(Modifier.size(if(selected)18.dp else 6.dp,6.dp).background(if(selected)c.primary else c.outlineVariant,CircleShape))
                        }
                    }
                    StudioField("What shall we do?",draft.title,{onEdit(draft.copy(title=it))},120,canEdit,ImeAction.Next,
                        {placeFocus.requestFocus()})
                    Spacer(Modifier.height(10.dp))
                    @Composable fun control(label:String,value:String,icon:ImageVector,click:()->Unit,modifier:Modifier) {
                        Column(modifier) {
                            Text(label,style=t.labelLarge)
                            Row(Modifier.padding(top=5.dp).clip(Style.tile).background(c.surfaceContainer)
                                .clickable(enabled=canEdit,onClick=click).heightIn(min=48.dp).padding(horizontal=12.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Text(value,Modifier.weight(1f),style=t.bodyLarge)
                                Icon(icon,label,Modifier.size(17.dp))
                            }
                        }
                    }
                    val day=if(draft.startsAt.isBlank()) "Choose a date" else "${current.month.name.take(3).cap()} ${current.day}, ${current.year}"
                    val time=if(draft.startsAt.isBlank())"Choose a time" else current.time.clockTime()
                    val large=LocalDensity.current.fontScale>1.25f
                    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                        val size=if(large)Modifier.fillMaxWidth() else Modifier.weight(1f)
                        control("Day",day,Icons.Outlined.CalendarMonth,{finishTyping();datePicker=true},size)
                        control("Time",time,Icons.Outlined.Schedule,{finishTyping();timePicker=true},size)
                    }
                    FlowRow(Modifier.padding(vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        dateShortcuts(now.date).forEach { (title,offset) ->
                            val date=now.date.plus(offset,DateTimeUnit.DAY)
                            PlanPill(title,{setDate(date,current.time)},primary=draft.startsAt.isNotBlank() && date==current.date,enabled=canEdit)
                        }
                    }
                    StudioField("Where",draft.place,{onEdit(draft.copy(place=it))},240,canEdit,ImeAction.Done,
                        {finishTyping()},Modifier.focusRequester(placeFocus),"Place or video link (optional)")
                    Spacer(Modifier.height(12.dp))
                    listOf(Icons.Outlined.Schedule to "${zone.id.substringAfterLast('/').replace('_',' ')} time. $partner sees their local time.",
                        Icons.Outlined.Lock to if(draft.planId==null)"Only you can see this draft." else "Details stay the same until you both agree.").forEach { (icon,label) ->
                        Row(Modifier.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Icon(icon,null,Modifier.size(15.dp),tint=c.onSurfaceVariant)
                            Text(label,style=t.bodySmall,color=c.onSurfaceVariant)
                        }
                    }
                    state.notice?.let {Text(it,style=t.bodyMedium)}
                    TextButton(onClick={discard=true},enabled=canEdit) {Text("Discard draft",color=c.error)}
                }
                Column(Modifier.widthIn(max=596.dp).fillMaxWidth().padding(horizontal=18.dp,vertical=7.dp)) {
                    (dateError ?: state.error)?.let {Text(it,color=c.error,style=t.bodySmall)}
                    if(state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(state.pending!=null || !state.fresh) PlanPill("Check and retry",onRetry,Modifier.fillMaxWidth(),enabled=!state.busy)
                    else PlanPill(if(draft.planId==null)"Invite $partner" else "Suggest change",
                        {finishTyping();onSave()},Modifier.fillMaxWidth(),Icons.Outlined.Send,enabled=state.canAct && !pager.isScrollInProgress)
                }
            }
        }
    }

    if(datePicker) {
        val now=Clock.System.now().toLocalDateTime(zone).date
        val picker=rememberDatePickerState(initialSelectedDateMillis=current.date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),selectableDates=object:SelectableDates {
            override fun isSelectableDate(utcTimeMillis:Long)=utcTimeMillis>=now.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        })
        DatePickerDialog(onDismissRequest={datePicker=false},confirmButton={TextButton(onClick={picker.selectedDateMillis?.let {setDate(Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date,LocalTime(current.hour,current.minute))};datePicker=false}) {Text("Choose date")}},dismissButton={TextButton(onClick={datePicker=false}) {Text("Cancel")}}) {DatePicker(picker)}
    }
    if(timePicker) {
        val picker=rememberTimePickerState(initialHour=current.hour,initialMinute=current.minute)
        AlertDialog(onDismissRequest={timePicker=false},title={Text("Choose a time")},text={TimeInput(picker)},confirmButton={TextButton(onClick={setDate(current.date,LocalTime(picker.hour,picker.minute));timePicker=false}) {Text("Choose time")}},dismissButton={TextButton(onClick={timePicker=false}) {Text("Cancel")}})
    }
    if(discard) AlertDialog(onDismissRequest={discard=false},title={Text("Discard this draft?")},text={Text("This only removes the draft on this phone. Saved plans stay unchanged.")},confirmButton={TextButton(onClick={discard=false;onDiscard()}) {Text("Discard")}},dismissButton={TextButton(onClick={discard=false}) {Text("Keep draft")}})
}
