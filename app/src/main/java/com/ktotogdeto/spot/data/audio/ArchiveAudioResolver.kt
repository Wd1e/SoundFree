package com.ktotogdeto.spot.data.audio

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

internal data class ArchiveFileCandidate(
    val identifier: String,
    val docTitle: String,
    val docCreator: String,
    val fileName: String,
    val durationMs: Long,
)

class ArchiveAudioResolver {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val cache = ConcurrentHashMap<String, String>()

    fun invalidateCache(title: String, artist: String) {
        cache.remove(cacheKey(title, artist))
    }

    suspend fun resolveFullAudioUrl(
        title: String,
        artist: String,
        targetDurationMs: Long = 0L,
    ): String? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext null

        val key = cacheKey(cleanTitle, cleanArtist)
        cache[key]?.let { return@withContext it }

        withTimeoutOrNull(6_000L) {
            val coreTitle = cleanTitle
                .replace(BRACKET_CONTENT_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
                .ifEmpty { cleanTitle }
            val primaryArtist = cleanArtist.substringBefore(",").substringBefore("&").trim()
            val strippedTheArtist = primaryArtist.removePrefixIgnoringCase("the ").trim()
            val queryArtist = strippedTheArtist.ifEmpty { primaryArtist }
            val searchTerms = listOfNotNull(
                if (queryArtist.isNotEmpty()) "$coreTitle $queryArtist mediatype:(audio)" else null,
                if (queryArtist.isNotEmpty()) "title:($coreTitle) AND creator:($queryArtist) AND mediatype:(audio)" else null,
            ).distinct()

            for (rawQuery in searchTerms) {
                val encoded = URLEncoder.encode(rawQuery, "UTF-8")
                val searchUrl =
                    "https://archive.org/advancedsearch.php?q=$encoded&fl[]=identifier,title,creator,mediatype&rows=8&output=json"
                val body = executeGet(searchUrl) ?: continue
                val docs = runCatching {
                    json.parseToJsonElement(body).jsonObject["response"]?.jsonObject?.get("docs")?.jsonArray
                }.getOrNull() ?: continue

                val matchingDocs = docs.mapNotNull { el ->
                    val obj = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                    val id = obj["identifier"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        ?: return@mapNotNull null
                    val docTitle = elementAsText(obj["title"])
                    val docCreator = elementAsText(obj["creator"])
                    if (hasDisqualifiedTerm("$docTitle\n$docCreator", cleanTitle, cleanArtist)) {
                        return@mapNotNull null
                    }
                    Triple(id, docTitle, docCreator)
                }.take(4)

                var bestPair: Pair<Int, ArchiveFileCandidate>? = null
                for ((ident, docTitle, docCreator) in matchingDocs) {
                    val filesJson = executeGet("https://archive.org/metadata/${URLEncoder.encode(ident, "UTF-8")}/files")
                        ?: continue
                    val files = runCatching {
                        json.parseToJsonElement(filesJson).jsonObject["result"]?.jsonArray
                    }.getOrNull() ?: continue

                    for (fileEl in files) {
                        val fObj = fileEl as? kotlinx.serialization.json.JsonObject ?: continue
                        val fileName = fObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        val source = fObj["source"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (source != "original" && source != "derivative") continue
                        if (!fileName.endsWith(".mp3", ignoreCase = true) &&
                            !fileName.endsWith(".m4a", ignoreCase = true) &&
                            !fileName.endsWith(".flac", ignoreCase = true) &&
                            !fileName.endsWith(".ogg", ignoreCase = true)
                        ) {
                            continue
                        }
                        val durMs = parseLengthMs(fObj["length"]?.jsonPrimitive?.contentOrNull)
                        val candidate = ArchiveFileCandidate(
                            identifier = ident,
                            docTitle = docTitle,
                            docCreator = docCreator,
                            fileName = fileName,
                            durationMs = durMs,
                        )
                        val score = scoreCandidate(
                            candidate = candidate,
                            targetTitle = cleanTitle,
                            coreTitle = coreTitle,
                            targetArtist = cleanArtist,
                            targetDurationMs = targetDurationMs,
                        ) ?: continue
                        if (bestPair == null || score > bestPair.first) {
                            bestPair = score to candidate
                        }
                    }
                }

                val winner = bestPair?.second ?: continue
                val encodedId = URLEncoder.encode(winner.identifier, "UTF-8").replace("+", "%20")
                val encodedFile = winner.fileName.split("/").joinToString("/") { seg ->
                    URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
                }
                val finalUrl = "https://archive.org/download/$encodedId/$encodedFile"
                Log.d(TAG, "Resolved full track via Archive.org: ${winner.fileName} (${winner.durationMs / 1000}s)")
                cache[key] = finalUrl
                return@withTimeoutOrNull finalUrl
            }
            null
        }
    }

    private fun elementAsText(el: JsonElement?): String {
        return when (el) {
            is JsonPrimitive -> el.contentOrNull.orEmpty()
            is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(" ")
            else -> ""
        }
    }

    private fun executeGet(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
                )
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun cacheKey(title: String, artist: String): String =
        "${artist.trim().lowercase()}|${title.trim().lowercase()}"

    internal companion object {
        private const val TAG = "ArchiveAudioResolver"
        private val BRACKET_CONTENT_REGEX = Regex("""\([^)]*\)|\[[^\]]*]""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
        private val TOKEN_SPLIT_REGEX = Regex("""[\s\-–—_/.,!?()\[\]]+""")

        private fun wordRegex(term: String): Regex =
            Regex("(?<![\\p{L}\\p{N}])${Regex.escape(term)}(?![\\p{L}\\p{N}])")

        private val DISQUALIFY_REGEXES = listOf(
            "cover", "covers", "кавер", "acoustic", "unplugged", "karaoke", "караоке",
            "tribute", "parody", "instrumental", "инструментал", "minus", "минус",
            "remix", "re-mix", "rmx", "ремикс", "slowed", "reverb", "sped up", "speed up",
            "nightcore", "daycore", "8d", "mashup", "bootleg", "lofi", "lo-fi", "phonk",
            "live", "concert", "dj", "mix", "edit", "flip", "piano", "guitar", "cello",
            "violin", "tutorial", "podcast", "radio", "sermon",
        ).map { it to wordRegex(it) }

        private fun String.removePrefixIgnoringCase(prefix: String): String =
            if (startsWith(prefix, ignoreCase = true)) substring(prefix.length) else this

        internal fun parseLengthMs(raw: String?): Long {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return 0L
            if (':' in clean) {
                val parts = clean.split(":").mapNotNull { it.toDoubleOrNull() }
                return when (parts.size) {
                    2 -> ((parts[0] * 60.0 + parts[1]) * 1000.0).toLong()
                    3 -> ((parts[0] * 3600.0 + parts[1] * 60.0 + parts[2]) * 1000.0).toLong()
                    else -> 0L
                }
            }
            val sec = clean.toDoubleOrNull() ?: return 0L
            return (sec * 1000.0).toLong()
        }

        internal fun hasDisqualifiedTerm(blob: String, targetTitle: String, targetArtist: String): Boolean {
            val lower = blob.lowercase()
            val expectedBlob = "${targetTitle.lowercase()} ${targetArtist.lowercase()}"
            return DISQUALIFY_REGEXES.any { (keyword, regex) ->
                !expectedBlob.contains(keyword) && regex.containsMatchIn(lower)
            }
        }

        internal fun scoreCandidate(
            candidate: ArchiveFileCandidate,
            targetTitle: String,
            coreTitle: String = targetTitle.replace(BRACKET_CONTENT_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim().ifEmpty { targetTitle },
            targetArtist: String,
            targetDurationMs: Long,
        ): Int? {
            if (candidate.durationMs <= 45_000L || candidate.durationMs > 900_000L) return null
            if (targetDurationMs > 0L) {
                val diff = abs(candidate.durationMs - targetDurationMs)
                val maxAllowed = maxOf(15_000L, (targetDurationMs * 0.10).toLong())
                if (diff > maxAllowed) return null
            }

            val blob = "${candidate.docTitle}\n${candidate.docCreator}\n${candidate.fileName}"
            if (hasDisqualifiedTerm(blob, targetTitle, targetArtist)) return null

            val lowerBlob = blob.lowercase()
            val lowerFile = candidate.fileName.lowercase()
            val normTitle = targetTitle.trim().lowercase()
            val normCore = coreTitle.trim().lowercase()
            val titleTokens = normCore.split(TOKEN_SPLIT_REGEX).filter { it.length >= 2 }
            val matchedTokens = titleTokens.count { lowerFile.contains(it) || candidate.docTitle.lowercase().contains(it) }
            val titleMatches = lowerFile.contains(normCore) ||
                lowerFile.contains(normCore.replace(" ", "")) ||
                candidate.docTitle.lowercase().contains(normCore) ||
                (titleTokens.isNotEmpty() && matchedTokens == titleTokens.size)
            if (!titleMatches) return null

            val normArtist = targetArtist.substringBefore(",").substringBefore("&").trim().lowercase()
            val artistVariants = listOfNotNull(
                normArtist.takeIf { it.isNotEmpty() },
                normArtist.removePrefix("the ").trim().takeIf { it.isNotEmpty() },
            ).distinct()
            val artistMatches = artistVariants.isEmpty() || artistVariants.any { lowerBlob.contains(it) }
            if (!artistMatches) return null

            var score = 40
            if (lowerFile.contains(normTitle) || lowerFile.contains(normCore)) score += 20
            if (lowerFile.endsWith(".mp3") || lowerFile.endsWith(".m4a")) score += 15
            if (targetDurationMs > 0L) {
                val diff = abs(candidate.durationMs - targetDurationMs)
                score += when {
                    diff <= 5_000L -> 35
                    diff <= 10_000L -> 22
                    else -> 8
                }
            }
            return score
        }
    }
}
