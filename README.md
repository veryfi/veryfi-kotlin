<img src="https://user-images.githubusercontent.com/30125790/212157461-58bdc714-2f89-44c2-8e4d-d42bee74854e.png#gh-dark-mode-only" width="200">
<img src="https://user-images.githubusercontent.com/30125790/212157486-bfd08c5d-9337-4b78-be6f-230dc63838ba.png#gh-light-mode-only" width="200">

[![Java - version](https://img.shields.io/badge/OpenJDK-11-red)](https://openjdk.java.net/projects/jdk/11/)
![Coverage](.github/badges/jacoco.svg)

**veryfi** is a Kotlin module for communicating with the [Veryfi OCR API](https://veryfi.com/api/)

## Installation

Install from [Maven](https://mvnrepository.com/) using gradle, a package manager for Kotlin.

Install the package from Maven using gradle:

Gradle using Groovy:

```groovy
dependencies {
    implementation 'com.veryfi:veryfi-kotlin:2.2.0'
}
```

Gradle using Koltin:

```groovy
dependencies {
    implementation("com.veryfi:veryfi-kotlin:2.2.0")
}
```

## Getting Started

### Obtaining Client ID and user keys
If you don't have an account with Veryfi, please go ahead and register here: [https://hub.veryfi.com/signup/api/](https://hub.veryfi.com/signup/api/)

### Kotlin API Client Library
The **veryfi** library can be used to communicate with Veryfi API. All available functionality is described here https://veryfi.github.io/veryfi-kotlin/veryfi/Client.html

Below is the sample script using **veryfi** to OCR and extract data from a document:

```java
object Main {
    @JvmStatic
    fun main(args: Array<String>) {
        val clientId = "your_client_id"
        val clientSecret = "your_client_secret"
        val username = "your_username"
        val apiKey = "your_password"
        val client = createClient(clientId, clientSecret, username, apiKey)
        val categories = listOf("Advertising & Marketing", "Automotive")
        val jsonResponse = client.processDocument("example1.jpg", categories, false, null)
    }
}
``` 

### Authentication

#### Client-scoped keys (recommended)

Veryfi now issues client-scoped API keys. They start with `vrfk_`, aren't tied to a user, and are sent as `Authorization: Bearer <key>`, so `username` can be omitted (pass `apiKey` as a named argument):

```kotlin
val client = VeryfiClientFactory.createClient("your_client_id", apiKey = "vrfk_your_client_scoped_key")
```

#### Legacy keys

Keys without the `vrfk_` prefix keep working. They are sent as `Authorization: apikey <username>:<key>` and require both `username` and `apiKey`:

```kotlin
val client = VeryfiClientFactory.createClient("your_client_id", "your_username", "your_api_key")
```

The key type is picked from the `vrfk_` prefix (an exact prefix: a key like `xvrfk_...` is a legacy key). The `Client-Id` header is sent with both key types.

Client-scoped (`vrfk_`) keys only work with API v8 (the default `apiVersion`); `createClient` throws `IllegalArgumentException` if you pair one with another version. Legacy keys can still use any version.

### Thinking Mode

[Thinking Mode](https://docs.veryfi.com/api/receipts-invoices/process-a-document/) is Veryfi's agentic data extraction: AI agents review and correct receipt and invoice extraction before the response is returned. Pass `"light"` or `"deep"`, and leave it off to use the standard real-time pipeline (`"deep"` takes longer than `"light"`). `processDocument`, `processDocumentUrl` and their `Async` versions accept it. It currently supports receipts and invoices and must be enabled on your account.

You can pass it either as the dedicated `thinking` argument or through the extra `parameters`:

```kotlin
val client = createClient(clientId, clientSecret, username, apiKey)
val categories = listOf("Advertising & Marketing", "Automotive")

// Dedicated argument:
val jsonResponse = client.processDocument("example1.jpg", categories, false, "light", null)

// Or through the extra parameters:
val parameters = JSONObject()
parameters.put("thinking", "deep")
val jsonResponse2 = client.processDocument("example1.jpg", categories, false, parameters)
```

Update a document
```java
object Main {
    @JvmStatic
    fun main(args: Array<String>) {
        val clientId = "your_client_id"
        val clientSecret = "your_client_secret"
        val username = "your_username"
        val apiKey = "your_password"
        val client = createClient(clientId, clientSecret, username, apiKey)
        val documentId = "your_document_id"
        val parameters = JSONObject()
        parameters.put("category", "Meals & Entertainment")
        parameters.put("total", 11.23)
        val jsonResponse = client.updateDocument(documentId, parameters)
    }
}
```

## Need help?
Visit https://docs.veryfi.com/ to access integration guides and usage notes in the Veryfi API Documentation Portal

If you run into any issue or need help installing or using the library, please contact support@veryfi.com.

If you found a bug in this library or would like new features added, then open an issue or pull requests against this repo!

To learn more about Veryfi visit https://www.veryfi.com/

## Tutorial


Below is an introduction to the Kotlin SDK.


[Link to blog post →](https://www.veryfi.com/kotlin/)
