package com.veryfi.kotlin

/**
 * Factory for creating instances of [Client].
 */
object VeryfiClientFactory {
    /**
     * Creates an instance of [Client].
     * @param clientId the [String] provided by Veryfi.
     * @param username the [String] provided by Veryfi. Optional: omit for client-scoped (vrfk_) keys.
     * @param apiKey the [String] provided by Veryfi. Client-scoped keys start with `vrfk_` and are
     *   sent as a Bearer token; other keys use the legacy `apikey <username>:<key>` format.
     * @param apiVersion the API version (default 8). Client-scoped (vrfk_) keys only work with v8.
     * @return the new instance.
     * @throws IllegalArgumentException if a legacy key has no username, or a vrfk_ key is used with an API version other than 8.
     */
    fun createClient(clientId: String, username: String = "", apiKey: String, apiVersion: Int = 8): Client {
        return Client(clientId, username, apiKey, apiVersion)
    }
}