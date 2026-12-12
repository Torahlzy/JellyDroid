package dev.jdtech.jellyfin.integration.search

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.logging.AppLog
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.ServerWithAddressesAndUsers
import dev.jdtech.jellyfin.repository.JellyfinRepositoryImpl
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import java.util.concurrent.Semaphore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** 供已授权应用查询当前在线媒体库的只读入口。 */
class LibrarySearchProvider : ContentProvider() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun preferences(): AppPreferences

        fun onlineRepository(): JellyfinRepositoryImpl

        fun jellyfinApi(): JellyfinApi
    }

    private val searchSlots = Semaphore(MAX_CONCURRENT_SEARCHES)

    // 系统先创建 Provider，再调用 Application.onCreate。依赖和会话在首次查询时获取。
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor = query(uri, projection, selection, selectionArgs, sortOrder, null)

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
        cancellationSignal: CancellationSignal?,
    ): Cursor {
        // getCallingPackage 由系统核验，必须在发起协程之前读取调用方身份。
        val caller = callingPackage ?: throw SecurityException("Library search access denied")
        val dependencies =
            EntryPointAccessors.fromApplication(
                checkNotNull(context),
                Dependencies::class.java,
            )
        val preferences = dependencies.preferences()
        requireAuthorized(preferences, caller)

        require(uri.pathSegments == listOf("v1", "search")) { "Unknown library search URI" }
        require(projection == null && selection == null && selectionArgs == null && sortOrder == null) {
            "Library search only accepts URI arguments"
        }
        val keyword = uri.getQueryParameter("q").orEmpty().trim()
        require(keyword.length in 1..MAX_QUERY_LENGTH) { "Invalid library search keyword length" }
        cancellationSignal?.throwIfCanceled()

        if (!searchSlots.tryAcquire()) return resultCursor(SearchStatus.BUSY)
        try {
            val result = runSearch(dependencies, preferences, keyword, cancellationSignal)
            cancellationSignal?.throwIfCanceled()
            requireAuthorized(preferences, caller)
            return result
        } finally {
            searchSlots.release()
        }
    }

    private fun requireAuthorized(preferences: AppPreferences, caller: String) {
        val enabled = preferences.getValue(preferences.externalLibrarySearchEnabled)
        val authorized =
            enabled &&
                preferences.getValue(preferences.externalLibrarySearchPackages)
                    .splitToSequence(',', '，')
                    .any { it.trim() == caller }
        if (!authorized) throw SecurityException("Library search access denied")
    }

    private fun runSearch(
        dependencies: Dependencies,
        preferences: AppPreferences,
        keyword: String,
        cancellationSignal: CancellationSignal?,
    ): Cursor {
        try {
            return runBlocking(Dispatchers.IO) {
                val requestJob = coroutineContext.job
                cancellationSignal?.setOnCancelListener { requestJob.cancel() }
                withTimeoutOrNull(QUERY_TIMEOUT_MILLIS) {
                    search(dependencies, preferences, keyword)
                } ?: resultCursor(SearchStatus.TIMEOUT)
            }
        } catch (error: CancellationException) {
            cancellationSignal?.throwIfCanceled()
            throw error
        } catch (error: Exception) {
            // 网络异常可能含有地址或原始关键词，仅记录异常类型。
            AppLog.w("外部媒体库搜索失败（%s）", error.javaClass.simpleName)
            return resultCursor(SearchStatus.QUERY_FAILED)
        } finally {
            cancellationSignal?.setOnCancelListener(null)
        }
    }

    private suspend fun search(
        dependencies: Dependencies,
        preferences: AppPreferences,
        keyword: String,
    ): Cursor {
        if (preferences.getValue(preferences.offlineMode)) return resultCursor(SearchStatus.OFFLINE)
        val repository = dependencies.onlineRepository()
        repository.initialize()
        val api = dependencies.jellyfinApi()
        val session = activeSession(preferences, api) ?: return resultCursor(SearchStatus.NO_SESSION)

        val items = repository.getSearchItems(keyword, limit = MAX_RESULTS)
        if (preferences.getValue(preferences.offlineMode)) return resultCursor(SearchStatus.OFFLINE)
        if (activeSession(preferences, api) !== session) {
            return resultCursor(SearchStatus.SESSION_CHANGED)
        }
        return resultCursor(SearchStatus.OK, items)
    }

    private fun activeSession(
        preferences: AppPreferences,
        api: JellyfinApi,
    ): ServerWithAddressesAndUsers? {
        val session = api.currentServer ?: return null
        val server = session.server
        val userId = api.userId ?: return null
        return session.takeIf {
            server.id == preferences.getValue(preferences.currentServer) &&
                server.currentUserId == userId &&
                session.users.any { it.id == userId && !it.accessToken.isNullOrBlank() } &&
                session.addresses.any { it.id == server.currentServerAddressId }
        }
    }

    private fun resultCursor(status: SearchStatus, items: List<FindroidItem> = emptyList()): Cursor =
        MatrixCursor(arrayOf("_id", "title", "type")).apply {
            extras = Bundle().apply { putString("status", status.value) }
            for (item in items.take(MAX_RESULTS)) {
                val type = when (item) {
                    is FindroidMovie -> "movie"
                    is FindroidShow -> "series"
                    else -> continue
                }
                addRow(arrayOf(item.id.toString(), item.name, type))
            }
        }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Library search is read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Library search is read-only")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("Library search is read-only")

    private enum class SearchStatus(val value: String) {
        OK("ok"),
        OFFLINE("offline"),
        NO_SESSION("no_session"),
        SESSION_CHANGED("session_changed"),
        QUERY_FAILED("query_failed"),
        TIMEOUT("timeout"),
        BUSY("busy"),
    }

    private companion object {
        const val MAX_QUERY_LENGTH = 128
        const val MAX_RESULTS = 20
        const val QUERY_TIMEOUT_MILLIS = 10_000L
        const val MAX_CONCURRENT_SEARCHES = 2
    }
}
