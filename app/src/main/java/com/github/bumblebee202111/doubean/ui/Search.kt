package com.github.bumblebee202111.doubean.ui

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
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
import com.github.bumblebee202111.doubean.data.Section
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
internal fun FindBar(section: Section, searching: Boolean, text: String, edit: (String)->Unit,
                     focusOnEntry: Boolean, focused: () -> Unit, toggle: () -> Unit, submit: () -> Unit) {
    val hint = if (section == Section.BOOK) "搜索书名、作者或 ISBN" else "搜索${section.title}"
    val colors = MaterialTheme.colorScheme
    val bar = Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 8.dp)
    if (!searching) {
        Surface(onClick = toggle, modifier = bar, color = colors.surfaceContainerHigh, shape = CircleShape) {
            Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, "搜索", tint = colors.primary)
                Text(hint,Modifier.padding(start = 12.dp), color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    } else {
        val requester = remember { FocusRequester() }
        val focus = LocalFocusManager.current
        LaunchedEffect(Unit) { if (focusOnEntry) { requester.requestFocus(); focused() } }
        TextField(value = text, onValueChange = { edit(it.take(120)) },
            modifier = bar.focusRequester(requester), singleLine = true, shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent),
            placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { IconButton(onClick = toggle) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "退出搜索") } },
            trailingIcon = { if (text.isNotEmpty()) IconButton(onClick = { edit("") }) { Icon(Icons.Rounded.Close,"清空输入") } },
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
        if (history.terms.isEmpty()) item { Text("暂无记录", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(history.terms, key = { it }) { term ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(term, Modifier.weight(1f).clickable { pick(term) }.padding(vertical = 14.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { history.replace(history.terms - term) }) { Icon(Icons.Rounded.Close, "删除 $term") }
            }
        }
    }
}
