package com.tunecloud.app.data.api

import com.tunecloud.app.data.api.dto.SubsonicEnvelope
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url

interface OpenSubsonicApi {

    @GET
    suspend fun pingUrl(@Url fullUrl: String): SubsonicEnvelope

    @GET("rest/ping.view")
    suspend fun ping(): SubsonicEnvelope

    @GET("rest/getAlbumList2.view")
    suspend fun getAlbumList2(
        @Query("type") type: String,
        @Query("size") size: Int = 30,
        @Query("offset") offset: Int = 0,
    ): SubsonicEnvelope

    @GET("rest/getArtists.view")
    suspend fun getArtists(): SubsonicEnvelope

    @GET("rest/getArtist.view")
    suspend fun getArtist(@Query("id") id: String): SubsonicEnvelope

    @GET("rest/getArtistInfo2.view")
    suspend fun getArtistInfo2(
        @Query("id") id: String,
        @Query("count") count: Int = 12,
    ): SubsonicEnvelope

    @GET("rest/getTopSongs.view")
    suspend fun getTopSongs(
        @Query("artist") artist: String? = null,
        @Query("id") id: String? = null,
        @Query("count") count: Int = 15,
    ): SubsonicEnvelope

    @GET("rest/getAlbum.view")
    suspend fun getAlbum(@Query("id") id: String): SubsonicEnvelope

    @GET("rest/getSong.view")
    suspend fun getSong(@Query("id") id: String): SubsonicEnvelope

    @GET("rest/getRandomSongs.view")
    suspend fun getRandomSongs(@Query("size") size: Int = 50): SubsonicEnvelope

    @GET("rest/getStarred2.view")
    suspend fun getStarred2(): SubsonicEnvelope

    @GET("rest/search3.view")
    suspend fun search3(
        @Query("query") query: String,
        @Query("artistCount") artistCount: Int = 20,
        @Query("albumCount") albumCount: Int = 20,
        @Query("songCount") songCount: Int = 40,
    ): SubsonicEnvelope

    @GET("rest/star.view")
    suspend fun star(
        @Query("id") songId: String? = null,
        @Query("albumId") albumId: String? = null,
        @Query("artistId") artistId: String? = null,
    ): SubsonicEnvelope

    @GET("rest/unstar.view")
    suspend fun unstar(
        @Query("id") songId: String? = null,
        @Query("albumId") albumId: String? = null,
        @Query("artistId") artistId: String? = null,
    ): SubsonicEnvelope

    @GET("rest/getPlaylists.view")
    suspend fun getPlaylists(): SubsonicEnvelope

    @GET("rest/getPlaylist.view")
    suspend fun getPlaylist(@Query("id") id: String): SubsonicEnvelope

    @GET("rest/createPlaylist.view")
    suspend fun createPlaylist(
        @Query("name") name: String,
        @Query("songId") songIds: List<String> = emptyList(),
    ): SubsonicEnvelope

    @GET("rest/updatePlaylist.view")
    suspend fun updatePlaylist(
        @Query("playlistId") playlistId: String,
        @Query("name") name: String? = null,
        @Query("songIdToAdd") songIdsToAdd: List<String> = emptyList(),
        @Query("songIndexToRemove") songIndicesToRemove: List<Int> = emptyList(),
    ): SubsonicEnvelope

    @GET("rest/deletePlaylist.view")
    suspend fun deletePlaylist(@Query("id") id: String): SubsonicEnvelope

    @GET("rest/getLyricsBySongId.view")
    suspend fun getLyricsBySongId(@Query("id") id: String): SubsonicEnvelope

    @GET("rest/getLyrics.view")
    suspend fun getLyrics(
        @Query("artist") artist: String?,
        @Query("title") title: String?,
    ): SubsonicEnvelope

    @GET("rest/scrobble.view")
    suspend fun scrobble(
        @Query("id") id: String,
        @Query("submission") submission: Boolean,
        @Query("time") timeMs: Long = System.currentTimeMillis(),
    ): SubsonicEnvelope

    @GET("rest/savePlayQueue.view")
    suspend fun savePlayQueue(
        @Query("id") songIds: List<String>,
        @Query("current") currentId: String?,
        @Query("position") positionMs: Long,
    ): SubsonicEnvelope

    @GET("rest/getPlayQueue.view")
    suspend fun getPlayQueue(): SubsonicEnvelope

    @GET("rest/startScan.view")
    suspend fun startScan(): SubsonicEnvelope

    @GET("rest/getScanStatus.view")
    suspend fun getScanStatus(): SubsonicEnvelope
}
