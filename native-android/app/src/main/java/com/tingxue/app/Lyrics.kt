package com.tingxue.app

import org.json.JSONArray

/**
 * 歌词解析：yrc 逐字优先，lrc 逐行兜底。
 * yrc 行: [startMs,durMs](wordStart,wordDur,0)词...
 * lrc 行: [mm:ss.xx]文本；头部 JSON 行 {"t":..,"c":[{"tx":..}]} 作普通行保留。
 */
object LyricsParser {
    /** 与空间版一致：yrc/lrc + tlyric 翻译按时间戳（±0.5s 内最近）合并。 */
    fun parse(yrc: String, lrc: String, tlyric: String = ""): List<LyricLine> {
        val base = parseBase(yrc, lrc)
        if (tlyric.isBlank() || base.isEmpty()) return base
        val trans = parseBase("", tlyric)
        if (trans.isEmpty()) return base
        return base.map { line ->
            val hit = trans.minByOrNull { kotlin.math.abs(it.startSec - line.startSec) }
            if (hit != null && kotlin.math.abs(hit.startSec - line.startSec) <= 0.5f &&
                hit.text != line.text) line.copy(trans = hit.text) else line
        }
    }

    private fun parseBase(yrc: String, lrc: String): List<LyricLine> {
        if (yrc.isNotEmpty() && Regex("""\[\d+,\d+\]\(""").containsMatchIn(yrc)) {
            val lines = mutableListOf<LyricLine>()
            for (raw in yrc.split('\n')) {
                val head = Regex("""^\[(\d+),(\d+)\](.*)$""").find(raw)
                if (head != null) {
                    val words = Regex("""\((\d+),(\d+),\d+\)([^()]*)""")
                        .findAll(head.groupValues[3])
                        .map {
                            LyricWord(
                                it.groupValues[1].toFloat() / 1000f,
                                it.groupValues[2].toFloat() / 1000f,
                                it.groupValues[3],
                            )
                        }.toList()
                    if (words.isNotEmpty()) {
                        lines += LyricLine(
                            head.groupValues[1].toFloat() / 1000f,
                            words.joinToString("") { it.text },
                            words,
                        )
                    }
                } else {
                    jsonLine(raw)?.let { lines += it }
                }
            }
            if (lines.isNotEmpty()) return lines.sortedBy { it.startSec }
        }
        val lines = mutableListOf<LyricLine>()
        var offsetSec = 0f // [offset:±毫秒] 全局偏移（正值歌词提前）
        for (raw in lrc.split('\n')) {
            val json = jsonLine(raw)
            if (json != null) { lines += json; continue }
            Regex("""^\[offset:([+-]?\d+)\]""").find(raw.trim())?.let {
                offsetSec = it.groupValues[1].toFloat() / 1000f
                return@let
            }
            // 一行可带多个时间戳（副歌重复段常见）：[00:01.00][01:02.00]文本
            val stamps = Regex("""\[(\d+):(\d+(?:\.\d+)?)\]""").findAll(raw).toList()
            val text = raw.replace(Regex("""\[\d+:\d+(?:\.\d+)?\]"""), "").trim()
            if (stamps.isNotEmpty() && text.isNotBlank()) {
                stamps.forEach { m ->
                    lines += LyricLine(
                        m.groupValues[1].toFloat() * 60f + m.groupValues[2].toFloat(),
                        text,
                    )
                }
            }
        }
        val shifted = if (offsetSec == 0f) lines
            else lines.map { it.copy(startSec = (it.startSec - offsetSec).coerceAtLeast(0f)) }
        return shifted.sortedBy { it.startSec }
    }

    private fun jsonLine(raw: String): LyricLine? {
        val j = Regex("""^\{"t":(\d+),"c":\[(.*)\]\}$""").find(raw.trim()) ?: return null
        return try {
            val arr = JSONArray("[${j.groupValues[2]}]")
            val text = (0 until arr.length()).joinToString("") { arr.getJSONObject(it).optString("tx") }
            if (text.isBlank()) null else LyricLine(j.groupValues[1].toFloat() / 1000f, text)
        } catch (e: Exception) {
            null
        }
    }

    fun currentIndex(lines: List<LyricLine>, timeSec: Float): Int {
        var lo = 0
        var hi = lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startSec <= timeSec) {
                ans = mid; lo = mid + 1
            } else hi = mid - 1
        }
        return ans
    }
}
