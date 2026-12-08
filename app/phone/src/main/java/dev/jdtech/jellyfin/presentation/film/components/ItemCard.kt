package dev.jdtech.jellyfin.presentation.film.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R
import dev.jdtech.jellyfin.core.presentation.dummy.dummyEpisode
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.models.FindroidBoxSet
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.models.isDownloaded
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.heroSharedBounds
import dev.jdtech.jellyfin.utils.formatWithTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val shortDateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ItemCard(
    item: FindroidItem,
    direction: Direction,
    onClick: (FindroidItem) -> Unit,
    // 长按回调；仅下载页传入，弹出条目操作菜单
    onLongClick: (() -> Unit)? = null,
    // 右上角「保存到下载文件夹」图标回调；为 null 时不显示该图标（非下载页无此入口）
    onExportClick: (() -> Unit)? = null,
    // 可选宽高比覆盖，透传给封面
    aspectRatio: Float? = null,
    // 无封面时展示的占位图标（drawable 资源），透传给封面
    @DrawableRes placeholderIconRes: Int? = null,
    // 网格布局中宽度由单元格决定时置 true：卡片铺满可用宽度，进度条同步按实际宽度计算
    isWidthAdaptive: Boolean = false,
    // 共享元素来源 key；同一电影在首页多个分区出现时必须由调用方传入不同值
    heroKey: String? = null,
    sortBy: SortBy? = null,
    modifier: Modifier = Modifier,
) {
    val width =
        when (direction) {
            Direction.HORIZONTAL -> 260
            Direction.VERTICAL -> 150
        }
    val haptics = LocalHapticFeedback.current
    Column(
        modifier =
            modifier
                .then(
                    if (isWidthAdaptive) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier.width(width.dp)
                    }
                )
                .clip(MaterialTheme.shapes.small)
                .then(
                    if (onLongClick != null) {
                        Modifier.combinedClickable(
                            onClick = { onClick(item) },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongClick()
                            },
                        )
                    } else {
                        Modifier.clickable(onClick = { onClick(item) })
                    }
                )
    ) {
        Surface(shape = MaterialTheme.shapes.small) {
            BoxWithConstraints {
                val cardWidth = if (isWidthAdaptive) maxWidth.value.toInt() else width
                Box {
                    ItemPoster(
                        item = item,
                        direction = direction,
                        aspectRatio = aspectRatio,
                        placeholderIconRes = placeholderIconRes,
                        // 电影封面与电影详情页头部建立共享元素 morph；其他类型暂无对应落点
                        modifier =
                            if (item is FindroidMovie) {
                                Modifier.heroSharedBounds(
                                    key = heroKey ?: "movie-hero-${item.id}"
                                )
                            } else {
                                Modifier
                            },
                    )
                    Row(
                        modifier =
                            Modifier.align(Alignment.TopEnd)
                                .padding(MaterialTheme.spacings.small),
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
                    ) {
                        // 封面多半取自合集内部条目，用角标让用户知道这是合集而非单个影片
                        if (item is FindroidBoxSet) BoxSetBadge()
                        // 下载页条目必然已下载，「已下载」角标与保存图标语义重复，有保存入口时省略角标
                        if (onExportClick == null && item.isDownloaded()) DownloadedBadge()
                        if (item.played) PlayedBadge()
                        item.unplayedItemCount?.takeIf { it > 0 }?.let { ItemCountBadge(it) }
                        onExportClick?.let { onExport -> ExportBadge(onClick = onExport) }
                    }
                    if (direction == Direction.HORIZONTAL) {
                        ProgressBar(
                            item = item,
                            width = cardWidth,
                            modifier =
                                Modifier.align(Alignment.BottomStart)
                                    .padding(MaterialTheme.spacings.small),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(MaterialTheme.spacings.extraSmall))
        Text(
            text = if (item is FindroidEpisode) item.seriesName else item.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (item is FindroidEpisode) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (item is FindroidEpisode) {
            Text(
                text =
                    stringResource(
                        id = R.string.episode_name_extended,
                        item.parentIndexNumber,
                        item.indexNumber,
                        item.name,
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item is FindroidMovie && sortBy != null) {
            MovieSortDetail(movie = item, sortBy = sortBy)
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun MovieSortDetail(movie: FindroidMovie, sortBy: SortBy) {
    val (label, value) =
        when (sortBy) {
            SortBy.NAME, SortBy.RANDOM, SortBy.SERIES_DATE_PLAYED -> return
            SortBy.IMDB_RATING ->
                R.string.sort_by_options_1 to movie.communityRating?.let { "%.1f".format(it) }
            SortBy.PARENTAL_RATING ->
                R.string.sort_by_options_2 to movie.officialRating?.takeIf { it.isNotBlank() }
            SortBy.DATE_ADDED -> R.string.sort_by_options_3 to movie.dateCreated?.formatWithTime()
            SortBy.DATE_PLAYED -> R.string.sort_by_options_4 to movie.lastPlayedDate?.formatWithTime()
            SortBy.RELEASE_DATE ->
                R.string.sort_by_options_5 to movie.premiereDate?.format(shortDateFormatter)
        }
    Text(
        text =
            stringResource(
                R.string.movie_sort_detail,
                stringResource(label),
                value ?: stringResource(R.string.movie_sort_value_unavailable),
            ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 下载页专属：条目右上角「保存到下载文件夹」图标，比普通角标稍大且可点击。 */
@Composable
private fun ExportBadge(onClick: () -> Unit, modifier: Modifier = Modifier) {
    BaseBadge(
        modifier =
            modifier
                .defaultMinSize(minWidth = 28.dp, minHeight = 28.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_download),
            contentDescription = stringResource(R.string.download_export_title),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(20.dp).align(Alignment.Center),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ItemCardPreviewMovie() {
    FindroidTheme { ItemCard(item = dummyMovie, direction = Direction.HORIZONTAL, onClick = {}) }
}

@Preview(showBackground = true)
@Composable
private fun ItemCardPreviewMovieVertical() {
    FindroidTheme {
        ItemCard(
            item = dummyMovie,
            direction = Direction.VERTICAL,
            onClick = {},
            sortBy = SortBy.DATE_ADDED,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ItemCardPreviewEpisode() {
    FindroidTheme { ItemCard(item = dummyEpisode, direction = Direction.HORIZONTAL, onClick = {}) }
}

@Preview(showBackground = true)
@Composable
private fun ItemCardPreviewEpisodeVertical() {
    FindroidTheme { ItemCard(item = dummyEpisode, direction = Direction.VERTICAL, onClick = {}) }
}
