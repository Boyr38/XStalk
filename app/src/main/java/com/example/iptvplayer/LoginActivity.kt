package com.example.iptvplayer

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

class LoginActivity : AppCompatActivity() {

    private lateinit var serverUrlInput: EditText
    private lateinit var usernameInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var macAddressInput: EditText
    private lateinit var xtreamFields: LinearLayout
    private lateinit var stalkerFields: LinearLayout
    private lateinit var connectButton: Button
    private lateinit var loadingSpinner: ProgressBar
    private lateinit var errorText: TextView
    private lateinit var radioXtream: RadioButton
    private lateinit var radioStalker: RadioButton

    companion object {
        const val PREFS_NAME = "iptv_prefs"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        serverUrlInput = findViewById(R.id.serverUrlInput)
        usernameInput = findViewById(R.id.usernameInput)
        passwordInput = findViewById(R.id.passwordInput)
        macAddressInput = findViewById(R.id.macAddressInput)
        xtreamFields = findViewById(R.id.xtreamFields)
        stalkerFields = findViewById(R.id.stalkerFields)
        connectButton = findViewById(R.id.connectButton)
        loadingSpinner = findViewById(R.id.loadingSpinner)
        errorText = findViewById(R.id.errorText)
        radioXtream = findViewById(R.id.radioXtream)
        radioStalker = findViewById(R.id.radioStalker)

        val portalGroup = findViewById<RadioGroup>(R.id.portalTypeGroup)
        portalGroup.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.radioXtream) {
                xtreamFields.visibility = View.VISIBLE
                stalkerFields.visibility = View.GONE
            } else {
                xtreamFields.visibility = View.GONE
                stalkerFields.visibility = View.VISIBLE
            }
        }

        loadSavedCredentials()

        connectButton.setOnClickListener {
            attemptLogin()
        }
    }

    private fun loadSavedCredentials() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        serverUrlInput.setText(prefs.getString("server_url", ""))
        usernameInput.setText(prefs.getString("username", ""))
        passwordInput.setText(prefs.getString("password", ""))
        macAddressInput.setText(prefs.getString("mac_address", ""))
        if (prefs.getString("portal_type", "XTREAM_CODES") == "STALKER_PORTAL") {
            radioStalker.isChecked = true
        }
    }

    private fun saveCredentials(creds: LoginCredentials) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("server_url", creds.serverUrl)
            putString("username", creds.username ?: "")
            putString("password", creds.password ?: "")
            putString("mac_address", creds.macAddress ?: "")
            putString("portal_type", creds.type.name)
            apply()
        }
    }

    private fun attemptLogin() {
        val serverUrl = serverUrlInput.text.toString().trim()
        if (serverUrl.isEmpty()) {
            showError("Enter a server/portal URL")
            return
        }

        val isXtream = radioXtream.isChecked
        val creds: LoginCredentials

        if (isXtream) {
            val username = usernameInput.text.toString().trim()
            val password = passwordInput.text.toString().trim()
            if (username.isEmpty() || password.isEmpty()) {
                showError("Enter username and password")
                return
            }
            creds = LoginCredentials(
                type = PortalType.XTREAM_CODES,
                serverUrl = serverUrl,
                username = username,
                password = password
            )
        } else {
            val mac = macAddressInput.text.toString().trim()
            if (mac.isEmpty()) {
                showError("Enter the MAC address")
                return
            }
            creds = LoginCredentials(
                type = PortalType.STALKER_PORTAL,
                serverUrl = serverUrl,
                macAddress = mac
            )
        }

        setLoading(true)
        errorText.visibility = View.GONE

        lifecycleScope.launch {
            val result = if (creds.type == PortalType.XTREAM_CODES) {
                XtreamClient(creds).login()
            } else {
                StalkerClient(creds).login()
            }

            setLoading(false)

            result.onSuccess {
                saveCredentials(creds)
                val intent = Intent(this@LoginActivity, ChannelListActivity::class.java)
                intent.putExtra("portal_type", creds.type.name)
                intent.putExtra("server_url", creds.serverUrl)
                intent.putExtra("username", creds.username)
                intent.putExtra("password", creds.password)
                intent.putExtra("mac_address", creds.macAddress)
                startActivity(intent)
            }.onFailure { e ->
                showError(e.message ?: getString(R.string.login_failed))
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        loadingSpinner.visibility = if (loading) View.VISIBLE else View.GONE
        connectButton.isEnabled = !loading
        connectButton.text = if (loading) getString(R.string.connecting) else getString(R.string.connect_button)
    }

    private fun showError(message: String) {
        errorText.text = message
        errorText.visibility = View.VISIBLE
    }
}
