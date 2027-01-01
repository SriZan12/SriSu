package com.srisu.srisu.features.coupleprofile.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.coupleprofile.data.*
import com.srisu.srisu.theme.livingStyle
import kotlinx.coroutines.CancellationException
import srisu.composeapp.generated.resources.*

internal fun interestDate(label:String) = when(label.lowercase()) {
    "photography" -> "Golden hour photo walk"
    "coffee" -> "Coffee for two"
    "hiking" -> "Walk to the lookout"
    "movies" -> "Our movie night"
    "music" -> "An evening of live music"
    "gardening" -> "A trip to the plant market"
    else -> "$label together".take(100)
}

internal fun interestImage(label:String) = when(label.lowercase()) {
    "photography","movies" -> Res.drawable.living_camera
    "coffee" -> Res.drawable.living_coffee
    "hiking" -> Res.drawable.living_hiking
    "music" -> Res.drawable.living_song
    "gardening" -> Res.drawable.living_flower
    "food","cooking" -> Res.drawable.living_momos
    else -> Res.drawable.living_heart
}

@Composable internal fun Interests(items:List<String>, link:LivingLink) {
    val s=livingStyle()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom=12.dp)) {
        items.forEach { label ->
            Column(Modifier.width(94.dp).clickable { link.sheet("interest/"+label) }.padding(4.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Art(interestImage(label),Modifier.size(56.dp))
                Text(label,style=s.small,textAlign=TextAlign.Center)
            }
        }
    }
}

@Composable internal fun AlbumPhoto(url:String,link:LivingLink,modifier:Modifier,full:Boolean=false) {
    var attempt by remember(url) { mutableIntStateOf(0) }
    var failed by remember(url) { mutableStateOf(false) }
    val image by produceState<ByteArray?>(null,url,attempt) {
        value=null
        failed=false
        value=try { link.albumImage(url) } catch (e:CancellationException) { throw e } catch (_:Exception) { null }
        failed=value==null
    }
    Box(modifier,contentAlignment=Alignment.Center) {
        if(failed) TextButton({attempt++}) { Text("Retry") }
        else if(image==null) CircularProgressIndicator(Modifier.size(22.dp))
        else ProtectedImage(image,"Private photo",Modifier.fillMaxSize(),scale=if(full) ContentScale.Fit else ContentScale.Crop)
    }
}

@Composable internal fun ProfileHistory(p:LivingProfile,link:LivingLink) {
    val s=livingStyle()
    var items by remember { mutableStateOf<List<ProfileChange>>(emptyList()) }
    var before by remember { mutableStateOf<Long?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        loading=true
        val result=try { link.history(before) } catch (e:CancellationException) { throw e } catch (_:Exception) { null }
        failed=result==null
        if(result!=null) {
            items=(items+result.results).distinctBy { it.id }
            before=result.nextBefore
        }
        loading=false
    }
    for (row in items) {
        val author=p.couple?.members?.find { it.id==row.actorId }?.name.orEmpty()
        Text("$author updated ${row.section.replace('_',' ')}",style=s.label)
        Text(localPlanTime(row.createdAt),style=s.small,color=s.muted)
    }
    when {
        loading -> CircularProgressIndicator()
        failed -> TextButton({attempt++}) { Text("Try again") }
        items.isEmpty() -> Text("No shared profile edits yet.")
        before!=null -> TextButton({attempt++}) { Text("More") }
    }
}
