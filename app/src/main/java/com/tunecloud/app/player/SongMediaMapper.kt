package com.tunecloud.app.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.tunecloud.app.data.api.SubsonicUrlBuilder
import com.tunecloud.app.domain.model.ArtistRef
import com.tunecloud.app.domain.model.AudioQuality
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.domain.model.StreamQuality

object SongMediaMapper {
    private const val EXTRA_SONG_ID = "tc_song_id"
    private const val EXTRA_ARTIST_ID = "tc_artist_id"
    private const val EXTRA_ALBUM_ID = "tc_album_id"
    private const val EXTRA_COVER_ART_ID = "tc_cover_art_id"
    private const val EXTRA_DURATION_SEC = "tc_duration_sec"
    private const val EXTRA_STARRED = "tc_starred"
    private const val EXTRA_TRACK_NUM = "tc_track_num"
    private const val EXTRA_DISC_NUM = "tc_disc_num"
    private const val EXTRA_YEAR = "tc_year"
    private const val EXTRA_GENRE = "tc_genre"
    private const val EXTRA_SUFFIX = "tc_suffix"
    private const val EXTRA_BITRATE = "tc_bitrate"
    private const val EXTRA_SAMPLE_RATE = "tc_sample_rate"
    private const val EXTRA_BIT_DEPTH = "tc_bit_depth"
    private const val EXTRA_CHANNELS = "tc_channels"
    private const val EXTRA_SIZE = "tc_size"
    private const val EXTRA_ARTISTS_IDS = "tc_artists_ids"
    private const val EXTRA_ARTISTS_NAMES = "tc_artists_names"
    private const val EXTRA_USER_QUEUED = "tc_user_queued"
    private const val EXTRA_TIME_OFFSET_MS = "tc_time_offset_ms"

    fun toMediaItem(
        song: Song,
        streamUrl: String,
        coverArtUrl: String?,
        quality: StreamQuality,
        timeOffsetSec: Int = 0,
        userQueued: Boolean = false,
    ): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_SONG_ID, song.id)
            putString(EXTRA_ARTIST_ID, song.artistId)
            putString(EXTRA_ALBUM_ID, song.albumId)
            putString(EXTRA_COVER_ART_ID, song.coverArtId)
            putInt(EXTRA_DURATION_SEC, song.durationSec)
            putBoolean(EXTRA_STARRED, song.starred)
            song.trackNumber?.let { putInt(EXTRA_TRACK_NUM, it) }
            putInt(EXTRA_DISC_NUM, song.discNumber)
            song.year?.let { putInt(EXTRA_YEAR, it) }
            putString(EXTRA_GENRE, song.genre)
            putString(EXTRA_SUFFIX, song.audioQuality.suffix)
            song.audioQuality.bitRateKbps?.let { putInt(EXTRA_BITRATE, it) }
            song.audioQuality.samplingRateHz?.let { putInt(EXTRA_SAMPLE_RATE, it) }
            song.audioQuality.bitDepth?.let { putInt(EXTRA_BIT_DEPTH, it) }
            song.audioQuality.channelCount?.let { putInt(EXTRA_CHANNELS, it) }
            putLong(EXTRA_SIZE, song.audioQuality.sizeBytes)
            if (song.artists.isNotEmpty()) {
                putStringArrayList(EXTRA_ARTISTS_IDS, ArrayList(song.artists.map { it.id.orEmpty() }))
                putStringArrayList(EXTRA_ARTISTS_NAMES, ArrayList(song.artists.map { it.name }))
            }
            if (userQueued) {
                putBoolean(EXTRA_USER_QUEUED, true)
            }
            if (timeOffsetSec > 0) {
                putLong(EXTRA_TIME_OFFSET_MS, timeOffsetSec * 1000L)
            }
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setTrackNumber(song.trackNumber)
            .setDiscNumber(song.discNumber)
            .setDurationMs(song.durationMs.takeIf { it > 0L })
            .setArtworkUri(coverArtUrl?.let(Uri::parse))
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(Uri.parse(streamUrl))
            .setCustomCacheKey(SubsonicUrlBuilder.audioCacheKey(song.id, quality, timeOffsetSec))
            .setMediaMetadata(metadata)
            .build()
    }

    fun isUserQueued(item: MediaItem): Boolean =
        item.mediaMetadata.extras?.getBoolean(EXTRA_USER_QUEUED, false) == true

    fun timeOffsetMs(item: MediaItem?): Long =
        item?.mediaMetadata?.extras?.getLong(EXTRA_TIME_OFFSET_MS, 0L)?.coerceAtLeast(0L) ?: 0L

    fun fromMediaItem(item: MediaItem): Song {
        val meta = item.mediaMetadata
        val extras = meta.extras
        val artistNames = extras?.getStringArrayList(EXTRA_ARTISTS_NAMES).orEmpty()
        val artistIds = extras?.getStringArrayList(EXTRA_ARTISTS_IDS).orEmpty()
        val restoredArtists = artistNames.mapIndexedNotNull { idx, name ->
            val clean = name.trim()
            if (clean.isEmpty()) null
            else ArtistRef(
                id = artistIds.getOrNull(idx)?.takeIf { it.isNotBlank() },
                name = clean,
            )
        }
        return Song(
            id = extras?.getString(EXTRA_SONG_ID) ?: item.mediaId,
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            artistId = extras?.getString(EXTRA_ARTIST_ID),
            artists = restoredArtists,
            album = meta.albumTitle?.toString().orEmpty(),
            albumId = extras?.getString(EXTRA_ALBUM_ID),
            trackNumber = extras?.takeIf { it.containsKey(EXTRA_TRACK_NUM) }?.getInt(EXTRA_TRACK_NUM),
            discNumber = extras?.getInt(EXTRA_DISC_NUM, 1) ?: 1,
            durationSec = extras?.getInt(EXTRA_DURATION_SEC, 0) ?: 0,
            year = extras?.takeIf { it.containsKey(EXTRA_YEAR) }?.getInt(EXTRA_YEAR),
            genre = extras?.getString(EXTRA_GENRE),
            coverArtId = extras?.getString(EXTRA_COVER_ART_ID),
            starred = extras?.getBoolean(EXTRA_STARRED, false) ?: false,
            audioQuality = AudioQuality(
                suffix = extras?.getString(EXTRA_SUFFIX) ?: "mp3",
                bitRateKbps = extras?.takeIf { it.containsKey(EXTRA_BITRATE) }?.getInt(EXTRA_BITRATE),
                samplingRateHz = extras?.takeIf { it.containsKey(EXTRA_SAMPLE_RATE) }?.getInt(EXTRA_SAMPLE_RATE),
                bitDepth = extras?.takeIf { it.containsKey(EXTRA_BIT_DEPTH) }?.getInt(EXTRA_BIT_DEPTH),
                channelCount = extras?.takeIf { it.containsKey(EXTRA_CHANNELS) }?.getInt(EXTRA_CHANNELS),
                sizeBytes = extras?.getLong(EXTRA_SIZE, 0L) ?: 0L,
            ),
        )
    }
}
