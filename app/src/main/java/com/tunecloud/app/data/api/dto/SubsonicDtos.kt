package com.tunecloud.app.data.api.dto

import com.tunecloud.app.domain.model.Album
import com.tunecloud.app.domain.model.Artist
import com.tunecloud.app.domain.model.ArtistInfo
import com.tunecloud.app.domain.model.ArtistRef
import com.tunecloud.app.domain.model.AudioQuality
import com.tunecloud.app.domain.model.Playlist
import com.tunecloud.app.domain.model.RemotePlayQueue
import com.tunecloud.app.domain.model.ScanStatus
import com.tunecloud.app.domain.model.SearchResults
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.domain.model.StarredContent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class SubsonicException(val code: Int, override val message: String) : Exception(message)

@Serializable
data class SubsonicEnvelope(
    @SerialName("subsonic-response")
    val response: SubsonicResponseDto,
) {
    fun requireOk(): SubsonicResponseDto {
        if (response.status != "ok") {
            val err = response.error
            throw SubsonicException(
                code = err?.code ?: 0,
                message = err?.message ?: "Ошибка OpenSubsonic API",
            )
        }
        return response
    }
}

@Serializable
data class SubsonicResponseDto(
    val status: String = "failed",
    val version: String? = null,
    val type: String? = null,
    val serverVersion: String? = null,
    val openSubsonic: Boolean? = null,
    val error: SubsonicErrorDto? = null,
    val artists: ArtistsContainerDto? = null,
    val artist: ArtistDto? = null,
    val album: AlbumDto? = null,
    val song: SongDto? = null,
    val albumList2: AlbumList2Dto? = null,
    val randomSongs: RandomSongsDto? = null,
    val starred2: Starred2Dto? = null,
    val searchResult3: SearchResult3Dto? = null,
    val playlists: PlaylistsContainerDto? = null,
    val playlist: PlaylistDto? = null,
    val lyricsList: LyricsListDto? = null,
    val lyrics: PlainLyricsDto? = null,
    val playQueue: PlayQueueDto? = null,
    val scanStatus: ScanStatusDto? = null,
    val artistInfo2: ArtistInfo2Dto? = null,
    val topSongs: TopSongsDto? = null,
)

@Serializable
data class SubsonicErrorDto(
    val code: Int = 0,
    val message: String = "Unknown error",
)

@Serializable
data class ArtistsContainerDto(
    val index: List<ArtistIndexDto> = emptyList(),
)

@Serializable
data class ArtistIndexDto(
    val name: String = "",
    val artist: List<ArtistDto> = emptyList(),
)

@Serializable
data class ArtistDto(
    val id: String,
    val name: String = "",
    val albumCount: Int = 0,
    val coverArt: String? = null,
    val starred: String? = null,
    val album: List<AlbumDto> = emptyList(),
) {
    fun toDomain(): Artist = Artist(
        id = id,
        name = name,
        albumCount = if (albumCount > 0) albumCount else album.size,
        coverArtId = coverArt,
        starred = !starred.isNullOrBlank(),
        albums = album.map { it.toDomain() },
    )
}

@Serializable
data class AlbumList2Dto(
    val album: List<AlbumDto> = emptyList(),
)

@Serializable
data class ArtistRefDto(
    val id: String? = null,
    val name: String = "",
) {
    fun toDomain(): ArtistRef? =
        name.trim().takeIf { it.isNotEmpty() }?.let { ArtistRef(id = id?.takeIf { s -> s.isNotBlank() }, name = it) }
}

@Serializable
data class AlbumDto(
    val id: String,
    val name: String? = null,
    val title: String? = null,
    val artist: String = "",
    val displayArtist: String? = null,
    val artistId: String? = null,
    val artists: List<ArtistRefDto> = emptyList(),
    val year: Int? = null,
    val genre: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val starred: String? = null,
    val discCount: Int? = null,
    val song: List<SongDto> = emptyList(),
) {
    fun toDomain(): Album = Album(
        id = id,
        title = title ?: name ?: "Без названия",
        artist = displayArtist ?: artist,
        artistId = artistId,
        artists = artists.mapNotNull { it.toDomain() },
        year = year,
        genre = genre,
        songCount = if (songCount > 0) songCount else song.size,
        durationSec = duration,
        coverArtId = coverArt,
        starred = !starred.isNullOrBlank(),
        discCount = discCount ?: 1,
        songs = song.map { it.toDomain() },
    )
}

@Serializable
data class RandomSongsDto(
    val song: List<SongDto> = emptyList(),
)

