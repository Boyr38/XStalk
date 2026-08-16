package com.example.iptvplayer

/**
 * A single playable channel, regardless of which backend (Xtream or Stalker) it came from.
 * PlayerActivity only ever deals with this normalized shape.
 */
data class Channel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null
)

enum class PortalType {
    XTREAM_CODES,
    STALKER_PORTAL
}

/**
 * Holds whatever fields are needed to authenticate, for either backend.
 * Only the relevant fields are populated depending on type.
 */
data class LoginCredentials(
    val type: PortalType,
    val serverUrl: String,
    val username: String? = null,
    val password: String? = null,
    val macAddress: String? = null
)
