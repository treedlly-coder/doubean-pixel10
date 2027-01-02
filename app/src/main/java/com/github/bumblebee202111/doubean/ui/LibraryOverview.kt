package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import coil3.BitmapImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.*

// In-memory only. No identity, title or attempted choice can be recovered from a notice.
internal enum class MarkNotice(val message: String) {
    LOGIN("登录状态已失效。请重新登录后核对豆瓣记录。"),
    CHANGED("豆瓣账号已变更或无法确认。请核对当前账号的记录后再操作。"),
    CHECK("无法核实是否为同一账号。请先查看豆瓣现有记录，避免重复提交。")
}

internal class Overview {
    private var owner: String? = null
    var profile by mutableStateOf<AccountProfile?>(null)
        private set
    var failedAvatar by mutableStateOf<String?>(null)
        private set
    val missingNameHint: String?
        get() = if (profile?.name.isNullOrBlank()) "暂未取得昵称" else null

    // Main-thread only. A single decoded thumbnail belongs to this identity, never to Coil's
    // shared caches. Even a response for the same URL cannot cross a logout or explicit retry.
    var avatarGeneration = 0
        private set
    var avatarRefresh by mutableIntStateOf(0)
        private set
    private var thumbnail: android.graphics.Bitmap? = null

    private fun current(shown: AccountProfile, generation: Int): Boolean {
        val active = profile ?: return false
        return generation == avatarGeneration && shown.avatar != null &&
            active.owner == shown.owner && active.avatar == shown.avatar
    }

    fun avatarFor(shown: AccountProfile, generation: Int) =
        thumbnail?.takeIf { current(shown,generation) && !it.isRecycled }

    fun avatarLoaded(shown: AccountProfile, generation: Int, bitmap: android.graphics.Bitmap) {
        if (current(shown,generation) && !bitmap.isRecycled) thumbnail = bitmap
    }

    fun avatarError(shown: AccountProfile, generation: Int) {
        if (current(shown,generation) && thumbnail == null) failedAvatar = shown.avatar
    }

    fun evictAvatar() {
        thumbnail = null
        avatarGeneration++
    }

    fun retryAvatar() {
        evictAvatar()
        failedAvatar = null
        avatarRefresh++
    }

    val shelves = mutableStateMapOf<Section, RecordPage>()
    val marks = mutableStateMapOf<String,PersonalRating>()
    val personal = mutableStateMapOf<Pair<Section,String>,PersonalState>()
    // One in-memory intent per canonical page. A pending mark can only drive a
    // subsequent read. Never replay a write on navigation, rotation or retry.
    val pending = mutableStateMapOf<String,MarkDraft>()
    // A menu alias is only evidence for its exact pending attempt. Never infer
    // it from a display name, a numeric mobile id, or a different page.
    private val pendingAliases = mutableMapOf<String,String>()
    var markSession by mutableLongStateOf(0L)
        private set
    var markNotice by mutableStateOf<MarkNotice?>(null)
        private set

    fun dismissNotice(session: Long) {
        if (session == markSession) markNotice = null
    }

    // The rating panel is recreated when a session ends. Don't start a second
    // implicit WebView read until the user acknowledges the notice.
    fun mayReadMark(session: Long) = session == markSession && markNotice == null

    fun beginMark(session: Long, title: Title, draft: MarkDraft, alias: String? = null): Boolean {
        if (markSession != session || pending.containsKey(title.page)) return false
        if (alias != null) pendingAliases[title.page] = alias
        pending[title.page] = draft
        return true
    }

    private fun dropPending(page: String) {
        pendingAliases.remove(page)
        pending.remove(page)
    }

    fun lostIdentity(session: Long, code: String) {
        if (session != markSession) return
        clearIdentity(null)
        markNotice = if (code == "login") MarkNotice.LOGIN else MarkNotice.CHANGED
    }

    fun finishMark(session: Long, title: Title, draft: MarkDraft, failure: SessionProblem? = null): Boolean {
        if (markSession != session || pending[title.page] !== draft) return false
        // A refused POST differs from a refused read-back. The latter, a
        // missing acknowledgement or a delayed update needs reconciliation.
        when {
            failure != null && (failure.code == "login" || failure.code == "account-changed") ->
                lostIdentity(session,failure.code)
            failure?.needsCheck != true -> dropPending(title.page)
        }
        return true
    }

