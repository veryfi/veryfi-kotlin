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
     * @return the new instance.
     */
    fun createClient(clientId: String, username: String = "", apiKey: String, apiVersion: Int = 8): Client {
        return Client(clientId, username, apiKey, apiVersion)
    }
}