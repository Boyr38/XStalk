package com.example.iptvplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Stalker/Ministra portals use a multi-step flow:
 *   1. "handshake" - exchange a token using the MAC address as identity
 *   2. use that token as a Bearer/Authorization header on subsequent calls
 *   3. "get_profile" - confirms the MAC is authorized on this portal
 *   4. "get_ordered_list" - returns the channel list
 *
 * Every request also needs specific cookies (mac, stb_lang, timezone) that real STB devices
 * send. Some portals are strict about these being present.
 */
class StalkerClient(private val creds: LoginCredentials) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private var token: String? = null

    private fun baseUrl(): String {
        var url = creds.serverUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "http://$url"
        }
        if (url.endsWith("/")) url = url.dropLast(1)
        return url
    }

    private fun mac(): String = creds.macAddress?.trim() ?: ""

    private fun commonHeaders(builder: Request.Builder) {
        builder.addHeader(
            "Cookie",
            "mac=${mac()}; stb_lang=en; timezone=Europe/London"
        )
        builder.addHeader("User-Agent", "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3")
        token?.let { builder.addHeader("Authorization", "Bearer $it") }
    }

    suspend fun login(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val url = "${baseUrl()}/portal.php?type=stb&action=handshake&JsHttpRequest=1-xml"
            val reqBuilder = Request.Builder().url(url)
            commonHeaders(reqBuilder)
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Server returned ${response.code}"))
                }
                val body = response.body?.string() ?: return@withContext Result.failure(Exception("Empty response"))
                val json = JSONObject(body)
                val js = json.optJSONObject("js")
                val newToken = js?.optString("token")
                if (newToken.isNullOrEmpty()) {
                    return@withContext Result.failure(Exception("No token returned - check portal URL and MAC address"))
                }
                token = newToken
            }

            // Confirm the MAC is actually authorized (get_profile) before declaring success
            val profileUrl = "${baseUrl()}/portal.php?type=stb&action=get_profile&JsHttpRequest=1-xml"
            val profileBuilder = Request.Builder().url(profileUrl)
            commonHeaders(profileBuilder)
            client.newCall(profileBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Profile check failed: ${response.code}"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches "all" channels ordered list. Stalker portals return a paginated structure;
     * this pulls the first page which is normally enough for the full list on most portals.
     * Stream URLs from get_ordered_list are already-playable "cmd" fields.
     */
    suspend fun getChannels(): Result<List<Channel>> = withContext(Dispatchers.IO) {
        try {
            val url = "${baseUrl()}/portal.php?type=itv&action=get_all_channels&JsHttpRequest=1-xml"
            val reqBuilder = Request.Builder().url(url)
            commonHeaders(reqBuilder)
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Server returned ${response.code}"))
                }
                val body = response.body?.string() ?: return@withContext Result.failure(Exception("Empty response"))
                val json = JSONObject(body)
                val js = json.optJSONObject("js")
                val data = js?.optJSONArray("data")
                    ?: return@withContext Result.failure(Exception("No channel data in response"))

                val channels = mutableListOf<Channel>()
                for (i in 0 until data.length()) {
                    val item = data.getJSONObject(i)
                    val id = item.optString("id")
                    val name = item.optString("name", "Channel $id")
                    // "cmd" is usually formatted like "ffmpeg http://actual-stream-url" - strip the prefix
                    var cmd = item.optString("cmd", "")
                    if (cmd.startsWith("ffmpeg ")) cmd = cmd.removePrefix("ffmpeg ")
                    val logo = item.optString("logo", null)
                    if (cmd.isNotEmpty()) {
                        channels.add(Channel(id = id, name = name, streamUrl = resolveStreamUrl(cmd), logoUrl = logo))
                    }
                }
                Result.success(channels)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Some Stalker portals give back a "create_link" command instead of a direct URL,
     * which needs a second call to resolve into the actual stream link. This handles that case;
     * if cmd is already a direct http(s) URL, it's returned as-is.
     */
    private suspend fun resolveStreamUrl(cmd: String): String {
        if (cmd.startsWith("http://") || cmd.startsWith("https://")) {
            return cmd
        }
        return try {
            val encoded = java.net.URLEncoder.encode(cmd, "UTF-8")
            val url = "${baseUrl()}/portal.php?type=itv&action=create_link&cmd=$encoded&JsHttpRequest=1-xml"
            val reqBuilder = Request.Builder().url(url)
            commonHeaders(reqBuilder)
            client.newCall(reqBuilder.build()).execute().use { response ->
                val body = response.body?.string() ?: return cmd
                val json = JSONObject(body)
                val js = json.optJSONObject("js")
                var resolvedCmd = js?.optString("cmd") ?: cmd
                if (resolvedCmd.startsWith("ffmpeg ")) resolvedCmd = resolvedCmd.removePrefix("ffmpeg ")
                resolvedCmd
            }
        } catch (e: Exception) {
            cmd
        }
    }
}
