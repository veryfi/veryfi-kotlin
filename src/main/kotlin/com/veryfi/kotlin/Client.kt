package com.veryfi.kotlin

import com.veryfi.kotlin.Constants.ACCEPT
import com.veryfi.kotlin.Constants.APPLICATION_JSON
import com.veryfi.kotlin.Constants.AUTHORIZATION
import com.veryfi.kotlin.Constants.CLIENT_ID
import com.veryfi.kotlin.Constants.CONTENT_TYPE
import com.veryfi.kotlin.Constants.FILE_DATA
import com.veryfi.kotlin.Constants.FILE_NAME
import com.veryfi.kotlin.Constants.FILE_URL
import com.veryfi.kotlin.Constants.FILE_URLS
import com.veryfi.kotlin.Constants.FORM_URL_ENCODED
import com.veryfi.kotlin.Constants.USER_AGENT
import com.veryfi.kotlin.Constants.USER_AGENT_KOTLIN
import com.veryfi.kotlin.Constants.X_VERYFI_REQUEST_TIMESTAMP
import org.json.JSONObject
import java.io.*
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.logging.Logger


/**
 *  Veryfi API client for kotlin
 * @param clientId the [String] provided by Veryfi.
 * @param username the [String] provided by Veryfi. Optional for client-scoped (`vrfk_`) keys,
 *   required for legacy keys.
 * @param apiKey the [String] provided by Veryfi. Client-scoped keys start with `vrfk_` and are sent as
 *   `Authorization: Bearer <key>`; any other key is sent as `Authorization: apikey <username>:<key>`.
 * @param apiVersion the API version. Client-scoped (`vrfk_`) keys require v8.
 * @throws IllegalArgumentException if a legacy key has no username, or a `vrfk_` key is used with an API version other than 8.
 */
