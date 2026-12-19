package com.frypan.app.data.repository

import com.frypan.app.data.model.ResearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ResearchRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val ua = "FryPanAndroid/1.0 (+https://github.com/long-life-2004/Yes)"

    suspend fun searchAll(query: String): List<ResearchResult> = coroutineScope {
        val clean = query.trim()
        if (clean.isEmpty()) return@coroutineScope emptyList()
        val enc = URLEncoder.encode(clean, "UTF-8")

        val wikiDef = async { fetchWikipedia(enc) }
        val githubDef = async { fetchGitHub(enc) }
        val redditDef = async { fetchReddit(enc) }
        val stackDef = async { fetchStackOverflow(enc) }
        val scholarDef = async { fetchOpenAlex(enc) }
        val imdbDef = async { fetchImdb(enc) }
        val nvdDef = async { fetchNvdCve(enc) }
        val hnDef = async { fetchHackerNews(enc) }

        val merged = mutableListOf<ResearchResult>()
        merged += wikiDef.await()
        merged += githubDef.await()
        merged += redditDef.await()
        merged += stackDef.await()
        merged += scholarDef.await()
        merged += imdbDef.await()
        merged += nvdDef.await()
        merged += hnDef.await()

        // Direct deep-link sources for platforms without public unauthenticated JSON search endpoints
        merged += listOf(
            ResearchResult(
                site = "ResearchGate",
                category = "research",
                title = "Publications: $clean",
                url = "https://www.researchgate.net/search/publication?q=$enc",
                snippet = "Academic papers & engineering research"
            ),
            ResearchResult(
                site = "Pinterest",
                category = "design",
                title = "UI & Design Ideas: $clean",
                url = "https://www.pinterest.com/search/pins/?q=$enc",
                snippet = "Visual references & layouts"
            ),
            ResearchResult(
                site = "OWASP Security",
                category = "cybersecurity",
                title = "Secure Coding Cheat Sheets: $clean",
                url = "https://cheatsheetseries.owasp.org/?search=$enc",
                snippet = "Defensive security tools & hardening guidance"
            )
        )
        merged
    }

    fun formatForPrompt(results: List<ResearchResult>): String =
        results.take(12).mapIndexed { i, r ->
            "[${i + 1}] ${r.site} (${r.category}): ${r.title} — ${r.snippet} | ${r.url}"
        }.joinToString("\n")

    private suspend fun getJson(url: String): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url).header("User-Agent", ua).header("Accept", "application/json").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                JSONObject(body)
            }
        }.getOrNull()
    }

    private suspend fun fetchWikipedia(enc: String): List<ResearchResult> {
        val obj = getJson("https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$enc&utf8=&format=json&srlimit=3")
            ?: return emptyList()
        val arr = obj.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                val title = it.optString("title")
                add(
                    ResearchResult(
                        site = "Wikipedia",
                        category = "knowledge",
                        title = title,
                        url = "https://en.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}",
                        snippet = it.optString("snippet").replace(Regex("<[^>]+>"), "")
                    )
                )
            }
        }
    }

    private suspend fun fetchGitHub(enc: String): List<ResearchResult> {
        val obj = getJson("https://api.github.com/search/repositories?q=$enc&sort=stars&per_page=3") ?: return emptyList()
        val arr = obj.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                add(
                    ResearchResult(
                        site = "GitHub",
                        category = "coding",
                        title = it.optString("full_name"),
                        url = it.optString("html_url"),
                        snippet = "${it.optString("description", "Repository")} (${it.optInt("stargazers_count")}★ · ${it.optString("language", "multi")})"
                    )
                )
            }
        }
    }

    private suspend fun fetchReddit(enc: String): List<ResearchResult> {
        val obj = getJson("https://www.reddit.com/search.json?q=$enc&limit=3&sort=relevance") ?: return emptyList()
        val arr = obj.optJSONObject("data")?.optJSONArray("children") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i)?.optJSONObject("data") ?: continue
                add(
                    ResearchResult(
                        site = "Reddit",
                        category = "community",
                        title = d.optString("title"),
                        url = "https://www.reddit.com${d.optString("permalink")}",
                        snippet = "r/${d.optString("subreddit")} · ${d.optInt("score")} upvotes"
                    )
                )
            }
        }
    }

    private suspend fun fetchStackOverflow(enc: String): List<ResearchResult> {
        val obj = getJson("https://api.stackexchange.com/2.3/search/advanced?order=desc&sort=relevance&q=$enc&site=stackoverflow&pagesize=3")
            ?: return emptyList()
        val arr = obj.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                add(
                    ResearchResult(
                        site = "Stack Overflow",
                        category = "coding",
                        title = it.optString("title"),
                        url = it.optString("link"),
                        snippet = "Score ${it.optInt("score")} · ${if (it.optBoolean("is_answered")) "Answered" else "Open"}"
                    )
                )
            }
        }
    }

    private suspend fun fetchOpenAlex(enc: String): List<ResearchResult> {
        val obj = getJson("https://api.openalex.org/works?search=$enc&per-page=2") ?: return emptyList()
        val arr = obj.optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                add(
                    ResearchResult(
                        site = "Research Papers",
                        category = "research",
                        title = it.optString("title"),
                        url = it.optString("doi").ifBlank { it.optString("id") },
                        snippet = "Year ${it.optInt("publication_year")} · Cited by ${it.optInt("cited_by_count")}"
                    )
                )
            }
        }
    }

    private suspend fun fetchImdb(enc: String): List<ResearchResult> {
        val obj = getJson("https://v3.sg.media-imdb.com/suggestion/x/$enc.json") ?: return emptyList()
        val arr = obj.optJSONArray("d") ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(2, arr.length())) {
                val it = arr.optJSONObject(i) ?: continue
                val id = it.optString("id")
                add(
                    ResearchResult(
                        site = "IMDb",
                        category = "media",
                        title = "${it.optString("l")} (${it.optInt("y", 0).takeIf { y -> y > 0 } ?: ""})",
                        url = "https://www.imdb.com/title/$id/",
                        snippet = it.optString("s", "Media reference")
                    )
                )
            }
        }
    }

    private suspend fun fetchNvdCve(enc: String): List<ResearchResult> {
        val obj = getJson("https://services.nvd.nist.gov/rest/json/cves/2.0?keywordSearch=$enc&resultsPerPage=2")
            ?: return emptyList()
        val arr = obj.optJSONArray("vulnerabilities") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val cve = arr.optJSONObject(i)?.optJSONObject("cve") ?: continue
                val id = cve.optString("id")
                val desc = cve.optJSONArray("descriptions")?.optJSONObject(0)?.optString("value").orEmpty().take(160)
                add(
                    ResearchResult(
                        site = "NVD Security",
                        category = "cybersecurity",
                        title = id,
                        url = "https://nvd.nist.gov/vuln/detail/$id",
                        snippet = desc
                    )
                )
            }
        }
    }

    private suspend fun fetchHackerNews(enc: String): List<ResearchResult> {
        val obj = getJson("https://hn.algolia.com/api/v1/search?query=$enc&hitsPerPage=3") ?: return emptyList()
        val arr = obj.optJSONArray("hits") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                val title = it.optString("title")
                if (title.isBlank()) continue
                add(
                    ResearchResult(
                        site = "Hacker News",
                        category = "tech",
                        title = title,
                        url = it.optString("url").ifBlank { "https://news.ycombinator.com/item?id=${it.optString("objectID")}" },
                        snippet = "${it.optInt("points")} points · ${it.optInt("num_comments")} comments"
                    )
                )
            }
        }
    }
}
