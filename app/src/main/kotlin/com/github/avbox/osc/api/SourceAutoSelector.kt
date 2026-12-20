package com.github.avbox.osc.api

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * BogeTV 内置订阅源自动择优：每次启动并发探测候选源，选分数最高（直连站多、
 * 站点多、响应快）且确实返回有效配置的源，自动切过去。任何源失效都会自动
 * 落到次优源，无需用户手动切换。
 */
object SourceAutoSelector {

    data class Candidate(val name: String, val url: String)

    // 内置候选源池（公开影视仓配置，版权归原作者；仅技术探测，不分发内容）
    private val CANDIDATES = listOf(
        Candidate("Zoe直连", "https://zoe.im/tvbox/tvbox.json"),
        Candidate("老刘备", "https://raw.liucn.cc/box/m.json"),
        Candidate("小马", "https://szyyds.cn/tv/x.json"),
    )

    private data class Result(val candidate: Candidate, val score: Int)

    /** 并发探测所有候选源，返回按分数降序的有效源。 */
    suspend fun probe(): List<Candidate> = withContext(Dispatchers.IO) {
        val client = HttpClients.defaultClient?.newBuilder()
            ?.connectTimeout(6, TimeUnit.SECONDS)
            ?.readTimeout(8, TimeUnit.SECONDS)
            ?.build()
        if (client == null) {
            AppLog.e("SourceAutoSelector: no http client")
            return@withContext emptyList()
        }
        val results = CANDIDATES.map { c ->
            async {
                val t0 = System.currentTimeMillis()
                try {
                    val req = Request.Builder().url(c.url).header("User-Agent", "Mozilla/5.0").build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful || resp.body == null) {
                            AppLog.debugI("src-probe ${c.name}: HTTP ${resp.code}")
                            return@async null
                        }
                        var body = resp.body!!.string()
                        // 去 BOM + 去 // 注释头
                        body = body.replace("\uFEFF", "")
                        val clean = StringBuilder()
                        body.lineSequence().forEach { line ->
                            if (!line.trim().startsWith("//")) clean.append(line).append('\n')
                        }
                        val root = JsonParser.parseString(clean.toString()).asJsonObject
                        val sites = root.getAsJsonArray("sites")
                        if (sites == null || sites.size() == 0) {
                            AppLog.debugI("src-probe ${c.name}: no sites")
                            return@async null
                        }
                        var direct = 0
                        sites.forEach { el ->
                            try {
                                val t = el.asJsonObject.get("type")?.asString ?: ""
                                if (t == "1") direct++
                            } catch (_: Throwable) {
                            }
                        }
                        val elapsed = ((System.currentTimeMillis() - t0) / 1000).toInt()
                        // 打分：直连采集站占比优先（避免选中网盘站导致播放弹 cookie），
                        // 其次直连绝对数量，减耗时惩罚。直接数 type:1 的 http 采集站。
                        var httpDirect = 0
                        sites.forEach { el ->
                            try {
                                val o = el.asJsonObject
                                val t = o.get("type")?.asString ?: ""
                                val api = o.get("api")?.asString ?: ""
                                if (t == "1" && api.startsWith("http")) httpDirect++
                            } catch (_: Throwable) {
                            }
                        }
                        val ratio = if (sites.size() > 0) httpDirect * 100 / sites.size() else 0
                        // 占比权重最高（0-10000），直连绝对数次之，耗时轻微惩罚
                        val score = ratio * 100 + httpDirect * 10 - elapsed * 2
                        AppLog.debugI("src-probe ${c.name}: sites=${sites.size()} direct=$direct httpDirect=$httpDirect ratio=$ratio% ${elapsed}s score=$score")
                        Result(c, score)
                    }
                } catch (th: Throwable) {
                    AppLog.debugI("src-probe ${c.name}: fail ${th.message}")
                    null
                }
            }
        }.awaitAll().filterNotNull().sortedByDescending { it.score }
        results.map { it.candidate }
    }

    /** 首次安装：把所有候选源写入订阅列表，供用户在配置管理页看到/手动切换。 */
    fun installCandidatesIntoSubscriptionList() {
        try {
            val list = ArrayList(KV.get(KVKeys.SUBSCRIBE_LIST, ArrayList<String>()).toList())
            var changed = false
            CANDIDATES.forEach { c ->
                val value = c.name + "\t" + c.url
                val exists = list.any { it.contains("\t") && it.substringAfter("\t").trim() == c.url }
                if (!exists) {
                    list.add(value)
                    changed = true
                }
            }
            if (changed) KV.put(KVKeys.SUBSCRIBE_LIST, list)
        } catch (th: Throwable) {
            AppLog.e("SourceAutoSelector", th)
        }
    }

    /** 启动择优：探测并切到最优源。返回最终选中的 URL（失败时保留原值）。 */
    suspend fun selectBestOnBoot(): String? {
        val ranked = probe()
        if (ranked.isEmpty()) {
            AppLog.debugI("src-probe: no valid source, keep current")
            return null
        }
        val best = ranked.first()
        val current = KV.get(KVKeys.API_URL, "") ?: ""
        if (current != best.url) {
            AppLog.debugI("src-probe: switch $current -> ${best.url} (${best.name})")
            ConfigRepository.switchVodSource(best.url)
        } else {
            AppLog.debugI("src-probe: keep ${best.name}")
        }
        return best.url
    }
}