    // Compare by identity so even another equal draft cannot be consumed by an old read.
    fun acceptMarkRead(session: Long, title: Title, expected: MarkDraft?, alias: String? = null): Boolean {
        if (markSession != session || pending[title.page] !== expected) return false
        val bound = pendingAliases[title.page]
        val known = profile?.markAlias
        if ((bound != null && bound != alias) || (known != null && alias != null && known != alias)) {
            lostIdentity(session,"account-changed")
            return false
        }
        if (expected != null) dropPending(title.page)
        return true
    }

    private fun resetMarks(provenAlias: String? = null) {
        // Invalidate callbacks even when preserving read-only reconciliation.
        markSession++
        marks.clear()
        for (page in pending.keys.toList()) {
            if (provenAlias == null || pendingAliases[page] != provenAlias) dropPending(page)
        }
    }

    private fun invalidate(title:Title) {
        val kind = if (title.section == Section.BOOK) Section.BOOK else Section.MOVIE
        personal.filterKeys { it.first == kind }.values.forEach { it.invalidate() }
        shelves.remove(kind)
        requested = false
    }
    fun observed(title:Title, fresh:PersonalRating) {
        val old = marks[title.page]
        if (fresh.status in states) marks[title.page] = fresh else marks.remove(title.page)
        if (old != null && (old.status != fresh.status || old.stars != fresh.stars)) invalidate(title)
    }
    fun saved(title: Title, fresh: PersonalRating) {
        marks[title.page] = fresh
        invalidate(title)
    }
    var requested by mutableStateOf(false)

    fun clear() {
        clearIdentity(null)
        markNotice = null
    }

    private fun clearIdentity(provenAlias: String?) {
        owner = null
        profile = null
        retryAvatar()
        shelves.clear()
        personal.clear()
        resetMarks(provenAlias)
        requested = false
    }

    // Fresh profile responses override individual fields. Stale list data
    // may fill gaps only if the complete owner key is identical.
    fun identify(next: AccountProfile, direct: Boolean = true) {
        if (next.owner.isBlank()) {
            val discarded = pending.isNotEmpty()
            clearIdentity(null)
            if (discarded) markNotice = MarkNotice.CHECK
            return
        }
        val previous = owner
        val previousAlias = profile?.markAlias
        val nextAlias = next.markAlias
        val changedAlias = previousAlias != null && nextAlias != null && previousAlias != nextAlias
        val attempts = pending.size
        if (previous != null && (previous != next.owner || changedAlias)) {
            // One verified mobile UID may also be used by the desktop shelf.
            // Never carry lists or live callbacks across identity namespaces.
            val switchedFormat = previous.startsWith("uid:") != next.owner.startsWith("uid:")
            val bridged = nextAlias?.takeIf { switchedFormat && it == previousAlias }
            clearIdentity(bridged)
            if (!switchedFormat || changedAlias) markNotice = MarkNotice.CHANGED
            else if (pending.size < attempts) markNotice = MarkNotice.CHECK
        } else if (previous == null || (previousAlias == null && nextAlias != null && attempts > 0)) {
            // A mobile list can first identify the numeric owner and only later
            // supply the verified alias. Recheck interrupted choices at that point.
            resetMarks(nextAlias)
            if (pending.size < attempts) markNotice = MarkNotice.CHECK
        }
        owner = next.owner
        val merged = if (direct) next.withFallback(profile) else profile?.withFallback(next) ?: next
        if (merged.avatar != profile?.avatar) retryAvatar()
        profile = merged
    }

    fun accept(section: Section, page: RecordPage) {
        identify(AccountProfile(page.owner,page.name,page.avatar,page.verifiedAlias), direct=false)
        if (page.owner.isBlank()) return
        page.rows.filter { it.status in states }.forEach { record ->
            marks[record.title.page] = PersonalRating(record.stars, record.status)
        }
        val old = shelves[section]
        shelves[section] = page.copy(
            counts = old?.counts.orEmpty() + page.counts,
            rows = (page.rows.take(9) + old?.rows.orEmpty()).distinctBy { it.title.page }
                .sortedByDescending { it.time }.take(12),
            name = page.name.ifBlank { old?.name.orEmpty() }, avatar = page.avatar ?: old?.avatar
        )
    }
}

