@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.DelicateCoroutinesApi::class)
package com.srisu.srisu.core

import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.srisu.srisu.core.config.ApiEnvironment
import com.srisu.srisu.core.data.local.CatalogueDatabase
import com.srisu.srisu.core.data.remote.*
import com.srisu.srisu.core.session.*
import com.srisu.srisu.features.moments.data.*
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.home.profile.data.InterestCatalogueRepository
import com.srisu.srisu.features.home.profile.data.remote.api.ProfileApiService
import com.srisu.srisu.features.auth.data.remote.api.AuthApiService
import com.srisu.srisu.features.home.connection.data.remote.api.ConnectionApiService
import com.srisu.srisu.utils.Constants.Auth.SESSION_KEY
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.*
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import kotlinx.serialization.json.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.io.File
import kotlin.test.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class CoreLocalTransportIntegrationTest {
    @Test fun pairedHttpDatabaseAndLogout() {
        val fixturePath = System.getenv("SRISU_CORE_INTEGRATION_FILE")
        assumeTrue("Run with tools/core_integration.py for a disposable backend", fixturePath != null)
        val fixture = ApiJson.parseToJsonElement(File(fixturePath!!).readText()).jsonObject
        val dispatcher = newSingleThreadContext("core-integration-main")
        Dispatchers.setMain(dispatcher)
        val environment = ApiEnvironment(fixture["base_url"]!!.jsonPrimitive.content, development = true)
        val sessions = SessionCoordinator(MemorySession()).apply {
            saveSession(ApiJson.encodeToString(Session(id = fixture["account_id"]!!.jsonPrimitive.long, access = fixture["access"]!!.jsonPrimitive.content)), SESSION_KEY)
        }
        val client = HttpClientFactory.create(sessions, environment, OkHttp.create { config { retryOnConnectionFailure(false) } })
        val path = RuntimeEnvironment.getApplication().getDatabasePath("integration-catalogue.db").absolutePath
        val database = Room.databaseBuilder<CatalogueDatabase>(RuntimeEnvironment.getApplication(), path).setDriver(AndroidSQLiteDriver()).build()
        try { runBlocking {
            withTimeout(15_000) {
                val catalogue = InterestCatalogueRepository(database.catalogue(), ProfileApiService(client, environment), environment, sessions)
                assertEquals("Synthetic hiking", catalogue.load(force = true).value?.interests?.single()?.name)
                assertNotNull(database.catalogue().read("interests:1:${environment.baseUrl}"))
                // Real service calls (including the formerly global-URL services)
                // must reach this disposable backend and decode its wire responses.
                val profile = assertIs<NetworkAPIResult.Success<*>>(AuthApiService(client).getProfile().result)
                assertNotNull(profile.response)
                val auth = AuthApiService(client)
                for (gender in listOf("FEMALE", "MALE")) {
                    val saved = assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.auth.data.remote.response.ProfileResponse?>>(auth.updateGender(gender).result)
                    assertEquals(gender, saved.response?.user?.gender)
                    val restored = assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.auth.data.remote.response.ProfileResponse?>>(auth.getProfile().result)
                    assertEquals(gender, restored.response?.user?.gender)
                    assertEquals("complete", restored.response?.progress?.nextStep)
                }
                assertEquals(400, assertIs<NetworkAPIResult.Error<*>>(auth.updateGender("NONE").result).failure.status)
                val notifications=com.srisu.srisu.features.notifications.NotificationApi(client,environment)
                val registered=assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.notifications.InstallationBinding?>>(notifications.register(
                    com.srisu.srisu.features.notifications.InstallationRequest(java.util.UUID.randomUUID().toString(),"s".repeat(48),1,"android","fid","synthetic-integration-fid",true)).result)
                assertEquals(1L,registered.response?.version)
                val prefs=assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.notifications.NotificationPreferences?>>(notifications.preferences().result).response)
                assertTrue(com.srisu.srisu.features.notifications.NOTIFICATION_CATALOGUE in prefs.capabilities)
                assertEquals(true,prefs.categories["status"])
                val changed=assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.notifications.NotificationPreferences?>>(notifications.save(
                    com.srisu.srisu.features.notifications.PreferenceWrite(prefs.revision,false,true,true,"1h",categories=mapOf("plans" to false,"status" to false))).result).response)
                assertFalse(changed.push);assertNotNull(changed.muteUntil)
                val toggled=assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.notifications.NotificationPreferences?>>(notifications.save(
                    com.srisu.srisu.features.notifications.PreferenceWrite(changed.revision,true,false,true)).result).response)
                assertEquals(false,toggled.categories["plans"])
                assertEquals(false,toggled.categories["status"])
                assertTrue(toggled.push);assertFalse(toggled.chat)
                assertEquals(changed.muteUntil,toggled.muteUntil)
                assertEquals(404,assertIs<NetworkAPIResult.Error<*>>(notifications.resolve(java.util.UUID.randomUUID().toString()).result).failure.status)
                val connections = ConnectionApiService(client)
                assertIs<NetworkAPIResult.Success<*>>(connections.getSentLoveRequests(20, 1).result)
                assertIs<NetworkAPIResult.Success<*>>(connections.getLoveRequests(1, 20).result)
                assertIs<NetworkAPIResult.Success<*>>(connections.haveCoupleConnectionRequested().result)
                assertIs<NetworkAPIResult.Success<*>>(connections.sendFindYourPartnerRequest("+15005550102").result)
                // Couple Profile uses real HTTP bodies, migrations and guarded media.
                val couple = com.srisu.srisu.features.coupleprofile.data.CoupleProfileRepository(client, environment, sessions)
                val current = assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.coupleprofile.data.CoupleProfile?>>(couple.load(null)).response)
                val song = assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.coupleprofile.data.CoupleProfile?>>(couple.save(current.id,"song",buildJsonObject { put("expected_revision",current.revisions.getValue("song"));put("title","Synthetic song") })).response)
                assertEquals("Synthetic song",song.song?.title)
                assertEquals(409,assertIs<NetworkAPIResult.Error<*>>(couple.save(current.id,"song",buildJsonObject{put("expected_revision",current.revisions.getValue("song"));put("title","Stale") })).failure.status)
                val bitmap=android.graphics.Bitmap.createBitmap(8,8,android.graphics.Bitmap.Config.ARGB_8888)
                val imageBytes=java.io.ByteArrayOutputStream().also { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }.toByteArray()
                bitmap.recycle()
                val cover=assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.coupleprofile.data.CoupleProfile?>>(couple.cover(current.id,song.revisions.getValue("cover"),.3f,com.srisu.srisu.utils.MediaFile(id=null,fileName="synthetic.png",mimeType="image/png",fileBytes=imageBytes),null)).response)
                assertNotNull(couple.image(requireNotNull(cover.cover?.url)))
                val partnerSessions=SessionCoordinator(MemorySession()).apply{saveSession(ApiJson.encodeToString(Session(id=fixture.getValue("partner_id").jsonPrimitive.long,access=fixture.getValue("partner_access").jsonPrimitive.content)),SESSION_KEY)}
                val visitorSessions=SessionCoordinator(MemorySession()).apply{saveSession(ApiJson.encodeToString(Session(id=fixture.getValue("visitor_id").jsonPrimitive.long,access=fixture.getValue("visitor_access").jsonPrimitive.content)),SESSION_KEY)}
                val partnerClient=HttpClientFactory.create(partnerSessions,environment,OkHttp.create())
                val visitorClient=HttpClientFactory.create(visitorSessions,environment,OkHttp.create())
                try {
                    val partner=com.srisu.srisu.features.coupleprofile.data.CoupleProfileRepository(partnerClient,environment,partnerSessions)
                    val visitor=com.srisu.srisu.features.coupleprofile.data.CoupleProfileRepository(visitorClient,environment,visitorSessions)
                    // Moments use the real shared transport and disposable three-actor database.
                    val mineMoments=MomentRepository(client,environment,couple)
                    val partnerMoments=MomentRepository(partnerClient,environment,partner)
                    val visitorMoments=MomentRepository(visitorClient,environment,visitor)
                    suspend fun publishMoment(source: MomentSource, visibility: String): Moment {
                        val request=java.util.UUID.randomUUID().toString()
                        val photo=java.util.UUID.randomUUID().toString()
                        val draft=assertNotNull(assertIs<NetworkAPIResult.Success<MomentDraft?>>(source.createDraft(request,current.id)).response)
                        val uploaded=assertNotNull(assertIs<NetworkAPIResult.Success<MomentDraft?>>(source.upload(request,photo,imageBytes) {}).response)
                        val body=PublishMoment(uploaded.revision,"Synthetic morning",visibility,listOf(photo))
                        val created=assertNotNull(assertIs<NetworkAPIResult.Success<Moment?>>(source.publish(request,body)).response)
                        val replay=assertNotNull(assertIs<NetworkAPIResult.Success<Moment?>>(source.publish(request,body)).response)
                        assertEquals(created.id,replay.id);assertNotNull(source.image(created.photos.single().image))
                        return created
                    }
                    val privateMoment=publishMoment(mineMoments,"private")
                    val partnerRead=assertNotNull(assertIs<NetworkAPIResult.Success<Moment?>>(partnerMoments.get(privateMoment.id)).response)
                    assertTrue(partnerRead.canReply);assertFalse(partnerRead.hasOpened)
                    assertEquals(404,assertIs<NetworkAPIResult.Error<*>>(visitorMoments.get(privateMoment.id)).failure.status)
                    assertNull(visitorMoments.image(privateMoment.photos.single().image))
                    assertIs<NetworkAPIResult.Success<*>>(partnerMoments.viewed(privateMoment.id))
                    assertIs<NetworkAPIResult.Success<*>>(partnerMoments.react(privateMoment.id,true))
                    val receipt=assertNotNull(assertIs<NetworkAPIResult.Success<Moment?>>(mineMoments.get(privateMoment.id)).response)
                    assertNotNull(receipt.partnerSeenAt);assertTrue(receipt.partnerReacted)
                    assertEquals(403,assertIs<NetworkAPIResult.Error<*>>(partnerMoments.edit(privateMoment.id,1,"No")).failure.status)
                    val edited=assertNotNull(assertIs<NetworkAPIResult.Success<Moment?>>(mineMoments.edit(privateMoment.id,1,"Updated synthetic caption")).response)
                    assertEquals(privateMoment.expiresAt,edited.expiresAt)
                    val publicMoment=publishMoment(partnerMoments,"public")
                    val publicRead=assertNotNull(assertIs<NetworkAPIResult.Success<Moment?>>(visitorMoments.get(publicMoment.id)).response)
                    assertFalse(publicRead.canReply);assertFalse(publicRead.canEdit)
                    val note=assertNotNull(assertIs<NetworkAPIResult.Success<MomentNote?>>(visitorMoments.note(publicMoment.id,"Synthetic appreciation")).response)
                    assertEquals(note.id,assertNotNull(assertIs<NetworkAPIResult.Success<MomentNotePage?>>(partnerMoments.notes(publicMoment.id,1)).response).results.single().id)
                    assertIs<NetworkAPIResult.Success<*>>(partnerMoments.noteReply(note.id,"Synthetic reply"))
                    val visitorThread=assertNotNull(assertIs<NetworkAPIResult.Success<MomentNote?>>(visitorMoments.noteDetail(note.id)).response)
                    assertFalse(visitorThread.canReply)
                    assertEquals("Synthetic reply",visitorThread.replies.single().message)
                    assertTrue(assertNotNull(assertIs<NetworkAPIResult.Success<MomentNote?>>(partnerMoments.noteDetail(note.id)).response).canReply)
                    // Real Explore transport, conditional writes and shared Profile state.
                    val explore=ExploreRepository(visitorClient,environment,visitor)
                    val discovery=assertNotNull(assertIs<NetworkAPIResult.Success<ExplorePage?>>(explore.feed("global","local",null)).response)
                    assertEquals(listOf(current.id),discovery.results.map {it.couple.id})
                    assertNull(discovery.results.single().couple.displayName)
                    assertNotNull(explore.image(publicMoment.photos.single().image))
                    val before=assertNotNull(assertIs<NetworkAPIResult.Success<FaveSnapshot?>>(explore.faveState(current.id)).response)
                    assertIs<NetworkAPIResult.Success<*>>(explore.setFave(current.id,true,before.version))
                    assertEquals(409,assertIs<NetworkAPIResult.Error<*>>(explore.setFave(current.id,false,before.version)).failure.status)
                    val savedState=assertNotNull(assertIs<NetworkAPIResult.Success<FaveSnapshot?>>(explore.faveState(current.id)).response)
                    assertTrue(savedState.isFaved)
                    assertTrue(assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.coupleprofile.data.CoupleProfile?>>(visitor.load(current.id)).response).isFaved)
                    assertEquals(1,assertNotNull(assertIs<NetworkAPIResult.Success<ExplorePage?>>(explore.feed("faves","local",null)).response).results.size)
                    assertEquals(1,assertNotNull(assertIs<NetworkAPIResult.Success<ExplorePage?>>(explore.validate(listOf(current.id),"faves")).response).results.size)
                    assertIs<NetworkAPIResult.Success<*>>(partnerMoments.delete(publicMoment.id))
                    assertTrue(assertNotNull(assertIs<NetworkAPIResult.Success<ExplorePage?>>(explore.feed("faves","local",null)).response).results.isEmpty())
                    val library=assertNotNull(assertIs<NetworkAPIResult.Success<SavedPage?>>(explore.saved(null)).response)
                    assertEquals(current.id,library.results.single().coupleId)
                    assertFalse(library.results.single().hasActiveContent)
                    assertIs<NetworkAPIResult.Success<*>>(explore.setFave(current.id,false,savedState.version))
                    assertFalse(assertNotNull(assertIs<NetworkAPIResult.Success<FaveSnapshot?>>(explore.faveState(current.id)).response).isFaved)
                    assertIs<NetworkAPIResult.Success<*>>(mineMoments.delete(privateMoment.id))
                    assertEquals(404,assertIs<NetworkAPIResult.Error<*>>(partnerMoments.get(privateMoment.id)).failure.status)
                    assertNotNull(assertIs<NetworkAPIResult.Success<MomentHome?>>(mineMoments.home()).response?.couple)
                    val hidden=assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.coupleprofile.data.CoupleProfile?>>(visitor.load(current.id)).response)
                    assertNull(hidden.song);assertNull(hidden.cover);assertFalse(hidden.canEdit)
                    assertNull(visitor.image(requireNotNull(cover.cover?.url)))
                    assertIs<NetworkAPIResult.Success<*>>(couple.save(current.id,"sharing",buildJsonObject{put("expected_revision",cover.revisions.getValue("sharing"));put("action","propose");put("sections",JsonArray(listOf(JsonPrimitive("song"),JsonPrimitive("cover"))))}))
                    val review=assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.coupleprofile.data.CoupleProfile?>>(partner.load(current.id)).response)
                    assertIs<NetworkAPIResult.Success<*>>(partner.save(current.id,"sharing",buildJsonObject{put("expected_revision",review.revisions.getValue("sharing"));put("action","approve")}))
                    val visible=assertNotNull(assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.coupleprofile.data.CoupleProfile?>>(visitor.load(current.id)).response)
                    assertEquals("Synthetic song",visible.song?.title);assertNull(visible.members)
                    assertNotNull(visitor.image(requireNotNull(visible.cover?.url)))
                    assertIs<NetworkAPIResult.Success<*>>(couple.save(current.id,"sharing",buildJsonObject{put("expected_revision",cover.revisions.getValue("sharing"));put("action","revoke")}))
                    assertNull(visitor.image(requireNotNull(cover.cover?.url)))
                    assertIs<NetworkAPIResult.Success<*>>(couple.invite(current.id,"how_met",java.util.UUID.randomUUID().toString()))
                    val planned=assertIs<NetworkAPIResult.Success<com.srisu.srisu.features.coupleprofile.data.CouplePlan?>>(couple.createPlan(current.id,buildJsonObject{put("request_id",java.util.UUID.randomUUID().toString());put("title","Synthetic walk");put("starts_at",java.time.Instant.now().plusSeconds(3600).toString())})).response
                    assertNotNull(planned)
                    assertIs<NetworkAPIResult.Success<*>>(partner.respond(current.id,planned.id,buildJsonObject{put("expected_revision",planned.revision);put("response","yes")}))
                    assertEquals(404,assertIs<NetworkAPIResult.Error<*>>(visitor.plan(current.id,planned.id)).failure.status)
                } finally {partnerClient.close();visitorClient.close()}
                sessions.clearSession()
                assertNull(sessions.accessToken())
            }
        } } finally {
            client.close(); database.close()
            Dispatchers.resetMain(); dispatcher.close()
        }
    }
}
