package com.github.bumblebee202111.doubean.ui

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray

internal class SearchHistory(context: Context) {
    private val prefs = context.getSharedPreferences("local_search",0)
    var terms by mutableStateOf(runCatching {
        val data = JSONArray(prefs.getString("terms","[]").orEmpty())
        List(minOf(12,data.length())) { data.getString(it) }
    }.getOrDefault(emptyList()))
        private set

    fun store(term: String) {
        val query = term.trim()
        if (query.isNotEmpty()) replace((listOf(query) + terms).distinct().take(12))
    }
    fun replace(next: List<String>) {
        terms = next
        prefs.edit().putString("terms",JSONArray(next).toString()).apply()
    }
}

@Composable
internal fun FindBar(searching: Boolean, text: String, edit: (String)->Unit,
                     focusOnEntry: Boolean, focused: () -> Unit, toggle: () -> Unit, submit: () -> Unit, filters:()->Unit) {
    val hint = "搜书影音、作者、导演、演员或 ISBN"
    val inset by androidx.compose.animation.core.animateDpAsState(if (searching) 8.dp else 16.dp,label="展开搜索")
    val radius = if (searching) 18.dp else 26.dp
    val colors = MaterialTheme.colorScheme
    val bar = Modifier.fillMaxWidth().padding(horizontal = inset,vertical = 4.dp)
    if (!searching) {
        Surface(modifier = bar, color = colors.surfaceContainerHigh, shape = RoundedCornerShape(radius)) {
            Row(Modifier.heightIn(min=48.dp).padding(end=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable(onClick=toggle).heightIn(min=48.dp).padding(start=18.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Icon(Glyph.Search,"搜索",tint=colors.primary)
                    Text("搜索书名、影视、人物",Modifier.padding(start=12.dp),color=colors.onSurfaceVariant,
                        maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                val view = androidx.compose.ui.platform.LocalView.current
                IconButton(onClick = {
                    view.feedback(Feedback.Light)
                    filters()
                }, modifier = Modifier.size(52.dp, 48.dp)) {
                    Icon(Glyph.Tune,"分类筛选",tint=colors.primary)
                }
            }
        }
    } else {
        val requester = remember { FocusRequester() }
        val focus = LocalFocusManager.current
        LaunchedEffect(Unit) { if (focusOnEntry) { requester.requestFocus(); focused() } }
        TextField(value = text, onValueChange = { edit(it.take(120)) },
            modifier = bar.focusRequester(requester), singleLine = true, shape = RoundedCornerShape(radius),
            colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent),
            placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { IconButton(onClick = toggle) { Icon(Glyph.ArrowBack, "退出搜索") } },
            trailingIcon = {
                androidx.compose.animation.AnimatedVisibility(visible = text.isNotEmpty(),
                    enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
                    IconButton(onClick = { edit(""); requester.requestFocus() }) { Icon(Glyph.Close,"清空输入") }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit(); focus.clearFocus() }))
    }
}

@Composable
internal fun HistoryList(history: SearchHistory, pick: (String)->Unit) {
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("搜索历史", Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.titleMedium)
                if (history.terms.isNotEmpty()) TextButton(onClick = { history.replace(emptyList()) }) { Text("清空历史") }
            }
        }
        if (history.terms.isEmpty()) item {
            Text("搜书名、片名，也可以试试作者、导演或演员。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("输入 ISBN 可直接找对应版本。", Modifier.padding(top=6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(history.terms, key = { it }) { term ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(term, Modifier.weight(1f).clickable { pick(term) }.padding(vertical = 14.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { history.replace(history.terms - term) }) { Icon(Glyph.Close, "删除 $term") }
            }
        }
    }
}
