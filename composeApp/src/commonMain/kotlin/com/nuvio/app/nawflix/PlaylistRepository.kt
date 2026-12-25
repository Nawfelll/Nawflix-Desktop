package com.nuvio.app.nawflix

import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Playlists of the active profile, kept on this computer only. */
object PlaylistRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private var profileId: Int? = null
    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()
    private val _places = MutableStateFlow<Map<String, SeriesPlace>>(emptyMap())

    /** Where each series stands, by title. */
    val places: StateFlow<Map<String, SeriesPlace>> = _places.asStateFlow()

    /** Reads the playlists of the active profile. Cheap when nothing changed. */
    fun ensureLoaded() {
        val active = ProfileRepository.activeProfileId
        if (profileId == active) return
        profileId = active
        _playlists.value = read(Nawflix.platform.load(playlistsKey(active)))
        _places.value = readPlaces(Nawflix.platform.load(orderKey(active)))
    }

    /** What was watched to the end from a playlist, by title, oldest first. */
    fun history(): Map<String, List<PlaylistPlay>> =
        Nawflix.platform.load(historyKey(ProfileRepository.activeProfileId))
            ?.let { runCatching { json.decodeFromString<Map<String, List<PlaylistPlay>>>(it) }.getOrNull() }
            .orEmpty()

    fun recordWatched(titleKey: String, episodeKey: String, at: Long) {
        val history = history()
        val plays = history[titleKey].orEmpty().filterNot { it.key == episodeKey } + PlaylistPlay(episodeKey, at)
        Nawflix.platform.save(
            historyKey(ProfileRepository.activeProfileId),
            json.encodeToString(history + (titleKey to plays)),
        )
    }

    fun place(titleKey: String): SeriesPlace? {
        ensureLoaded()
        return _places.value[titleKey]
    }

    fun savePlace(titleKey: String, place: SeriesPlace) {
        ensureLoaded()
        if (_places.value[titleKey] == place) return
        val updated = _places.value + (titleKey to place)
        _places.value = updated
        Nawflix.platform.save(
            orderKey(ProfileRepository.activeProfileId),
            json.encodeToString(updated.mapValues { (_, saved) -> "${saved.key}@${saved.at}" }),
        )
    }

    /** Version 2.0.0 wrote no date. */
    private fun readPlaces(payload: String?): Map<String, SeriesPlace> =
        payload?.let { runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull() }.orEmpty()
            .mapValues { (_, saved) ->
                SeriesPlace(saved.substringBefore('@'), saved.substringAfter('@', "").toLongOrNull() ?: 0L)
            }

    fun setHiddenSeasons(id: String, itemKey: String, seasons: List<Int>) = edit { all ->
        all.map { playlist ->
            if (playlist.id != id) playlist
            else playlist.copy(items = playlist.items.map { if (it.key == itemKey) it.copy(hiddenSeasons = seasons) else it })
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    fun create(name: String, firstItem: PlaylistItem? = null): String {
        val id = Uuid.random().toString()
        edit { it + Playlist(id, name.trim(), listOfNotNull(firstItem)) }
        return id
    }

    fun setDiscovery(id: String, on: Boolean) = edit { all ->
        all.map { if (it.id == id) it.copy(discovery = on) else it }
    }

    fun rename(id: String, name: String) = edit { all ->
        all.map { playlist ->
            if (playlist.id == id) playlist.copy(name = name.trim())
            else playlist.copy(items = playlist.items.map { item ->
                if (item.isPlaylist && item.id == id) item.copy(name = name.trim()) else item
            })
        }
    }

    fun delete(id: String) = edit { all ->
        all.filter { it.id != id }.map { playlist ->
            playlist.copy(items = playlist.items.filterNot { it.isPlaylist && it.id == id })
        }
    }

    /** Puts [item] in the playlist, or takes it out if it is already there. */
    fun toggle(id: String, item: PlaylistItem) = edit { all ->
        all.map { playlist ->
            when {
                playlist.id != id -> playlist
                playlist.items.any { it.key == item.key } ->
                    playlist.copy(items = playlist.items.filterNot { it.key == item.key })
                item.isPlaylist && all.wouldLoop(id, item.id) -> playlist
                else -> playlist.copy(items = playlist.items + item)
            }
        }
    }

    /** The file the projector receives. */
    fun export(): String {
        ensureLoaded()
        return json.encodeToString(_playlists.value)
    }

    private fun edit(change: (List<Playlist>) -> List<Playlist>) {
        ensureLoaded()
        val updated = change(_playlists.value)
        if (updated == _playlists.value) return
        _playlists.value = updated
        Nawflix.platform.save(playlistsKey(ProfileRepository.activeProfileId), json.encodeToString(updated))
    }

    private fun read(payload: String?): List<Playlist> =
        payload?.let { runCatching { json.decodeFromString<List<Playlist>>(it) }.getOrNull() }.orEmpty()

    private fun playlistsKey(profile: Int) = "playlists_$profile"
    private fun historyKey(profile: Int) = "watched_$profile"
    private fun orderKey(profile: Int) = "order_$profile"
}
