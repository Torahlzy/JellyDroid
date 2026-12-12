package dev.jdtech.jellyfin.repository

import android.content.Context
import androidx.paging.PagingData
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.FilterValues
import dev.jdtech.jellyfin.models.FindroidCollection
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemImage
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidNamedItem
import dev.jdtech.jellyfin.models.FindroidPerson
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidSegment
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.ItemMetadataEdit
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.models.SortOrder
import dev.jdtech.jellyfin.models.toFindroidEpisode
import dev.jdtech.jellyfin.models.toFindroidMovie
import dev.jdtech.jellyfin.models.toFindroidSeason
import dev.jdtech.jellyfin.models.toFindroidSegment
import dev.jdtech.jellyfin.models.toFindroidShow
import dev.jdtech.jellyfin.models.toFindroidSource
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.PublicSystemInfo
import org.jellyfin.sdk.model.api.UserConfiguration

class JellyfinRepositoryOfflineImpl(
    private val context: Context,
    private val jellyfinApi: JellyfinApi,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
) : JellyfinRepository {

    override suspend fun initialize() {
        jellyfinApi.initialize(database, appPreferences)
    }

    override suspend fun getPublicSystemInfo(): PublicSystemInfo {
        throw Exception("System info not available in offline mode")
    }

    override suspend fun getUserViews(): List<BaseItemDto> {
        return emptyList()
    }

    override suspend fun getMovie(itemId: UUID): FindroidMovie =
        withContext(Dispatchers.IO) {
            database.getMovie(itemId).toFindroidMovie(database, jellyfinApi.userId!!)
        }

    override suspend fun getShow(itemId: UUID): FindroidShow =
        withContext(Dispatchers.IO) {
            database.getShow(itemId).toFindroidShow(database, jellyfinApi.userId!!)
        }

    override suspend fun getSeason(itemId: UUID): FindroidSeason =
        withContext(Dispatchers.IO) {
            database.getSeason(itemId).toFindroidSeason(database, jellyfinApi.userId!!)
        }

    override suspend fun getEpisode(itemId: UUID): FindroidEpisode =
        withContext(Dispatchers.IO) {
            database.getEpisode(itemId).toFindroidEpisode(database, jellyfinApi.userId!!)
        }

    override suspend fun getLibraries(): List<FindroidCollection> {
        return emptyList()
    }

    override suspend fun getItem(itemId: UUID): FindroidItem? {
        return null
    }

    override suspend fun getItems(
        parentId: UUID?,
        includeTypes: List<BaseItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        startIndex: Int?,
        limit: Int?,
        genreIds: List<UUID>?,
        genres: List<String>?,
        studioIds: List<UUID>?,
        tags: List<String>?,
        officialRatings: List<String>?,
        years: List<Int>?,
        personIds: List<UUID>?,
    ): List<FindroidItem> {
        // 离线时的 Room 未存剧本标签、类别等字段，无法在本地做这类浏览，只能返回空
        return emptyList()
    }

    override suspend fun getItemsPaging(
        parentId: UUID?,
        includeTypes: List<BaseItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        genreIds: List<UUID>?,
        genres: List<String>?,
        studioIds: List<UUID>?,
        tags: List<String>?,
        officialRatings: List<String>?,
        years: List<Int>?,
        personIds: List<UUID>?,
    ): Flow<PagingData<FindroidItem>> {
        TODO("Not yet implemented")
    }

    override suspend fun getPerson(personId: UUID): FindroidPerson {
        TODO("Not yet implemented")
    }

    override suspend fun getPersonItems(
        personIds: List<UUID>,
        includeTypes: List<BaseItemKind>?,
        recursive: Boolean,
    ): List<FindroidItem> {
        TODO("Not yet implemented")
    }

    // 离线时的 Room 未存类别、制片公司、人物等维度，无法在本地完成这类浏览；
    // 这些入口挂在联网才有的搜索页里，离线模式下用户本就走不到
    override suspend fun getGenres(): List<FindroidNamedItem> = emptyList()

    override suspend fun getStudios(): List<FindroidNamedItem> = emptyList()

    override suspend fun getPersons(
        personTypes: List<String>,
        limit: Int,
        searchTerm: String?,
    ): List<FindroidPerson> = emptyList()

    override suspend fun getFilterValues(): FilterValues = FilterValues()

    // 收藏列表入口挂在联网才有的「媒体」页里，离线模式下用户走不到；
    // 这里返回空列表而不是抛 NotImplementedError，避免将来入口放开时直接崩溃
    override suspend fun getFavoriteItems(sortBy: SortBy, sortOrder: SortOrder): List<FindroidItem> =
        emptyList()

    override suspend fun getSearchItems(query: String, limit: Int?): List<FindroidItem> {
        return withContext(Dispatchers.IO) {
            // 分隔符与字母数字边界替换成 % 通配，见 toOfflineLikePattern，
            // 使「mida242」也能命中「mida-242」这类带连字符的标题
            val pattern = toOfflineLikePattern(query)
            val movies =
                database
                    .searchMovies(appPreferences.getValue(appPreferences.currentServer)!!, pattern)
                    .map { it.toFindroidMovie(database, jellyfinApi.userId!!) }
            val shows =
                database
                    .searchShows(appPreferences.getValue(appPreferences.currentServer)!!, pattern)
                    .map { it.toFindroidShow(database, jellyfinApi.userId!!) }
            val episodes =
                database
                    .searchEpisodes(appPreferences.getValue(appPreferences.currentServer)!!, pattern)
                    .map { it.toFindroidEpisode(database, jellyfinApi.userId!!) }
            val items = movies + shows + episodes
            limit?.let { items.take(it) } ?: items
        }
    }

    override suspend fun getSuggestions(): List<FindroidItem> {
        return emptyList()
    }

    // 首页在离线模式下不可达，此实现只为满足接口对称；本地 userdata 没有最后播放时间戳，
    // 无法像在线那样按播放时间倒序，只能给出有进度的条目
    override suspend fun getPlaybackHistory(): List<FindroidItem> {
        return withContext(Dispatchers.IO) {
            val movies =
                database
                    .getMoviesByServerId(appPreferences.getValue(appPreferences.currentServer)!!)
                    .map { it.toFindroidMovie(database, jellyfinApi.userId!!) }
                    .filter { it.playbackPositionTicks > 0 || it.played }
            val episodes =
                database
                    .getEpisodesByServerId(appPreferences.getValue(appPreferences.currentServer)!!)
                    .map { it.toFindroidEpisode(database, jellyfinApi.userId!!) }
                    .filter { it.playbackPositionTicks > 0 || it.played }
            movies + episodes
        }
    }

    override suspend fun getLatestMedia(parentId: UUID): List<FindroidItem> {
        return emptyList()
    }

    override suspend fun getSeasons(seriesId: UUID, offline: Boolean): List<FindroidSeason> =
        withContext(Dispatchers.IO) {
            database.getSeasonsByShowId(seriesId).map {
                it.toFindroidSeason(database, jellyfinApi.userId!!)
            }
        }

    override suspend fun getNextUp(seriesId: UUID?): List<FindroidEpisode> {
        return withContext(Dispatchers.IO) {
            val result = mutableListOf<FindroidEpisode>()
            val shows =
                database
                    .getShowsByServerId(appPreferences.getValue(appPreferences.currentServer)!!)
                    .filter { if (seriesId != null) it.id == seriesId else true }
            for (show in shows) {
                val episodes = database.getEpisodesByShowId(show.id)
                if (episodes.isEmpty()) continue

                val userId = getUserId()
                // 先确定候选，再读取媒体源和 Trickplay，避免为整部剧构造播放数据。
                val playedIds = database.getPlayedEpisodeIds(show.id, userId).toHashSet()
                val indexOfLastPlayed = episodes.indexOfLast { it.id in playedIds }
                val nextEpisode = episodes.getOrNull(indexOfLastPlayed + 1) ?: continue
                val item = nextEpisode.toFindroidEpisode(database, userId)
                if (item.playbackPositionTicks == 0L) result.add(item)
            }
            result
        }
    }

    override suspend fun getEpisodes(
        seriesId: UUID,
        seasonId: UUID,
        fields: List<ItemFields>?,
        startItemId: UUID?,
        limit: Int?,
        offline: Boolean,
    ): List<FindroidEpisode> =
        withContext(Dispatchers.IO) {
            val items =
                database.getEpisodesBySeasonId(seasonId).map {
                    it.toFindroidEpisode(database, jellyfinApi.userId!!)
                }
            if (startItemId != null) return@withContext items.dropWhile { it.id != startItemId }
            items
        }

    override suspend fun getMediaSources(itemId: UUID, includePath: Boolean): List<FindroidSource> =
        withContext(Dispatchers.IO) {
            database.getSources(itemId).map { it.toFindroidSource(database) }
        }

    override suspend fun getStreamUrl(itemId: UUID, mediaSourceId: String): String {
        TODO("Not yet implemented")
    }

    override suspend fun getSegments(itemId: UUID): List<FindroidSegment> =
        withContext(Dispatchers.IO) { database.getSegments(itemId).map { it.toFindroidSegment() } }

    override suspend fun getTrickplayData(itemId: UUID, width: Int, index: Int): ByteArray? =
        withContext(Dispatchers.IO) {
            try {
                val sources =
                    File(context.filesDir, "trickplay/$itemId").listFiles()
                        ?: return@withContext null
                File(sources.first(), index.toString()).takeIf { it.isFile }?.readBytes()
            } catch (_: Exception) {
                null
            }
        }

    override suspend fun postCapabilities() {}

    override suspend fun postPlaybackStart(itemId: UUID) {}

    override suspend fun postPlaybackStop(
        itemId: UUID,
        positionTicks: Long,
        playedPercentage: Int,
    ) {
        withContext(Dispatchers.IO) {
            when {
                playedPercentage < 10 -> {
                    database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, 0)
                    database.setPlayed(jellyfinApi.userId!!, itemId, false)
                }
                playedPercentage > 90 -> {
                    database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, 0)
                    database.setPlayed(jellyfinApi.userId!!, itemId, true)
                }
                else -> {
                    database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, positionTicks)
                    database.setPlayed(jellyfinApi.userId!!, itemId, false)
                }
            }
            database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
        }
    }

    override suspend fun postPlaybackProgress(
        itemId: UUID,
        positionTicks: Long,
        isPaused: Boolean,
    ) {
        withContext(Dispatchers.IO) {
            database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, positionTicks)
            database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
        }
    }

    private val _favoriteChanges = MutableSharedFlow<JellyfinRepository.FavoriteChange>()
    override val favoriteChanges = _favoriteChanges.asSharedFlow()

    override suspend fun setFavorite(itemId: UUID, isFavorite: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (database.queueFavorite(getUserId(), itemId, isFavorite) == 0) return@withContext false
            _favoriteChanges.emit(JellyfinRepository.FavoriteChange(itemId, isFavorite))
            true
        }

    override suspend fun markAsPlayed(itemId: UUID) {
        withContext(Dispatchers.IO) {
            database.setPlayed(jellyfinApi.userId!!, itemId, true)
            database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, 0)
            database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
        }
    }

    override suspend fun markAsUnplayed(itemId: UUID) {
        withContext(Dispatchers.IO) {
            database.setPlayed(jellyfinApi.userId!!, itemId, false)
            database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
        }
    }

    // 离线时看的是本地库，服务器上的图片本就取不到，返回空列表与「没有图片可删」的界面语义一致
    override suspend fun getItemImages(itemId: UUID): List<FindroidItemImage> = emptyList()

    override suspend fun deleteItemImages(itemId: UUID, images: List<FindroidItemImage>) {
        throw Exception("Deleting item images is not available in offline mode")
    }

    // 离线时没有可写的服务器，图片上传无法完成
    override suspend fun setItemImage(
        itemId: UUID,
        imageType: ImageType,
        imageBytes: ByteArray,
    ) {
        throw Exception("Setting item images is not available in offline mode")
    }

    // 离线时连不上服务器，字幕无处可传
    override suspend fun uploadSubtitle(
        itemId: UUID,
        subtitleBytes: ByteArray,
        language: String,
        format: String,
    ) {
        throw Exception("Uploading subtitles is not available in offline mode")
    }

    // 离线时读的是本地库，服务器上的 nfo 本就不存在，返回空表单与「无内容可编辑」的界面语义一致
    override suspend fun getItemMetadata(itemId: UUID): ItemMetadataEdit = ItemMetadataEdit()

    override suspend fun updateItemMetadata(itemId: UUID, metadata: ItemMetadataEdit) {
        throw Exception("Updating item metadata is not available in offline mode")
    }

    override suspend fun deleteItem(itemId: UUID) {
        throw Exception("Deleting items is not available in offline mode")
    }

    override fun getBaseUrl(): String {
        return ""
    }

    override suspend fun updateDeviceName(name: String) {
        TODO("Not yet implemented")
    }

    override suspend fun getUserConfiguration(): UserConfiguration? {
        return null
    }

    override suspend fun getDownloads(): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<FindroidItem>()
            items.addAll(
                database
                    .getMoviesByServerId(appPreferences.getValue(appPreferences.currentServer)!!)
                    .map { it.toFindroidMovie(database, jellyfinApi.userId!!) }
            )
            items.addAll(
                database
                    .getShowsByServerId(appPreferences.getValue(appPreferences.currentServer)!!)
                    .map { it.toFindroidShow(database, jellyfinApi.userId!!) }
            )
            items
        }

    override fun getUserId(): UUID {
        return jellyfinApi.userId!!
    }
}
