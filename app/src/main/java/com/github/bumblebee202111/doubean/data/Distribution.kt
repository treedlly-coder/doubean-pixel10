package com.github.bumblebee202111.doubean.data

import org.json.JSONObject
import org.jsoup.nodes.Document
import kotlin.math.abs

/** The wire order is 1..5. Reorder only at render time. */
internal object Distribution {
    private fun checked(parts: List<Double>): List<Double> =
        parts.takeIf { it.size == 5 && it.all { part -> part.isFinite() && part in 0.0..1.0 } &&
            abs(it.sum() - 1.0) <= .003 } ?: emptyList()

    fun json(raw: String): List<Double> {
        val data = JSONObject(raw)
        data.checkCatalogAccess()
        if (data.optInt("code",0) != 0) return emptyList()
        val stats = data.optJSONArray("stats") ?: return emptyList()
        if (stats.length() != 5) return emptyList()
        return checked(List(5) { (stats.opt(it) as? Number)?.toDouble() ?: Double.NaN })
    }

    fun html(doc: Document): List<Double> {
        val block = doc.selectFirst("#interest_sectl, #interest_sect_level, #rating, .rating_wrap") ?: return emptyList()
        val values = (1..5).map { stars ->
            val line = block.selectFirst(".stars$stars, .star$stars")?.parent() ?: return emptyList()
            val text = line.selectFirst(".rating_per")?.text()?.trim() ?: return emptyList()
            if (!text.endsWith('%')) return emptyList()
            (text.dropLast(1).toDoubleOrNull() ?: return emptyList()) / 100
        }
        return checked(values)
    }
}
