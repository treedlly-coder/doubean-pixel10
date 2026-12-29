package com.github.bumblebee202111.doubean.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*

// Deliberately accept only public catalog data. No session, user rating or draft.
internal fun copyFields(work: Title, details: Details?): List<Pair<String, String>> = buildList {
    val book = work.section == Section.BOOK
    val who = if (book) "作者" else "导演"
    add("复制作品名称" to work.title)
    details?.fact(who)?.takeIf(String::isNotBlank)?.let { add("复制$who" to it) }
    if (book) details?.fact("ISBN")?.takeIf(String::isNotBlank)?.let { add("复制 ISBN" to it) }
    add("复制豆瓣链接" to work.page)
    val full = buildList {
        add("《"+work.title+"》")
        addAll(details?.facts.orEmpty().filter(String::isNotBlank).ifEmpty { listOfNotNull(work.subtitle.takeIf(String::isNotBlank)) })
        val score = details?.score?.takeIf(String::isNotBlank) ?: work.score
        if (score.isNotBlank()) add("豆瓣评分  $score")
        add(work.page)
    }
    add("复制完整作品信息" to full.distinct().joinToString("\n"))
}

@Composable
internal fun WorkCopySheet(work:Title, details:Details?, close:()->Unit) {
    val context = LocalContext.current
    val fields = remember(work,details) { copyFields(work,details) }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        LazyColumn(Modifier.fillMaxWidth(),contentPadding=PaddingValues(bottom=20.dp)) {
            item { Text("复制作品信息", Modifier.padding(horizontal=22.dp,vertical=8.dp),
                style=MaterialTheme.typography.titleLarge) }
            items(fields, key={it.first}) { (action,content) ->
                Surface(onClick={
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText(action,content))
                    close()
                },color=MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(horizontal=22.dp,vertical=12.dp)) {
                        Text(action,style=MaterialTheme.typography.titleMedium)
                        Text(content.replace('\n',' '),maxLines=1,overflow=TextOverflow.Ellipsis,
                            style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
