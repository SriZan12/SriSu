package com.srisu.srisu.features.coupleprofile.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.srisu.srisu.core.data.remote.NetworkAPIResult
import com.srisu.srisu.core.session.SessionCoordinator
import com.srisu.srisu.features.coupleprofile.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.JsonObject

internal data class LivingState(
    val profile: LivingProfile? = null,
    val images: Map<String, ByteArray> = emptyMap(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null,
    val saved: Int = 0
)

internal data class ProfileSuggestion(val account: Long, val couple: Long, val room: String?, val text: String)

/** No partner text in route arguments, logs, saved state handles or public profile caches. */
internal class LivingProfileViewModel(
    private val repo: CoupleProfileRepository, private val sessions: SessionCoordinator
) : ViewModel() {
    private val mutable = MutableStateFlow(LivingState())
    val state = mutable.asStateFlow()
    private var request: Job? = null
    private var pictures: Job? = null
    private var active = false
    private var periodic: Job? = null
    private var suggestion: ProfileSuggestion? = null

    init {
        val scope = sessions.stamp()
        viewModelScope.launch {
            sessions.state.filter { it != scope }.first()
            request?.cancel()
            pictures?.cancel()
            suggestion = null
            mutable.value = LivingState(loading = false, error = "Please reopen your profile.")
        }
    }

    fun prepare(text: String) {
        val p = state.value.profile ?: return
        suggestion = ProfileSuggestion(p.account, p.couple?.id ?: return, p.room, text)
    }

    fun takeSuggestion(): ProfileSuggestion? =
        suggestion.also { suggestion = null }?.takeIf { it.account == sessions.stamp().accountId }

    fun visible(value: Boolean) {
        if (value == active) return
        active = value
        periodic?.cancel()
        if (value) {
            suggestion = null
            refresh()
            periodic = viewModelScope.launch {
                while (isActive) {
                    delay(if (state.value.profile?.sealed == true) 12_000L else 45_000L)
                    if (state.value.profile != null && request?.isActive != true && state.value.error == null)
                        fetch(null, quiet = true)
                }
            }
        } else if (!state.value.saving) {
            request?.cancel()
            pictures?.cancel()
        }
    }

    suspend fun photo(url: String): ByteArray? {
        if (url !in state.value.profile?.album.orEmpty()) return null
        return repo.image(url)?.takeIf { url in state.value.profile?.album.orEmpty() }
    }

    suspend fun history(before: Long?): HistoryPage? {
        val p = state.value.profile ?: return null
        val response = repo.history(p.couple?.id ?: return null, before)
        return (response as? NetworkAPIResult.Success)?.response?.takeIf {
            state.value.profile?.audience == p.audience
        }
    }

    fun refresh() = fetch(null)
    fun save(edit: JsonObject) = fetch(edit)

    private fun fetch(edit: JsonObject?, quiet: Boolean = false) {
        if (state.value.saving || (!active && edit == null)) return
        val scope = sessions.stamp()
        request?.cancel()
        mutable.update { it.copy(loading = edit == null && !quiet, saving = edit != null, error = null) }
        request = viewModelScope.launch {
            try {
                val result = repo.living(edit)
                ensureActive()
                sessions.ensureCurrent(scope)
                when (result) {
                    is NetworkAPIResult.Success -> {
                        val p = result.response
                        if (p == null || p.account != scope.accountId ||
                            (p.couple != null && (!p.couple.canEdit || p.self == null || p.other == null))) {
                            fail("This profile is unavailable.", true)
                            return@launch
                        }
                        val oldProfile = state.value.profile
                        val urls = listOfNotNull(p.couple?.cover?.url, p.other?.photoUrl, p.self?.photoUrl)
                        pictures?.cancel()
                        mutable.update { old ->
                            old.copy(profile = p, loading = false, saving = false,
                                saved = old.saved + if (edit == null) 0 else 1,
                                images = if (old.profile?.audience == p.audience) old.images.filterKeys { it in urls } else emptyMap())
                        }
                        pictures = viewModelScope.launch {
                            urls.filterNot { url ->
                                (quiet || edit != null) && oldProfile?.couple?.revisions == p.couple?.revisions &&
                                    url in state.value.images
                            }.forEach { url ->
                                launch {
                                    val bytes = try { repo.image(url) } catch (e: CancellationException) { throw e }
                                        catch (_: Exception) { null }
                                    ensureActive()
                                    sessions.ensureCurrent(scope)
                                    if (bytes != null) mutable.update { it.copy(images = it.images + (url to bytes)) }
                                }
                            }
                        }
                    }
                    is NetworkAPIResult.Error -> when (result.errorType) {
                        NetworkAPIResult.ErrorType.UNAUTHORIZED, NetworkAPIResult.ErrorType.FORBIDDEN,
                        NetworkAPIResult.ErrorType.NOT_FOUND -> fail("Profile access is unavailable.", true)
                        NetworkAPIResult.ErrorType.CONFLICT -> fail("This page changed. Reload before saving again.", true)
                        NetworkAPIResult.ErrorType.BAD_REQUEST -> fail("Check your entry and try again.")
                        else -> fail("Couldn’t reach SriSu. Please try again.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fail("Couldn’t load this profile. Please try again.")
            }
        }
    }

    private fun fail(message: String, clear: Boolean = false) {
        if (clear) {
            suggestion = null
            pictures?.cancel()
            mutable.value = LivingState(loading = false, error = message)
        } else mutable.update { it.copy(loading = false, saving = false, error = message) }
    }
}
