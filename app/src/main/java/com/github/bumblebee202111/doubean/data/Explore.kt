package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

internal enum class Order(val label:String,val wire:String) {
    DEFAULT("综合","T"), SCORE("评分","S"), POPULAR("热度","U"), NEWEST("最新","R")
}

private val yearToken = Regex("""(?<![0-9])(?:18|19|20)[0-9]{2}(?![0-9])""")
internal val Title.releaseYear:Int? get() = year.toIntOrNull() ?: if (section == Section.BOOK)
    subtitle.split('/').drop(1).mapNotNull { yearToken.find(it)?.value?.toInt() }.firstOrNull()
    else yearToken.find(subtitle.substringBefore('/'))?.value?.toInt()

// The available annual boards come from Annual. These ranges only filter works.
internal fun filterPeriods(year:Int, local:Boolean):List<String> = buildList {
    for (y in year downTo 2020) add(y.toString())
    for (decade in year / 10 * 10 downTo (if (local) 1930 else 1970) step 10) add("${decade}年代")
}

internal val voteThresholds = listOf(100,500,1000,5000,10_000,50_000,100_000)

internal data class Facets(val topic:String="", val region:String="", val period:String="",
    val min:Float=0f,val max:Float=10f,val order:Order=Order.DEFAULT,val rare:Boolean=false,
    val minVotes:Int=0) {
    // Keep the last explicit choice when a threshold conflicts with the rare range.
    fun withVotes(votes:Int) = copy(minVotes=votes,rare=rare && votes<10_000)
    fun withRare(enabled:Boolean) = copy(rare=enabled,
        minVotes=if (enabled && minVotes>=10_000) 0 else minVotes,
        max=if (enabled) maxOf(8f,max) else max)
    val floor get() = if (rare) maxOf(8f,min) else min
    val label get() = listOfNotNull(topic,region,period,
        if (minVotes>0) "≥${ratingCountText(minVotes)}评价" else null,
        if (floor>0 || max<10) "$floor–$max 分" else null,if (rare) "冷门佳作" else null,
        if (order!=Order.DEFAULT) order.label else null).filter(String::isNotEmpty).joinToString(" · ")
    fun accepts(t:Title):Boolean {
        if (floor>0 || max<10) {
            val rating=t.score.toFloatOrNull() ?: return false
            if (rating !in floor..max) return false
        }
        if (t.votes < minVotes || (rare && t.votes !in 50..9999)) return false
        if (period.isNotBlank()) {
            val start=period.take(4).toIntOrNull() ?: return false
            val end=if (period.endsWith("年代")) start+9 else start
            if ((t.releaseYear ?: return false) !in start..end) return false
        }
        return true
    }
    fun applyTo(rows:List<Title>,local:Boolean):List<Title> {
        val matches=rows.filter(::accepts)
        return when (order) {
            Order.DEFAULT -> matches
            Order.SCORE -> matches.sortedByDescending { it.score.toFloatOrNull() ?: -1f }
            Order.POPULAR -> if (local) matches.sortedByDescending { it.votes } else matches
            Order.NEWEST -> if (local) matches.sortedByDescending { it.releaseYear ?: 0 } else matches
        }
    }
}

internal object Explore {
    private const val count=24
    fun url(section:Section,filters:Facets,start:Int):String {
        val period=filters.period.let { if (it.startsWith("19") && it.endsWith("年代")) it.drop(2) else it }
        val tags=listOf(filters.topic,filters.region,period).filter { it.isNotEmpty() }.joinToString(",")
        // The film service expects integers. Request the enclosing interval,
        // then apply exact half-point limits on the client.
        val range = "${filters.floor.toInt()},${kotlin.math.ceil(filters.max).toInt()}"
        val path = section.name.lowercase()
        return "https://m.douban.com/rexxar/api/v2/$path/recommend?refresh=0&start=$start&count=$count"+
            "&tags="+URLEncoder.encode(tags,"UTF-8")+"&sort="+filters.order.wire+"&score_range="+URLEncoder.encode(range,"UTF-8")
    }

    fun parse(section:Section,raw:String,start:Int):SearchBatch {
        val root=JSONObject(raw)
        val code=root.optInt("code",0)
        if (code==403 || code==429) throw CatalogHttp(code)
        if (root.optBoolean("banned",false) || root.field("banned") !in listOf("","false","0")) throw SiteCheck()
        if (code!=0 || root.optInt("start",start)!=start) throw IOException("Unexpected page")
        val items=root.getJSONArray("items")
        val entries=JSONArray()
        for (i in 0 until items.length()) {
            val row=items.optJSONObject(i) ?: continue
            if (!row.field("type").equals(section.name,true)) continue
            entries.put(row)
        }
        val titles=Catalog.collection(section,entries)
        // Book pages include extra promotional charts, excluded from the server cursor.
        val stride=root.optInt("count",count).coerceIn(1,count)
        val total=root.optInt("total",-1)
        val next=start+stride
        val more=items.length()>0 && (if (total>=0) next<total else items.length()>=stride)
        return SearchBatch(titles.distinctBy { it.page },next.takeIf { more })
    }

    // At most three pages per explicit action. Never automatically retry a failed request.
    suspend fun batch(filters:Facets, initial:SearchFeed, fetch:suspend (Int)->SearchBatch):SearchFeed {
        var feed=initial
        // Explicit sample size filtering is local, including when combined with rare.
        repeat(if (filters.rare && filters.minVotes==0) 3 else 1) { step ->
            val offset=feed.next ?: return feed
            if (step>0) delay(750)
            val result=try { fetch(offset) }
            catch (cancel:CancellationException) { throw cancel }
            catch (e:Exception) { return feed.copy(failure=e.readMessage()) }
            feed=feed.append(result)
            if (result.rows.any(filters::accepts)) return feed
        }
        return feed
    }

    suspend fun page(section:Section, filters:Facets, start:Int):SearchBatch = withContext(Dispatchers.IO) {
        val raw=Catalog.get(url(section,filters,start),"https://m.douban.com/${section.name.lowercase()}/")
        parse(section,raw,start)
    }
}
