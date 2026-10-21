package com.anasivs.opengymwatch.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.concurrent.TimeUnit

/** An answer from the server that was not a success: `error` is its human-readable message. */
class ApiException(val status: Int, message: String, val code: String? = null) : Exception(message)

class DataResult(val stateJson: String?, val rev: Int)
class MeResult(val userId: String, val userName: String, val renewedToken: String?)

/**
 * The slice of openGym's HTTP API the watch uses (api/openapi.yaml upstream):
 * pairing, identity, and the whole-state document with its revision.
 */
class OpenGymApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    /** POST /api/pair/redeem: the one-shot code becomes a Bearer token. No session needed. */
    suspend fun redeem(base: String, code: String): Pairing = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("code", code) }.toString().toRequestBody(jsonType)
        val req = Request.Builder().url("$base/api/pair/redeem").post(body).build()
        val obj = call(req)
        val token = obj.str("token")
        val user = obj["user"] as? JsonObject
        if (token == null || user == null) {
            throw ApiException(200, "The server answered with something other than openGym data.", "bad-response")
        }
        Pairing(base, token, user.str("id") ?: "", user.str("name") ?: "")
    }

    /** GET /api/me: who the token belongs to; past half its life the server hands back a renewed token. */
    suspend fun me(p: Pairing): MeResult = withContext(Dispatchers.IO) {
        val obj = call(get(p, "/api/me"))
        val user = obj["user"] as? JsonObject
        MeResult(user?.str("id") ?: p.userId, user?.str("name") ?: p.userName, obj.str("token"))
    }

    /** GET /api/data/rev: the cheap poll, fetch the document only when this moved. */
    suspend fun rev(p: Pairing): Int = withContext(Dispatchers.IO) {
        (call(get(p, "/api/data/rev"))["rev"] as? JsonPrimitive)?.intOrNull ?: 0
    }

    /** GET /api/data: the whole state, or null when nothing was ever synced. */
    suspend fun data(p: Pairing): DataResult = withContext(Dispatchers.IO) {
        val obj = call(get(p, "/api/data"))
        val state = obj["state"]
        val stateJson = if (state == null || state !is JsonObject) null else state.toString()
        DataResult(stateJson, (obj["rev"] as? JsonPrimitive)?.intOrNull ?: 0)
    }

    private fun get(p: Pairing, path: String): Request =
        Request.Builder().url(p.base + path).header("Authorization", "Bearer " + p.token).get().build()

    private fun call(req: Request): JsonObject =
        client.newCall(req).execute().use { res ->
            val text = res.body?.string() ?: ""
            val obj = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
            if (!res.isSuccessful) {
                throw ApiException(res.code, obj?.str("error") ?: "HTTP ${res.code}", obj?.str("code"))
            }
            obj ?: throw ApiException(res.code, "The server answered with something other than openGym data.", "bad-response")
        }

    companion object {
        /**
         * Accepts what someone types on a watch: bare host, no scheme, trailing slash, stray spaces.
         * Defaults to https:// like the phone app. Returns null when it is not a usable address.
         */
        fun normalizeServer(raw: String): String? {
            val s = raw.trim()
            if (s.isEmpty()) return null
            val withScheme = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(s)) s else "https://$s"
            val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host ?: return null
            val port = if (uri.port > 0) ":${uri.port}" else ""
            return "$scheme://$host$port"
        }

        /** The code alphabet is ABCDEFGHJKLMNPQRSTUVWXYZ23456789; keyboards add spaces and lowercase. */
        fun normalizeCode(raw: String): String = raw.uppercase().filter { it.isLetterOrDigit() }
    }
}

internal fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