@Serializable
data class SongDto(
    val id: String,
    val title: String = "Без названия",
    val artist: String = "",
    val displayArtist: String? = null,
    val artistId: String? = null,
    val artists: List<ArtistRefDto> = emptyList(),
    val album: String = "",
    val albumId: String? = null,
    val track: Int? = null,
    val discNumber: Int? = null,
    val duration: Int = 0,
    val year: Int? = null,
    val genre: String? = null,
    val coverArt: String? = null,
    val starred: String? = null,
    val userRating: Int? = null,
    val playCount: Long? = null,
    val suffix: String? = null,
    val bitRate: Int? = null,
    val samplingRate: Int? = null,
    val bitDepth: Int? = null,
    val channelCount: Int? = null,
    val size: Long? = null,
) {
    fun toDomain(): Song = Song(
        id = id,
        title = title,
        artist = displayArtist ?: artist,
        artistId = artistId,
        artists = artists.mapNotNull { it.toDomain() },
        album = album,
        albumId = albumId,
        trackNumber = track,
        discNumber = discNumber ?: 1,
        durationSec = duration,
        year = year,
        genre = genre,
        coverArtId = coverArt,
        starred = !starred.isNullOrBlank(),
        userRating = userRating,
        playCount = playCount ?: 0L,
        audioQuality = AudioQuality(
            suffix = suffix ?: "mp3",
            bitRateKbps = bitRate,
            samplingRateHz = samplingRate,
            bitDepth = bitDepth,
            channelCount = channelCount,
            sizeBytes = size ?: 0L,
        ),
    )
}

@Serializable
data class Starred2Dto(
    val artist: List<ArtistDto> = emptyList(),
    val album: List<AlbumDto> = emptyList(),
    val song: List<SongDto> = emptyList(),
) {
    fun toDomain(): StarredContent = StarredContent(
        artists = artist.map { it.toDomain() },
        albums = album.map { it.toDomain() },
        songs = song.map { it.toDomain() },
    )
}

@Serializable
data class SearchResult3Dto(
    val artist: List<ArtistDto> = emptyList(),
    val album: List<AlbumDto> = emptyList(),
    val song: List<SongDto> = emptyList(),
) {
    fun toDomain(): SearchResults = SearchResults(
        artists = artist.map { it.toDomain() },
        albums = album.map { it.toDomain() },
        songs = song.map { it.toDomain() },
    )
}

@Serializable
data class PlaylistsContainerDto(
    val playlist: List<PlaylistDto> = emptyList(),
)

@Serializable
data class PlaylistDto(
    val id: String,
    val name: String = "Плейлист",
    val comment: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val entry: List<SongDto> = emptyList(),
) {
    fun toDomain(): Playlist = Playlist(
        id = id,
        name = name,
        comment = comment,
        songCount = if (songCount > 0) songCount else entry.size,
        durationSec = duration,
        coverArtId = coverArt,
        songs = entry.map { it.toDomain() },
    )
}

@Serializable
data class LyricsListDto(
    val structuredLyrics: List<StructuredLyricsDto> = emptyList(),
)

@Serializable
data class StructuredLyricsDto(
    val displayArtist: String? = null,
    val displayTitle: String? = null,
    val lang: String? = null,
    val offset: Long? = null,
    val synced: Boolean = false,
    val line: List<LyricLineDto> = emptyList(),
)

@Serializable
data class LyricLineDto(
    val value: String = "",
    val start: Long? = null,
)

@Serializable
data class PlainLyricsDto(
    val artist: String? = null,
    val title: String? = null,
    val value: String? = null,
)

@Serializable
data class PlayQueueDto(
    val current: String? = null,
    val position: Long? = null,
    val entry: List<SongDto> = emptyList(),
) {
    fun toDomain(): RemotePlayQueue = RemotePlayQueue(
        songs = entry.map { it.toDomain() },
        currentSongId = current,
        positionMs = position ?: 0L,
    )
}

@Serializable
data class ScanStatusDto(
    val scanning: Boolean = false,
    val count: Int = 0,
) {
    fun toDomain(): ScanStatus = ScanStatus(scanning = scanning, count = count)
}

@Serializable
data class ArtistInfo2Dto(
    val biography: String? = null,
    val similarArtist: List<ArtistDto> = emptyList(),
) {
    fun toDomain(): ArtistInfo = ArtistInfo(
        biography = biography?.replace(Regex("<[^>]*>"), "")?.trim()?.takeIf { it.isNotBlank() },
        similarArtists = similarArtist.map { it.toDomain() },
    )
}

@Serializable
data class TopSongsDto(
    val song: List<SongDto> = emptyList(),
)
