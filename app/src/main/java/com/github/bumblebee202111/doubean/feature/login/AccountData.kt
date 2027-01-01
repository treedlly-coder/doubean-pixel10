package com.github.bumblebee202111.doubean.feature.login

import android.content.Context
import com.github.bumblebee202111.doubean.data.*
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private fun String.validAlias() = takeIf { it != "." && it != ".." && it.matches(Regex("[a-zA-Z0-9_.-]{1,127}")) }

internal data class PersonalRating(val stars: Int, val status: String, val alias: String? = null)
data class MarkDraft(val status: String, val stars: Int = 0) {
    init {
        require(status in setOf("wish","do","collect"))
        require(stars in 0..5 && (stars == 0 || status == "collect"))
    }

    internal fun matches(saved: PersonalRating): Boolean =
        status == saved.status && (stars == 0 || stars == saved.stars)

    fun describe(book: Boolean): String {
        val text = when (status) {
            "wish" -> if (book) "想读" else "想看"
            "do" -> if (book) "在读" else "在看"
            else -> if (book) "读过" else "看过"
        }
        return if (stars == 0) text else "$text · $stars 星"
    }
}
internal data class Record(val title: Title, val stars: Int, val time: String = "", val status: String = "")
internal data class AccountProfile(val owner: String, val name: String = "", val avatar: String? = null,
    val verifiedAlias: String? = null) {
    val markAlias get() = if (owner.startsWith("uid:")) displayId.validAlias() else verifiedAlias?.validAlias()
    val displayId get() = owner.removePrefix("uid:")
    fun withFallback(other: AccountProfile?): AccountProfile {
        if (owner.isBlank() || owner != other?.owner) return this
        return copy(name = name.ifBlank { other.name }, avatar = avatar ?: other.avatar,
            verifiedAlias = verifiedAlias ?: other.verifiedAlias)
    }
}
internal data class RecordPage(val rows: List<Record>, val next: Int,
    val counts: Map<String,Int> = emptyMap(), val owner: String = "",
    val name: String = "", val avatar: String? = null, val verifiedAlias: String? = null)
// The WebView request interceptor is the last point before a POST can leave the
// app. A timeout during navigation or preflight is not an uncertain write.
internal class MarkGate {
    private enum class Stage { IDLE, ARMED, SENT, CLOSED }
    private val stage = AtomicReference(Stage.IDLE)
    fun arm() = stage.compareAndSet(Stage.IDLE, Stage.ARMED)
    fun submitOnce() = stage.compareAndSet(Stage.ARMED, Stage.SENT)
    fun disarm() { stage.compareAndSet(Stage.ARMED, Stage.CLOSED) }
    fun problem(code: String): SessionProblem {
        if (stage.get() != Stage.SENT) return SessionProblem(code, needsCheck = false)
        return when (code) {
            "login", "write-denied", "write-limited", "refused" -> SessionProblem(code, needsCheck = false)
            "timeout" -> SessionProblem("write-timeout")
            "network" -> SessionProblem("unconfirmed")
            else -> SessionProblem(code, needsCheck = true)
        }
    }
}
internal class SessionProblem(val code: String,
    val needsCheck: Boolean = code in setOf("check-denied","unconfirmed","write-timeout","unchanged")
) : IOException(code) {
    val hint get() = when (code) {
        "login" -> "豆瓣要求登录，请在应用内登录后重试。"
        "account-changed" -> "豆瓣账号发生变化或暂时无法确认，未发送。请重新核对。"
        "network" -> "网络连接中断，请检查网络后再试。"
        "write-limited" -> "豆瓣限制了此次保存（HTTP 429），请稍后再试。"
        "changed" -> "豆瓣记录已变化，请刷新后再评分。"
        "site" -> "请在下方完成豆瓣安全验证，完成后会继续读取记录。"
        "resume" -> "已返回豆瓣，请点「继续读取」回到刚才的列表。"
        "denied" -> "豆瓣拒绝了此次访问（HTTP 403）。请稍后再试，无需反复登录。"
        "limited" -> "豆瓣要求降低访问频率（HTTP 429），请稍后再试。"
        "timeout" -> "豆瓣页面加载超时（N1），请检查网络后重试。"
        "rating-route" -> "豆瓣跳转到了其他页面，未能打开当前条目的评分表（R1）。"
        "mobile" -> "移动页没有返回有效记录（M1）。可在原页查看。"
        "redirect" -> "豆瓣跳转到了其他页面（N2），未确认记录。"
        "blocked" -> "已阻止跳转到非豆瓣站点（N3）。"
        "write-denied" -> "豆瓣拒绝保存（HTTP 403）。已停止提交，请稍后再核对。"
        "check-denied" -> "保存后核对受限（HTTP 403）。请稍后核对，勿重复提交。"
        "form-expired" -> "没有取得有效的豆瓣表单校验信息（R2），未发送。请检查登录。"
        "unsupported" -> "豆瓣没有提供这项标记（R3），未发送。"
        "refused" -> "豆瓣未接受评分。可在条目原页检查原因并完成评分。"
        "unchanged" -> "豆瓣返回的记录还没更新，请稍后核对。"
        "write-timeout" -> "提交或核对超时，尚未确认保存结果。请稍后核对。"
        "unconfirmed" -> "未能确认提交结果。请先核对，避免重复提交。"
        "profile" -> "未能从豆瓣个人页定位自己的列表（P1）。"
        "destination" -> "豆瓣跳转到了其他页面，没有读取列表（P2）。"
        "paging" -> "豆瓣未返回请求的页码（P3）。"
        "shelf" -> "已打开列表页，未识别出记录区域（L1）。"
        "links" -> "已找到记录，但没有可用的条目链接（L2）。"
        "titles" -> "已找到条目链接，但缺少标题（L3）。"
        "parse" -> "豆瓣页面解析失败（L4）。"
        "layout" -> "豆瓣未返回可识别的记录，可重试或查看原页。"
        else -> if (code.matches(Regex("http-[0-9]{3}"))) "豆瓣暂时未能打开记录（HTTP ${code.takeLast(3)}）。"
            else "暂时连不上豆瓣，请稍后重试。"
    }
}
internal object AccountData {
    // Desktop account aliases and mobile numeric identifiers are different namespaces.
    fun desktopOwner(site:String, route:String?, status:String, offset:Int):String {
        if (route == null || WebPolicy.shelfUrl(site,route,status,offset) == null) throw SessionProblem("profile")
        return "uid:" + route.removePrefix("/people/").substringBefore('/')
    }
    fun canAppend(previous:String, current:String) = previous.isNotBlank() && previous == current