class Client(
    private val clientId: String,
    private val username: String = "",
    private val apiKey: String,
    private val apiVersion: Int
) {
    internal val logger = Logger.getLogger("ClientImpl")
    private var baseUrl = "https://api.veryfi.com/api/"
    private var timeOut = 120
    private var httpClient: HttpClient

    /**
     * Creates an instance of [ClientImpl].
     */
    init {
        require(isClientScopedKey() || username.isNotEmpty()) {
            "username is required for legacy API keys (only client-scoped ${Constants.BEARER_KEY_PREFIX} keys may omit it)"
        }
        require(!isClientScopedKey() || apiVersion == Constants.BEARER_KEY_API_VERSION) {
            "Client-scoped (${Constants.BEARER_KEY_PREFIX}) API keys only work with API v${Constants.BEARER_KEY_API_VERSION} (got v$apiVersion)"
        }
        httpClient = HttpClient.newHttpClient()
    }

    /**
     * Whether [apiKey] is a client-scoped key (exact `vrfk_` prefix), which authenticates as a Bearer token.
     */
    private fun isClientScopedKey(): Boolean = apiKey.startsWith(Constants.BEARER_KEY_PREFIX)

    /**
     * Returns a [String] API Base URL with API Version.
     * @return the url [String]
     */
    private val url: String
        get() = baseUrl + "v" + apiVersion

    /**
     * Submit the HTTP request.
     * @param httpVerb HTTP Method
     * @param endpointName Endpoint name such as 'documents', 'users', etc.
     * @param requestArguments SON payload to send to Veryfi
     * @return A JSON of the response data.
     */
    internal fun request(httpVerb: HttpMethod, endpointName: String, requestArguments: JSONObject?): String {
        return request(httpVerb, endpointName, requestArguments, false)
    }

    /**
     * Submit the HTTP request.
     * @param httpVerb HTTP Method
     * @param endpointName Endpoint name such as 'documents', 'users', etc.
     * @param requestArguments JSON payload to send to Veryfi
     * @param hasFiles true if there are any files to be submitted as binary.
     * @return A JSON of the response data.
     */
    private fun request(
        httpVerb: HttpMethod,
        endpointName: String,
        requestArguments: JSONObject?,
        hasFiles: Boolean
    ): String {
        val request = getHttpRequest(httpVerb, endpointName, requestArguments, hasFiles)
        return try {
            val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
            val body = response.body()
            if (!isValidJson(body)) {
                return buildInvalidResponseErrorJson(response.statusCode(), body)
            }
            if (response.headers() != null) {
                val traceId = response.headers().firstValue("x-veryfi-trace-id")
                if (traceId.isPresent) {
                    logger.info("x-veryfi-trace-id: ${traceId.get()}")
                    return addTraceIdToResponse(body, traceId.get())
                }
            }
            body
        } catch (e: Exception) {
            logger.severe(e.message)
            val message = e.message ?: "Unknown error"
            JSONObject().apply {
                put("details", org.json.JSONArray().apply {
                    put(JSONObject().apply { put("reason", e.toString()) })
                })
                put("error", message)
                put("status", "fail")
            }.toString()
        }
    }

    /**
     * Submit the HTTP request.
     * @param httpVerb HTTP Method
     * @param endpointName Endpoint name such as 'documents', 'users', etc.
     * @param requestArguments JSON payload to send to Veryfi
     * @return A JSON of the response data.
     */
    internal fun requestAsync(
        httpVerb: HttpMethod, endpointName: String,
        requestArguments: JSONObject
    ): CompletableFuture<String> {
        val request = getHttpRequest(httpVerb, endpointName, requestArguments, false)
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
            .thenApply { obj: HttpResponse<String> ->
                val body = obj.body()
                if (!isValidJson(body)) {
                    return@thenApply buildInvalidResponseErrorJson(obj.statusCode(), body)
                }
                var traceId: String? = null
                if (obj.headers() != null) {
                    val traceIdHeader = obj.headers().firstValue("x-veryfi-trace-id")
                    if (traceIdHeader.isPresent) {
                        traceId = traceIdHeader.get()
                        logger.info("x-veryfi-trace-id: $traceId")
                    }
                }
                addTraceIdToResponse(body, traceId)
            }
    }

    /**
     * Creates the HTTP request Object.
     * @param httpVerb HTTP Method
     * @param endpointName Endpoint name such as 'documents', 'users', etc.
     * @param requestArguments JSON payload to send to Veryfi
     * @param hasFiles true if there are any files to be submitted as binary.
     * @return request Object for the HttpClient [HttpRequest]
     */
    private fun getHttpRequest(
        httpVerb: HttpMethod, endpointName: String, requestArguments: JSONObject?,
        hasFiles: Boolean
    ): HttpRequest {
        val request: HttpRequest
        var apiUrl = "$url/partner$endpointName"
        val headers = getHeaders(hasFiles, requestArguments)

        if (httpVerb == HttpMethod.GET && requestArguments != null) {
            // Convert JSONObject to query string
            val queryString = buildQueryString(requestArguments)
            // Append query string to the URL
            apiUrl = "$apiUrl?$queryString"
        }
        request = when (httpVerb) {
            HttpMethod.DELETE -> HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(Duration.ofSeconds(timeOut.toLong()))
                .headers(*headers.toTypedArray())
                .DELETE()
                .build()
            HttpMethod.POST -> HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(Duration.ofSeconds(timeOut.toLong()))
                .headers(*headers.toTypedArray())
                .POST(HttpRequest.BodyPublishers.ofString(requestArguments.toString()))
                .build()
            HttpMethod.PUT -> HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(Duration.ofSeconds(timeOut.toLong()))
                .headers(*headers.toTypedArray())
                .PUT(HttpRequest.BodyPublishers.ofString(requestArguments.toString()))
                .build()
            else -> HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(Duration.ofSeconds(timeOut.toLong()))
                .headers(*headers.toTypedArray())
                .GET()
                .build()
        }
        return request
    }

    /**
     * Returns a [String] ApiKey for the headers of the request.
     * @return the ApiKey [String]
     */
    private fun getApiKey(): String {
        // Client-scoped keys (vrfk_ prefix) authenticate as a Bearer token and need no username;
        // all other keys use the legacy `apikey <username>:<key>` format.
        return if (isClientScopedKey()) {
            "Bearer $apiKey"
        } else {
            "apikey $username:$apiKey"
        }
    }

    /**
     * Prepares the headers needed for a request.
     * @param hasFiles true if there are any files to be submitted as binary
     * @param requestArguments JSON payload to send to Veryfi [JSONObject]
     * @return List of the headers
     */
    private fun getHeaders(hasFiles: Boolean, requestArguments: JSONObject?): List<String> {
        val date = Date()
        val timeStamp = date.time
        val headers: MutableList<String> = ArrayList()
        val jsonHeaders = JSONObject()
        jsonHeaders.put(USER_AGENT, USER_AGENT_KOTLIN)
        jsonHeaders.put(ACCEPT, APPLICATION_JSON)
        jsonHeaders.put(CONTENT_TYPE, APPLICATION_JSON)
        jsonHeaders.put(CLIENT_ID, clientId)
        jsonHeaders.put(AUTHORIZATION, getApiKey())
        if (hasFiles) {
            headers.add(CONTENT_TYPE)
            headers.add(FORM_URL_ENCODED)
        }
        jsonHeaders.put(X_VERYFI_REQUEST_TIMESTAMP, timeStamp.toString())
        for (key in JSONObject.getNames(jsonHeaders)) {
            headers.add(key)
            headers.add(jsonHeaders.getString(key))
        }
        return headers
    }

    // Utility to build query string from JSONObject
    private fun buildQueryString(jsonObject: JSONObject): String {
        val queryString = StringBuilder()
        for (key in jsonObject.keySet()) {
            val value = jsonObject[key].toString()
            if (queryString.length > 0) {
                queryString.append("&")
            }
            queryString.append(URLEncoder.encode(key, StandardCharsets.UTF_8))
            queryString.append("=")
            queryString.append(URLEncoder.encode(value, StandardCharsets.UTF_8))
        }
        return queryString.toString()
    }

    /**
     * Define new time out for the requests in seconds
     * @param timeOut of the http requests in seconds
     */
    fun setTimeOut(timeOut: Int) {
        this.timeOut = timeOut
    }

    /**
     * By default, the base URL is https://api.veryfi.com/api/;
     * @param baseUrl for the Veryfi API
     */
    fun setBaseUrl(baseUrl: String) {
        this.baseUrl = baseUrl
    }

    fun setHttpClient(httpClient: HttpClient) {
        this.httpClient = httpClient
    }

    /**
     * Returns true if the string is valid JSON object.
     */
    private fun isValidJson(s: String): Boolean {
        if (s.isBlank()) return false
        return try {
            JSONObject(s)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Builds a JSON error response for invalid (non-JSON) HTTP response body.
     * @param statusCode HTTP status code
     * @param rawResponse Raw response body
     */
    private fun buildInvalidResponseErrorJson(statusCode: Int, rawResponse: String): String {
        return JSONObject().apply {
            put("details", org.json.JSONArray().apply {
                put(JSONObject().apply { put("response", rawResponse) })
            })
            put("error", "Status code $statusCode")
            put("status", "fail")
        }.toString()
    }

    /**
     * Sets a custom HttpClient to be used for API requests.
     * @param httpClient The HttpClient instance to use for HTTP requests.
     */
    private fun addTraceIdToResponse(responseBody: String, traceId: String?): String {
        return try {
            if (traceId != null && responseBody.isNotEmpty()) {
                val jsonResponse = JSONObject(responseBody)
                jsonResponse.put("x_veryfi_trace_id", traceId)
                jsonResponse.toString()
            } else {
                responseBody
            }
        } catch (e: Exception) {
            // If response is not valid JSON, return as-is
            logger.warning("Could not parse response as JSON, returning original response")
            responseBody
        }
    }

    /**
     * Creates the JSON Object for the parameters of the request
     * @param filePath Path on disk to a file to submit for data extraction
     * @param parameters Additional request parameters
     * @return the JSON object of the parameters of the request
     */
    fun getArguments(
        filePath: String,
        parameters: JSONObject?
    ): JSONObject {
        val fileName = filePath.replace("^.*[/\\\\]".toRegex(), "")
        val file = File(filePath)
        var base64EncodedString: String? = ""
        try {
            if (file.exists() && file.canRead()) {
                base64EncodedString = Base64.getEncoder().encodeToString(file.readBytes())
            }
        } catch (e: IOException) {
            logger.severe(e.message)
        }
        val requestArguments = JSONObject()
        requestArguments.put(FILE_NAME, fileName)
        requestArguments.put(FILE_DATA, base64EncodedString)
        if (parameters != null && !parameters.isEmpty) {
            for (key in JSONObject.getNames(parameters)) {
                requestArguments.put(key, parameters[key])
            }
        }
        return requestArguments
    }

    /**
     * Creates the JSON object of the parameters of the request
     * @param fileUrl Required if file_urls isn't specified. Publicly accessible URL to a file, e.g. "https://cdn.example.com/receipt.jpg".
     * @param fileUrls Required if file_url isn't specifies. List of publicly accessible URLs to multiple files, e.g. ["https://cdn.example.com/receipt1.jpg", "https://cdn.example.com/receipt2.jpg"]
     * @param parameters Additional request parameters
     * @return JSON object of the request arguments
     */
    fun getArguments(
        fileUrl: String?,
        fileUrls: List<String?>?,
        parameters: JSONObject?
    ): JSONObject {
        val requestArguments = JSONObject()
        if (fileUrl != null) {
            requestArguments.put(FILE_URL, fileUrl)
        }
        if (fileUrls != null) {
            requestArguments.put(FILE_URLS, fileUrls)
        }
        if (parameters != null && !parameters.isEmpty) {
            for (key in JSONObject.getNames(parameters)) {
                requestArguments.put(key, parameters[key])
            }
        }
        return requestArguments
    }

}