@Composable
internal fun ProfileIcon(profile: AccountProfile?, overview: Overview) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(82.dp).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
        val initial = profile?.name?.takeIf { it.isNotBlank() }?.let { it.substring(0, it.offsetByCodePoints(0,1)) }
        if (initial != null) Text(initial,style=MaterialTheme.typography.headlineMedium,color=colors.onPrimary)
        else Icon(Glyph.AutoStories, null, Modifier.size(38.dp), tint = colors.onPrimary)
        if (profile?.avatar != null && profile.avatar != overview.failedAvatar) {
            val context=androidx.compose.ui.platform.LocalContext.current
            // Evicting caches leaves the currently drawn image alone. Returning to this tab
            // or explicitly refreshing starts a new request with the latest generation.
            val generation = remember(overview,overview.avatarRefresh,profile.owner,profile.avatar) {
                overview.avatarGeneration
            }
            val pixels = with(LocalDensity.current) { 68.dp.roundToPx() }
            key(profile.owner,profile.avatar,generation,pixels) {
                val frame = Modifier.size(68.dp).clip(CircleShape)
                val saved = remember(overview) { overview.avatarFor(profile,generation) }
                if (saved != null) {
                    Image(saved.asImageBitmap(), "豆瓣头像", frame, contentScale = ContentScale.Crop)
                } else {
                    val image=remember(context) {
                        coil3.request.ImageRequest.Builder(context.applicationContext).data(profile.avatar)
                            .size(pixels,pixels)
                            .precision(coil3.size.Precision.EXACT)
                            .diskCachePolicy(coil3.request.CachePolicy.DISABLED)
                            .memoryCachePolicy(coil3.request.CachePolicy.DISABLED).build()
                    }
                    AsyncImage(image, "豆瓣头像", frame, contentScale = ContentScale.Crop,
                        onSuccess = { state ->
                            (state.result.image as? BitmapImage)?.bitmap?.let {
                                overview.avatarLoaded(profile,generation,it)
                            }
                        },
                        onError = { overview.avatarError(profile,generation) })
                }
            }
        }
    }
}

@Composable
internal fun MarkNoticeBanner(overview: Overview) {
    val notice = overview.markNotice ?: return
    val session = overview.markSession
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(notice.message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { overview.dismissNotice(session) }) { Text("知道了") }
    }
}

@Composable
internal fun LibraryCards(overview: Overview, statuses: Map<Section,String>, enabled: Boolean,
    show: (Section,String) -> Unit, select: (Title) -> Unit, cover: @Composable (Title,Modifier) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MarkNoticeBanner(overview)
        for (type in listOf(Section.BOOK, Section.MOVIE)) {
            val book = type == Section.BOOK
            val counts = overview.shelves[type]?.counts.orEmpty()
            val color = if (book) colors.tertiaryContainer else colors.primaryContainer
            val state = statuses[type]
            Surface(shape = RoundedCornerShape(24.dp), color = lerp(colors.surface,color,.75f),
                contentColor = colors.onSurface) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .clickable(enabled) { show(type, "collect") }.heightIn(min = 48.dp).padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (book) Glyph.MenuBook else Glyph.Movie, null)
                        Text(if (book) "我的读书" else "我的影视", Modifier.weight(1f).padding(start = 10.dp),
                            style = MaterialTheme.typography.titleLarge)
                        if (state != null && state != "已读取") Text(state, style = MaterialTheme.typography.labelSmall, color = colors.error)
                        Icon(Glyph.ChevronRight,null)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        states.forEachIndexed { i, key ->
                            if (i > 0) VerticalDivider(Modifier.height(32.dp), color = colors.onSurface.copy(alpha = .16f))
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                .clickable(enabled) { show(type,key) }.heightIn(min = 50.dp).padding(vertical = 6.dp),
                                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                if (counts.isNotEmpty()) Text(counts[key]?.toString() ?: "—",
                                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                Text(label(book,key), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
    val recent by remember(overview) {
        derivedStateOf {
            overview.shelves.values.flatMap { it.rows }.sortedByDescending { it.time }
                .distinctBy { it.title.page }.take(12)
        }
    }
    if (recent.isNotEmpty()) {
        Text(if (recent.all { it.time.isNotBlank() }) "最近标记" else "我的收藏",
            style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(recent, key = { it.title.page }) { record ->
                val row = record.title
                Column(Modifier.fillParentMaxWidth(.31f).clip(RoundedCornerShape(12.dp)).clickable(enabled) { select(row) }) {
                    cover(row, Modifier.fillMaxWidth().aspectRatio(.68f))
                    PosterCaption(row.title, "", "")
                }
            }
        }
    }
}

@Composable
internal fun MarkBadge(row: Title, mark: PersonalRating, modifier: Modifier) {
    if (mark.status !in states) return
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary) {
        Text(label(row.section == Section.BOOK,mark.status) + if (mark.stars > 0) " ★${mark.stars}" else "",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
