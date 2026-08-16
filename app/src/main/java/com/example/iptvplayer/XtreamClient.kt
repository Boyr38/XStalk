package com.example.iptvplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

/**
 * Xtream Codes is a simple REST+JSON API. There's no separate "login step" that returns
 * a token - every request just includes username/password as query params, and the server
 * validates them each time.
 */
class XtreamClient(private val creds: LoginCredentials) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun baseUrl(): String {
        // Users often paste URLs with or without a trailing slash / http prefix - normalize it.
        var url = creds.serverUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "http://$url"
        }
        if (url.endsWith("/")) url = url.dropLast(1)
        return url
    }

    /**
     * Validates credentials by hitting player_api.php with no action - a successful response
     * with user_info.auth == 1 means login is good.
     */
    suspend fun login(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val url = "${baseUrl()}/player_api.php?username=${creds.username}&password=${creds.password}"
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Server returned ${response.code}"))
                }
                val body = response.body?.string() ?: return@withContext Result.failure(Exception("Empty response"))
                val json = org.json.JSONObject(body)
                val userInfo = json.optJSONObject("user_info")
                val auth = userInfo?.optInt("auth", 0) ?: 0
                if (auth == 1) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Invalid username or password"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches the live TV channel list and builds direct stream URLs.
     * Xtream stream URLs follow a predictable pattern:
     * http://server:port/live/username/password/streamID.ts
     */
    suspend fun getChannels(): Result<List<Channel>> = withContext(Dispatchers.IO) {
        try {
            val url = "${baseUrl()}/player_api.php?username=${creds.username}&password=${creds.password}&action=get_live_streams"
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Server returned ${response.code}"))
                }
                val body = response.body?.string() ?: return@withContext Result.failure(Exception("Empty response"))
                val jsonArray = JSONArray(body)
                val channels = mutableListOf<Channel>()
                for (i in 0 until jsonArray.length()) {
                    val item = jsonArray.getJSONObject(i)
                    val streamId = item.optString("stream_id")
                    val name = item.optString("name", "Channel $streamId")
                    val logo = item.optString("stream_icon", null)
                    val streamUrl = "${baseUrl()}/live/${creds.username}/${creds.password}/$streamId.ts"
                    channels.add(Channel(id = streamId, name = name, streamUrl = streamUrl, logoUrl = logo))
                }
                Result.success(channels)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
