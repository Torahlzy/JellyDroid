# Findroid 媒体库搜索接口 v1

Android 应用可以用 `ContentResolver.query()` 查询 Findroid 当前服务器的媒体库。Findroid 使用当前选中的 Jellyfin 登录账号，只返回该账号能搜索到的电影和剧集条目。已有登录会话可在后台恢复，调用前无需打开 Findroid 首页。

## 用户授权

1. 在 Findroid 选定服务器和账号，保持在线模式。
2. 打开「设置 → 下载与网络 → 外部媒体库搜索」，在「获准应用包名」填入调用方安装包的完整 `applicationId`。多个包名用逗号分隔。
3. 打开「允许其他应用搜索媒体库」。开关默认关闭，包名列表默认为空。关闭开关或删除包名即可撤销授权。

授权按包名匹配，适用于 Findroid 后续选中的服务器和账号。调用方通过 Android 提供的身份识别，查询参数里无需提交包名或 Jellyfin 凭据。

## 声明 Provider 可见性

调用方在自己的 `AndroidManifest.xml` 中，将所支持的 Provider 声明到 `<manifest>` 下的 `<queries>`。面向 Android 11（API 30）及以上版本时，这可让调用方发现 Provider。

```xml
<queries>
    <provider android:authorities="com.torah.my.jellyfin.librarysearch" />
    <!-- 仅在需要支持 Findroid staging 版时添加。 -->
    <provider android:authorities="com.torah.my.jellyfin.staging.librarysearch" />
</queries>
```

## 查询协议

| 项目 | 值 |
| --- | --- |
| URI | `content://com.torah.my.jellyfin.librarysearch/v1/search` |
| staging 版 authority | `com.torah.my.jellyfin.staging.librarysearch` |
| 查询参数 | `q`，片名或番号，去除首尾空白后长度为 1–128 个 UTF-16 代码单元。请用 `Uri.Builder.appendQueryParameter()` 编码。 |
| `query()` 其他参数 | `projection`、`selection`、`selectionArgs`、`sortOrder` 均传 `null`。可附带 `CancellationSignal`。 |
| 结果范围 | 每次最多 20 条，沿用 Findroid 内置搜索的匹配和结果顺序。v1 支持电影与整部剧集的条目搜索。 |

`Cursor` 的列均为字符串。

| 列名 | 含义 |
| --- | --- |
| `_id` | 当前 Jellyfin 服务器内的条目 UUID。 |
| `title` | 标题。 |
| `type` | `movie` 表示电影，`series` 表示整部剧集。 |

标题搜索可能匹配多个条目。`series` 命中表示存在剧集条目，某一季或某一集是否可用需另行确认。

读取 `cursor.extras.getString("status")` 后再判断行数。

| `status` | 含义 |
| --- | --- |
| `ok` | 查询完成。零行表示当前账号没有搜索到匹配条目。 |
| `offline` | Findroid 处于离线模式，当前服务器的媒体库无法查询。 |
| `no_session` | 没有可用于搜索的当前服务器和已登录账号。 |
| `session_changed` | 查询期间会话发生变化，可以重新查询。 |
| `query_failed` | 查询失败，例如服务器不可达或拒绝请求。 |
| `timeout` | 查询超出 10 秒的处理时限。 |
| `busy` | Findroid 同时已有两次外部查询正在处理，稍后重试。 |

关闭开关或调用方未获授权时会抛出 `SecurityException`。URI 路径或参数无效时会抛出 `IllegalArgumentException`。取消查询会收到 `OperationCanceledException`。Findroid 未安装、版本不含该功能或 authority 配错时，调用方应将其显示为接口不可用。仅当状态为 `ok` 时才用行数判断有无匹配项。

## Kotlin 调用示例

在后台线程调用此函数，例如在协程的 `Dispatchers.IO` 中。需要取消时，由调用方调用所传 `CancellationSignal` 的 `cancel()`。

```kotlin
import android.content.ContentResolver
import android.net.Uri
import android.os.CancellationSignal

data class LibraryHit(val id: String, val title: String, val type: String)

data class LibrarySearchResult(val status: String, val items: List<LibraryHit>)

fun searchFindroidLibrary(
    resolver: ContentResolver,
    keyword: String,
    authority: String = "com.torah.my.jellyfin.librarysearch",
    cancellationSignal: CancellationSignal? = null,
): LibrarySearchResult? {
    val uri = Uri.Builder()
        .scheme(ContentResolver.SCHEME_CONTENT)
        .authority(authority)
        .appendPath("v1")
        .appendPath("search")
        .appendQueryParameter("q", keyword)
        .build()

    return resolver.query(uri, null, null, null, null, cancellationSignal)?.use { cursor ->
        val status = cursor.extras.getString("status") ?: "unknown"
        if (status != "ok") return@use LibrarySearchResult(status, emptyList())

        val id = cursor.getColumnIndexOrThrow("_id")
        val title = cursor.getColumnIndexOrThrow("title")
        val type = cursor.getColumnIndexOrThrow("type")
        val hits = buildList {
            while (cursor.moveToNext()) {
                add(LibraryHit(cursor.getString(id), cursor.getString(title), cursor.getString(type)))
            }
        }
        LibrarySearchResult(status, hits)
    }
}
```
