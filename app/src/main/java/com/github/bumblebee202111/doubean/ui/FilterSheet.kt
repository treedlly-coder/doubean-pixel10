package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*

private val subjects=listOf("历史","考古","中国史","世界史","中世纪","文学","小说","科幻","奇幻","哲学","心理学","社会学","人类学","政治","经济","传记","科普","艺术","推理","漫画")
private val genres=listOf("剧情","科幻","悬疑","历史","战争","动作","喜剧","动画","冒险","纪录片","犯罪","爱情","恐怖","奇幻","传记","家庭","古装")
private val areas=listOf("中国大陆","中国香港","中国台湾","美国","英国","法国","德国","日本","韩国","意大利","西班牙","印度","俄罗斯")
private val voteChoices=voteThresholds.associateBy(::ratingCountText)
private val voteLabels=voteChoices.keys.toList()

@Composable
private fun Choices(name:String, all:List<String>, value:String, change:(String)->Unit) {
    Text(name,style=MaterialTheme.typography.titleSmall)
    val view=LocalView.current
    val choices=remember(all) { listOf("")+all }
    val scroll=androidx.compose.foundation.lazy.rememberLazyListState(choices.indexOf(value).coerceAtLeast(0))
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    LaunchedEffect(value, choices, scale) {
        val selected = choices.indexOf(value)
        val layout = scroll.layoutInfo
        if (selected >= 0 && layout.visibleItemsInfo.none {
                it.index == selected && it.offset >= layout.viewportStartOffset &&
                    it.offset + it.size <= layout.viewportEndOffset
            }) scroll.scrollToItem(selected)
    }
    LazyRow(state=scroll,modifier=Modifier.motionRate(scroll.isScrollInProgress),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        items(choices) { tag ->
            FilterChip(tag==value,{ if (tag!=value) { view.feedback(Feedback.Light); change(tag) } },label={ Text(tag.ifEmpty { "不限" }) })
        }
    }
}

@Composable
internal fun rememberFullSheetState(confirmValueChange:(SheetValue)->Boolean = { true }):SheetState =
    rememberBottomSheetState(
        initialValue=SheetValue.Hidden,
        enabledValues=remember { setOf(SheetValue.Hidden,SheetValue.Expanded) },
        confirmValueChange=confirmValueChange
    )

@Composable
internal fun FilterSheet(section:Section?,before:Facets,close:()->Unit,apply:(Facets)->Unit) {
    val local=section==null
    // Resolve each time the sheet opens, even if the process survived New Year.
    val year=java.time.LocalDate.now().year
    val periods=remember(year,local) { filterPeriods(year,local) }
    var options by remember { mutableStateOf(before) }
    val rating=remember { RangeSliderState(before.floor,before.max,steps=19,trackRange=0f..10f) }
    fun updateRating(next:Facets) {
        // Raise the upper bound first when "冷门佳作" moves both thumbs up to 8.
        rating.endValue=next.max
        rating.startValue=next.floor
        options=next
    }
    val sheet = rememberFullSheetState()
    val scroll = rememberScrollState()
    val lastTick = remember { longArrayOf(0L) }
    ModalBottomSheet(onDismissRequest=close,sheetState=sheet) {
        val view=LocalView.current
        Column(Modifier.fillMaxWidth().heightIn(max=700.dp).padding(horizontal=20.dp)
            .motionRate(scroll.isScrollInProgress || sheet.currentValue != sheet.targetValue)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(if (local) "筛选搜索结果" else "探索"+section.title,Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                TextButton(onClick={ updateRating(Facets()) }) { Text("重置") }
            }
            Column(Modifier.weight(1f,fill=false).verticalScroll(scroll),
                verticalArrangement=Arrangement.spacedBy(5.dp)) {
                if (local) Text("范围为已加载的结果，热度按评价人数排序。", style=MaterialTheme.typography.bodySmall)
                Text("排序",style=MaterialTheme.typography.titleSmall)
                Segments(Order.entries.map { it.label },options.order.ordinal) {
                    if (it != options.order.ordinal) view.feedback(Feedback.Selection)
                    options=options.copy(order=Order.entries[it])
                }
                if (!local) {
                    Choices(if (section==Section.BOOK) "主题" else "类型",
                        if (section==Section.BOOK) subjects else genres, options.topic) { options=options.copy(topic=it) }
                    Choices(if (section==Section.BOOK) "地区标签" else "地区",areas,options.region) { options=options.copy(region=it) }
                }
                Choices("年份与年代",periods,options.period) { options=options.copy(period=it) }
                Text("豆瓣评分    ${options.floor} – ${options.max}",style=MaterialTheme.typography.titleSmall)
                // Keep drags that start on an end thumb inside this control, even in gesture mode.
                RangeSlider(state=rating,modifier=Modifier.systemGestureExclusion(),onValueChange={
                    val low=if (options.rare) maxOf(8f,it.start) else it.start
                    val high=maxOf(low,it.endInclusive)
                    val now=android.os.SystemClock.uptimeMillis()
                    if ((low != options.floor || high != options.max) && now-lastTick[0] >= 70L) {
                        view.feedback(Feedback.Light)
                        lastTick[0] = now
                    }
                    updateRating(options.copy(min=low,max=high))
                })
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("冷门佳作",style=MaterialTheme.typography.titleMedium)
                        Text("至少 8 分，50 至 9,999 人评价",style=MaterialTheme.typography.bodySmall)
                    }
                    Switch(options.rare,{ updateRating(options.withRare(it)) })
                }
                Choices("最低评价人数",voteLabels,ratingCountText(options.minVotes)) {
                    updateRating(options.withVotes(voteChoices[it] ?: 0))
                }
                Text(when {
                    options.rare -> "仅筛选已加载的作品。选 1 万人及以上会关闭冷门佳作。"
                    options.minVotes>=10_000 -> "仅筛选已加载的作品。开启冷门佳作会重置人数门槛。"
                    else -> "仅筛选已加载的作品，设置门槛后不显示人数未知的作品。"
                },style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick={ view.feedback(Feedback.Confirm);apply(options) },
                modifier=Modifier.fillMaxWidth().padding(vertical=12.dp).heightIn(min=50.dp)) {
                Icon(Glyph.Tune,null)
                Spacer(Modifier.width(8.dp))
                Text(if (local) "应用筛选" else "查看作品")
            }
        }
    }
}
