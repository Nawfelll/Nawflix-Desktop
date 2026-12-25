package com.nuvio.app.nawflix

import kotlinx.serialization.Serializable

/** A home-made TV channel: films, series, and other playlists. Same JSON as Nawflix TV. */
@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val items: List<PlaylistItem> = emptyList(),
    /** Discovery: now and then the channel plays a title the playlist does not hold yet. */
    val discovery: Boolean = false,
)

/** A film or a series, or a link to another playlist when [type] is [PLAYLIST_TYPE]. */
@Serializable
data class PlaylistItem(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val addonBaseUrl: String? = null,
    /** Seasons of a series that never play from this playlist. */
    val hiddenSeasons: List<Int> = emptyList(),
) {
    val key: String get() = "${type.lowercase()}:$id"
    val isPlaylist: Boolean get() = type == PLAYLIST_TYPE
    val isMovie: Boolean get() = type.equals("movie", ignoreCase = true)

    companion object {
        const val PLAYLIST_TYPE = "playlist"

        fun of(playlist: Playlist) = PlaylistItem(playlist.id, PLAYLIST_TYPE, playlist.name)
    }
}

/** One episode (or film) watched to the end from a playlist. */
@Serializable
data class PlaylistPlay(val key: String, val at: Long)

/** The playlists that hold the title [itemKey], the one with the id [first] ahead of the others. */
fun List<Playlist>.holding(itemKey: String, first: String? = null): List<Playlist> =
    filter { playlist -> playlist.items.any { it.key == itemKey } }.sortedByDescending { it.id == first }

/** Every film and series reachable from [rootId], nested playlists included, each only once. */
fun List<Playlist>.titlesOf(rootId: String): List<PlaylistItem> {
    val byId = associateBy { it.id }
    val seen = mutableSetOf<String>()
    val titles = linkedMapOf<String, PlaylistItem>()
    fun visit(id: String) {
        if (!seen.add(id)) return
        byId[id]?.items?.forEach { item ->
            if (item.isPlaylist) visit(item.id) else titles.getOrPut(item.key) { item }
        }
    }
    visit(rootId)
    return titles.values.toList()
}

/** Whether putting [childId] inside [parentId] would make a playlist contain itself. */
fun List<Playlist>.wouldLoop(parentId: String, childId: String): Boolean {
    if (parentId == childId) return true
    val byId = associateBy { it.id }
    val seen = mutableSetOf<String>()
    fun reaches(id: String): Boolean = seen.add(id) && byId[id]?.items.orEmpty().any {
        it.isPlaylist && (it.id == parentId || reaches(it.id))
    }
    return reaches(childId)
}
