package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.film.presentation.collection.CollectionAction
import dev.jdtech.jellyfin.models.CollectionSection
import dev.jdtech.jellyfin.models.CoverDisplayMode
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.GridCellsAdaptiveWithMinColumns

// 横图封面的最小宽度（dp）：窄屏排一列，折叠屏展开等宽屏可放下两列
internal const val LANDSCAPE_COVER_MIN_WIDTH_DP = 300

/**
 * 分组条目网格。
 *
 * [coverMode] 由「我喜欢」页与合集页从偏好读出后传入（与媒体库列表共用），下载页不传，保持竖图。
 * [bottomContentPadding] 供浮在内容之上的底部标签栏让位；普通页面沿用默认间距即可。
 */
@Composable
fun CollectionGrid(
    sections: List<CollectionSection>,
    innerPadding: PaddingValues,
    onAction: (CollectionAction) -> Unit,
    coverMode: CoverDisplayMode = CoverDisplayMode.defaultValue,
    bottomContentPadding: Dp = MaterialTheme.spacings.default,
    // 下载页专属：点击条目右上角保存图标时回调；为 null 时不显示该图标
    onItemExport: ((FindroidItem) -> Unit)? = null,
    // 下载页专属：长按条目弹出操作菜单时回调；为 null 时不支持长按
    onItemMenu: ((FindroidItem) -> Unit)? = null,
    sortBy: SortBy? = null,
) {
    val isLandscape = coverMode == CoverDisplayMode.LANDSCAPE

    LazyVerticalGrid(
        columns =
            if (isLandscape) {
                GridCells.Adaptive(minSize = LANDSCAPE_COVER_MIN_WIDTH_DP.dp)
            } else {
                GridCellsAdaptiveWithMinColumns(minSize = 160.dp, minColumns = 2)
            },
        modifier = Modifier.padding(innerPadding).fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = MaterialTheme.spacings.default,
                top = MaterialTheme.spacings.default,
                end = MaterialTheme.spacings.default,
                bottom = bottomContentPadding,
            ),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.default),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.default),
    ) {
        sections.forEach { section ->
            stickyHeader {
                Card {
                    Text(
                        text = section.name.asString(),
                        modifier =
                            Modifier.padding(
                                horizontal = MaterialTheme.spacings.medium,
                                vertical = MaterialTheme.spacings.medium,
                            ),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            items(items = section.items, key = { it.id }) { item ->
                // 横图模式下所有条目统一铺满单元格；竖图模式保留分集原有的 16:9 剧照形态
                val direction =
                    if (isLandscape || item is FindroidEpisode) Direction.HORIZONTAL
                    else Direction.VERTICAL
                ItemCard(
                    item = item,
                    direction = direction,
                    // 横图封面沿用首页 banner 的宽高比，竖图走默认 2:3
                    aspectRatio = if (isLandscape) BANNER_ASPECT_RATIO else null,
                    isWidthAdaptive = isLandscape,
                    sortBy = sortBy,
                    onClick = { onAction(CollectionAction.OnItemClick(item)) },
                    onLongClick = onItemMenu?.let { callback -> { callback(item) } },
                    onExportClick = onItemExport?.let { callback -> { callback(item) } },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}
