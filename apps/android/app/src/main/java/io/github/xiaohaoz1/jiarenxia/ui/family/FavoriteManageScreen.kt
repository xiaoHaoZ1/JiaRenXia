package io.github.xiaohaoz1.jiarenxia.ui.family

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModel
import io.github.xiaohaoz1.jiarenxia.domain.ObserveFamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.PersonOverview
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.ChipTone
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DoubleRule
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PersonAvatar
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.SectionHeader
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.TitleChip
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxStyle
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 常用家人管理页状态：已置顶（有序）与可添加的健在家人。 */
data class FavoriteManageUiState(
    val loading: Boolean = true,
    val pinned: List<PersonOverview> = emptyList(),
    val candidates: List<PersonOverview> = emptyList()
)

/**
 * 常用家人管理页 ViewModel：读取完整家庭视图与置顶偏好，
 * 仅允许健在且非本人的家人进入；删除/切换家庭后的旧 ID 同样自动清理。
 */
@HiltViewModel
class FavoriteManageViewModel @Inject constructor(
    observeOverview: ObserveFamilyOverview,
    private val settings: SettingsRepository
) : ViewModel() {

    val ui: StateFlow<FavoriteManageUiState> =
        combine(observeOverview(), settings.familyFavoriteIds) { ov, rawIds ->
            if (ov == null) {
                FavoriteManageUiState(loading = false)
            } else {
                val validIds = FamilyHomeModel.sanitizeFavoriteIds(ov, rawIds)
                if (validIds != rawIds) {
                    viewModelScope.launch { settings.setFamilyFavoriteIds(validIds) }
                }
                val pinnedSet = validIds.toSet()
                val pinned = validIds.mapNotNull { ov.byId[it] }
                val selfId = ov.self.person.id
                val candidates = (ov.core + ov.others).filter {
                    val p = it.person
                    p.id != selfId &&
                        p.livingStatus == LivingStatus.ALIVE &&
                        p.id !in pinnedSet
                }
                FavoriteManageUiState(
                    loading = false,
                    pinned = pinned,
                    candidates = candidates
                )
            }
        }.flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                FavoriteManageUiState()
            )

    /** 添加常用家人（仅接受当前健在且非本人的人物）。 */
    fun add(personId: String) {
        if (personId.isBlank()) return
        viewModelScope.launch { settings.addFamilyFavorite(personId) }
    }

    /** 取消常用。 */
    fun remove(personId: String) {
        viewModelScope.launch { settings.removeFamilyFavorite(personId) }
    }

    fun moveUp(personId: String) {
        viewModelScope.launch { settings.moveFamilyFavorite(personId, -1) }
    }

    fun moveDown(personId: String) {
        viewModelScope.launch { settings.moveFamilyFavorite(personId, 1) }
    }
}

/** 常用家人管理页（整页）：返回 + 标题 + 已置顶排序 / 添加候选列表。 */
@Composable
fun FavoriteManageScreen(
    onBack: () -> Unit,
    viewModel: FavoriteManageViewModel = hiltViewModel()
) {
    val st by viewModel.ui.collectAsStateWithLifecycle()
    FavoriteManageContent(
        st = st,
        onBack = onBack,
        onAdd = viewModel::add,
        onRemove = viewModel::remove,
        onMoveUp = viewModel::moveUp,
        onMoveDown = viewModel::moveDown
    )
}

/**
 * 常用家人管理页无状态主体：
 * 已置顶列表支持上移、下移与移除；下方列出所有健在且未置顶的家人可一键添加。
 */
@Composable
fun FavoriteManageContent(
    st: FavoriteManageUiState,
    onBack: () -> Unit,
    onAdd: (String) -> Unit = {},
    onRemove: (String) -> Unit = {},
    onMoveUp: (String) -> Unit = {},
    onMoveDown: (String) -> Unit = {}
) {
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(Modifier.fillMaxSize()) {
            // 与 SettingsScaffold 一致的二级页页头
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回"
                    )
                }
                if (!jiashu) {
                    Spacer(Modifier.width(2.dp))
                    Text(
                        "常用家人管理",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                }
            }
            if (jiashu) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text(
                        "常用家人管理",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DoubleRule()
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .testTag("favorite_manage_list"),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item(key = "intro") {
                    Text(
                        "置顶的家人会优先显示在家庭首页。可以用上移、下移调整顺序。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                    )
                }

                item(key = "pinned_header") {
                    SectionHeader(
                        "已置顶",
                        countLabel = "${st.pinned.size} 位",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                if (st.pinned.isEmpty()) {
                    item(key = "pinned_empty") {
                        Text(
                            "还没有常用家人，从下方添加",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    itemsIndexed(st.pinned, key = { _, o -> "pinned:" + o.person.id }) {
                            index, o ->
                        PinnedManageRow(
                            o = o,
                            index = index,
                            total = st.pinned.size,
                            onMoveUp = { onMoveUp(o.person.id) },
                            onMoveDown = { onMoveDown(o.person.id) },
                            onRemove = { onRemove(o.person.id) }
                        )
                    }
                }

                item(key = "candidates_header") {
                    SectionHeader(
                        "添加常用家人",
                        countLabel = "${st.candidates.size} 位",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                if (st.candidates.isEmpty()) {
                    item(key = "candidates_empty") {
                        Text(
                            if (st.loading) "加载中…" else "没有可添加的健在家人",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    items(st.candidates, key = { "candidate:" + it.person.id }) { o ->
                        CandidateManageRow(o, onAdd = { onAdd(o.person.id) })
                    }
                }
                item { Spacer(Modifier.navigationBarsPadding().height(8.dp)) }
            }
        }
    }
}

/** 已置顶家人行：序号 + 头像 + 姓名/称谓 + 上移/下移/移除（均 48dp 触控区）。 */
@Composable
private fun PinnedManageRow(
    o: PersonOverview,
    index: Int,
    total: Int,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                (index + 1).toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(22.dp)
            )
            PersonAvatar(o.person.avatarPath, o.person.name, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    o.person.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (o.displayTitle.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    TitleChip(o.displayTitle, ChipTone.CORE)
                }
            }
            IconButton(
                onClick = onMoveUp,
                enabled = index > 0,
                modifier = Modifier.semantics { contentDescription = "上移" + o.person.name }
            ) {
                Icon(
                    Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    modifier = Modifier.alpha(if (index > 0) 1f else 0.3f)
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = index < total - 1,
                modifier = Modifier.semantics { contentDescription = "下移" + o.person.name }
            ) {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.alpha(if (index < total - 1) 1f else 0.3f)
                )
            }
            TextButton(
                onClick = onRemove,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp).semantics {
                    contentDescription = "移除" + o.person.name
                }
            ) {
                Text("移除", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** 候选家人行：头像 + 姓名/称谓 + 添加按钮。 */
@Composable
private fun CandidateManageRow(o: PersonOverview, onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PersonAvatar(o.person.avatarPath, o.person.name, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    o.person.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (o.displayTitle.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    TitleChip(o.displayTitle, ChipTone.OTHER)
                }
            }
            TextButton(
                onClick = onAdd,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.heightIn(min = 48.dp).semantics {
                    contentDescription = "添加" + o.person.name
                }
            ) {
                Text("添加")
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
