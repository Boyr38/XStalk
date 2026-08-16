package com.example.iptvplayer

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch

class ChannelListActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var loadingSpinner: ProgressBar
    private lateinit var emptyText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channel_list)

        recyclerView = findViewById(R.id.channelRecyclerView)
        loadingSpinner = findViewById(R.id.loadingSpinner)
        emptyText = findViewById(R.id.emptyText)
        recyclerView.layoutManager = LinearLayoutManager(this)

        val portalTypeStr = intent.getStringExtra("portal_type") ?: PortalType.XTREAM_CODES.name
        val portalType = PortalType.valueOf(portalTypeStr)
        val creds = LoginCredentials(
            type = portalType,
            serverUrl = intent.getStringExtra("server_url") ?: "",
            username = intent.getStringExtra("username"),
            password = intent.getStringExtra("password"),
            macAddress = intent.getStringExtra("mac_address")
        )

        loadChannels(creds)
    }

    private fun loadChannels(creds: LoginCredentials) {
        lifecycleScope.launch {
            val result = if (creds.type == PortalType.XTREAM_CODES) {
                XtreamClient(creds).getChannels()
            } else {
                StalkerClient(creds).getChannels()
            }

            loadingSpinner.visibility = View.GONE

            result.onSuccess { channels ->
                if (channels.isEmpty()) {
                    emptyText.visibility = View.VISIBLE
                } else {
                    recyclerView.adapter = ChannelAdapter(channels) { channel ->
                        val intent = Intent(this@ChannelListActivity, PlayerActivity::class.java)
                        intent.putExtra("stream_url", channel.streamUrl)
                        intent.putExtra("channel_name", channel.name)
                        startActivity(intent)
                    }
                }
            }.onFailure { e ->
                Toast.makeText(
                    this@ChannelListActivity,
                    "Failed to load channels: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
                emptyText.visibility = View.VISIBLE
            }
        }
    }
}
