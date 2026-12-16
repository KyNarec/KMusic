package com.kynarec.kmusic.data.repository

import androidx.annotation.OptIn
import androidx.media3.common.util.Log
import androidx.media3.common.util.UnstableApi
import com.kynarec.kmusic.data.db.dao.AlbumDao
import com.kynarec.kmusic.data.db.dao.ArtistDao
import com.kynarec.kmusic.data.db.dao.PlaylistDao
import com.kynarec.kmusic.data.db.dao.SongDao
import com.kynarec.kmusic.data.db.entities.Album
import com.kynarec.kmusic.data.db.entities.Artist
import com.kynarec.kmusic.data.db.entities.Playlist
import com.kynarec.kmusic.data.db.entities.Song
import com.kynarec.kmusic.data.db.entities.SongAlbumMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LibraryRepository(
    private val songDao: SongDao,
    private val playlistDao: PlaylistDao,
    private val albumDao: AlbumDao,
    private val artistDao: ArtistDao
) {
    private val tag = "LibraryRepository"

    suspend fun removeNotLikedAlbums() {
        albumDao.deleteUnbookmarkedAlbums()
    }

    suspend fun removeNotLikedArtists() {
        artistDao.deleteUnbookmarkedArtists()
    }

    suspend fun maybeAddSongToDB(song: Song) = withContext(Dispatchers.IO) {
        if (songDao.getSongById(song.id) != null) return@withContext
        songDao.insertSong(song)
    }

    suspend fun toggleFavoriteSong(song: Song) = withContext(Dispatchers.IO) {
        songDao.updateLikedAt(song.id, song.toggleLike().likedAt)
    }

    @OptIn(UnstableApi::class)
    suspend fun toggleFavoriteAlbum(album: Album, albumSongs: List<Song>) = withContext(Dispatchers.IO) {
        val updated = album.toggleBookmark()
        albumDao.upsertAlbum(updated)

        // it was bookmarked before
        if (album.bookmarkedAt != null) {
            albumDao.getSongsForAlbum(album.id).forEach { song ->
                albumDao.removeSongFromAlbum(album.id, song.id)
            }
        } else {
            Log.i(tag, "Adding ${albumSongs.size} songs to album ${album.title}")
            albumSongs.forEachIndexed { index, it ->
                Log.i(tag, "Upserting song: $it")
                songDao.upsertSong(it)
                Log.i(tag, "inserting song to album")
                albumDao.insertSongToAlbum(
                    SongAlbumMap(
                        it.id,
                        album.id,
                        index
                    )
                )
            }
        }
    }

    suspend fun toggleFavoriteArtist(artist: Artist) = withContext(Dispatchers.IO) {
        val updated = artist.toggleBookmark()
        artistDao.updateArtist(updated)
    }

    suspend fun deletePlaylist(playlist: Playlist) = withContext(Dispatchers.IO) {
        playlistDao.deletePlaylist(playlist)
    }
}