    private suspend fun call(context: Context, section: Section, args: JSONObject, gate: MarkGate = MarkGate()): JSONObject {
        val writing = args.optString("op") == "commit"
        val response = try {
            val js = withContext(Dispatchers.IO) {
                fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }
                asset("account.js") + if (writing) "\n" + asset("mark.js") else ""
            }
            withTimeoutOrNull(if (writing) 30000L else 20000L) {
                accountRequest(context, section.site, js, args.put("site", section.site), gate)
            } ?: throw SessionProblem("timeout")
        } catch (e: CancellationException) { throw e }
          catch (e: SessionProblem) { throw gate.problem(e.code) }
          catch (_: Exception) { throw gate.problem("network") }
        if (response.has("error")) throw gate.problem(response.optString("error"))
        return response
    }

    private fun trustedImage(url: String): String? =
        Catalog.artwork(JSONObject().put("img",url)).firstOrNull()?.takeIf {
            val uri = it.toHttpUrlOrNull() ?: return@takeIf false
            uri.isHttps && uri.username.isEmpty() && uri.password.isEmpty() &&
                uri.port == 443 && (uri.host.endsWith(".doubanio.com") || uri.host.endsWith(".douban.com"))
        }

    fun profile(json: JSONObject, desktopOwner: String? = null): AccountProfile? {
        val owner = desktopOwner ?: json.field("owner").takeIf { it.matches(Regex("[0-9]{1,20}")) } ?: return null
        val data = json.optJSONObject("profile")
        val name = data?.field("name").orEmpty().filterNot { it.isISOControl() }.trim().take(60)
        return AccountProfile(owner, name, trustedImage(data?.field("avatar").orEmpty()),
            json.field("verifiedAlias").validAlias())
    }

    internal fun rows(json: JSONObject, section: Section, start: Int): RecordPage {
        val array = json.optJSONArray("rows") ?: throw SessionProblem("parse")
        val items = buildList {
            for (i in 0 until minOf(50, array.length())) {
                val box = array.optJSONObject(i) ?: continue
                val name = box.field("title").take(150)
                val id = box.field("id")
                if (name.isBlank() || !id.matches(Regex("[0-9]{1,16}"))) continue
                val meta = box.field("meta").take(130)
                val image = trustedImage(box.field("image"))
                val time = box.field("updated").replace('T',' ').take(19)
                    .takeIf { it.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}")) }.orEmpty()
                val type = if (section != Section.BOOK && (box.optBoolean("tv",false) || Regex("电视剧|剧集|第.{1,5}季|共[0-9]+集").containsMatchIn(name+meta))) Section.TV else section
                add(Record(Title(id, name, image, "", type, meta), box.optInt("stars",0).takeIf { it in 1..5 } ?: 0, time,
                    box.field("status").takeIf { it in setOf("wish","do","collect") }.orEmpty()))
            }
        }.distinctBy { it.title.id }
        if (array.length() > 0 && items.isEmpty()) throw SessionProblem("links")
        val profile = profile(json)
        val counts = buildMap {
            for (state in listOf("wish","do","collect")) {
                val total = json.optJSONObject("counts")?.opt(state) as? Int ?: continue
                if (total >= 0) put(state,total)
            }
        }
        return RecordPage(items, json.optInt("next",0).takeIf { it > start && items.isNotEmpty() } ?: 0,
            counts, profile?.owner.orEmpty(), profile?.name.orEmpty(), profile?.avatar, profile?.verifiedAlias)
    }

    suspend fun read(context: Context, item: Title) = decode(call(context, item.section,
        JSONObject().put("op","read").put("id",item.id)))

    suspend fun commit(context: Context, item: Title, before: PersonalRating, next: MarkDraft,
                       gate: MarkGate = MarkGate()): PersonalRating {
        val response = call(context, item.section, JSONObject().put("op","commit").put("id",item.id)
            .put("from",before.status).put("previous",before.stars).put("expectedAlias",before.alias)
            .put("desired",next.status).put("score",next.stars), gate)
        val fresh = try { decode(response) } catch (_: SessionProblem) { throw SessionProblem("unconfirmed") }
        if (!next.matches(fresh)) throw SessionProblem("unconfirmed")
        return fresh.copy(alias = before.alias)
    }

    internal fun decode(json: JSONObject, expected: Int? = null): PersonalRating {
        val value = json.optInt("stars",-1)
        val status = json.optString("status","?")
        if (expected != null && (value != expected || status != "collect")) throw SessionProblem("unconfirmed")
        if (value !in 0..5 || status !in setOf("","wish","do","collect")) throw SessionProblem("layout")
        return PersonalRating(value,status,json.field("markAlias").validAlias())
    }
}
