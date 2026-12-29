package id.vern.zetagram.network.http

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import id.vern.zetagram.core.common.TextToolsProviderConfig
import id.vern.zetagram.core.models.TextToolText
import java.util.Locale

/**
 * Google (no key), DeepL and Yandex (the user's own API key) translation.
 * These services translate plain text, so formatting entities are not carried over.
 */
class TranslationServiceProvider(
    private val httpClient: HttpClient = createProviderClient(),
) {
    suspend fun translate(
        texts: List<TextToolText>,
        language: String,
        config: TextToolsProviderConfig,
    ): List<TextToolText> = when (config.provider) {
        "google" -> buildList { for (text in texts) add(TextToolText(translateWithGoogle(text.text, language))) }
        "deepl" -> translateWithDeepL(texts, language, config.apiKey)
        "yandex" -> translateWithYandex(texts, language, config.apiKey)
        else -> throw TextProviderException("Unknown translation service", retryable = false)
    }

    private suspend fun translateWithGoogle(text: String, language: String): String {
        val target = googleLanguage(language)
        val translated = StringBuilder()
        for ((chunk, separator) in chunkText(text)) {
            if (chunk.isBlank()) {
                translated.append(chunk).append(separator)
                continue
            }
            val body = request("Google") {
                httpClient.submitForm(
                    url = "https://translate.googleapis.com/translate_a/single",
                    formParameters = parameters {
                        append("client", "gtx")
                        append("sl", "auto")
                        append("tl", target)
                        append("dt", "t")
                        append("q", chunk)
                    },
                )
            }
            translated.append(parseGoogle(body)).append(separator)
        }
        return translated.toString()
    }

    private fun parseGoogle(body: String): String = try {
        val segments = Json.parseToJsonElement(body).jsonArray.firstOrNull() as? JsonArray
            ?: throw IllegalArgumentException("missing segments")
        segments.joinToString("") { segment ->
            (segment as? JsonArray)?.firstOrNull()?.jsonPrimitive?.content
                ?: throw IllegalArgumentException("missing segment text")
        }.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("empty translation")
    } catch (error: TextProviderException) {
        throw error
    } catch (error: Exception) {
        throw TextProviderException("Google translation returned invalid text", retryable = false, cause = error)
    }

    private suspend fun translateWithDeepL(
        texts: List<TextToolText>,
        language: String,
        apiKey: String,
    ): List<TextToolText> {
        requireKey("DeepL", apiKey)
        val host = if (apiKey.trim().endsWith(":fx")) "api-free.deepl.com" else "api.deepl.com"
        return buildList { for (batch in subBatches(texts)) addAll(deepLBatch(batch, language, apiKey, host)) }
    }

    private suspend fun deepLBatch(
        texts: List<TextToolText>,
        language: String,
        apiKey: String,
        host: String,
    ): List<TextToolText> {
        val body = request("DeepL") {
            httpClient.post("https://$host/v2/translate") {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Authorization, "DeepL-Auth-Key ${apiKey.trim()}")
                setBody(
                    buildJsonObject {
                        put("text", buildJsonArray { texts.forEach { add(JsonPrimitive(it.text)) } })
                        put("target_lang", deepLLanguage(language))
                    }.toString(),
                )
            }
        }
        return parseTranslations("DeepL", body, texts.size)
    }

    private suspend fun translateWithYandex(
        texts: List<TextToolText>,
        language: String,
        apiKey: String,
    ): List<TextToolText> {
        requireKey("Yandex", apiKey)
        return buildList { for (batch in subBatches(texts)) addAll(yandexBatch(batch, language, apiKey)) }
    }

    private suspend fun yandexBatch(
        texts: List<TextToolText>,
        language: String,
        apiKey: String,
    ): List<TextToolText> {
        val body = request("Yandex") {
            httpClient.post("https://translate.api.cloud.yandex.net/translate/v2/translate") {
                contentType(ContentType.Application.Json)
                // Service-account API keys must not send folderId; Yandex derives it from the key.
                header(HttpHeaders.Authorization, "Api-Key ${apiKey.trim()}")
                setBody(
                    buildJsonObject {
                        put("targetLanguageCode", yandexLanguage(language))
                        put("format", "PLAIN_TEXT")
                        put("texts", buildJsonArray { texts.forEach { add(JsonPrimitive(it.text)) } })
                    }.toString(),
                )
            }
        }
        return parseTranslations("Yandex", body, texts.size)
    }

    private fun parseTranslations(service: String, body: String, expected: Int): List<TextToolText> = try {
        val translations = Json.parseToJsonElement(body).jsonObject["translations"]?.jsonArray
            ?: throw IllegalArgumentException("missing translations")
        require(translations.size == expected)
        translations.map { entry ->
            val text = (entry as? JsonObject)?.get("text")?.jsonPrimitive?.content
            require(!text.isNullOrBlank())
            TextToolText(text)
        }
    } catch (error: TextProviderException) {
        throw error
    } catch (error: Exception) {
        throw TextProviderException(
            "$service translation returned invalid text",
            retryable = false,
            cause = error,
        )
    }

    private suspend fun request(
        service: String,
        block: suspend () -> io.ktor.client.statement.HttpResponse,
    ): String = try {
        withTimeoutOrNull(45_000) {
            val response = block()
            if (!response.status.isSuccess()) {
                throw TextProviderException(
                    "$service translation request failed (${response.status.value})",
                    retryable = response.status.value == 429 || response.status.value in 500..599,
                )
            }
            response.body<String>()
        } ?: throw TextProviderException("$service translation request timed out", retryable = true)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (providerError: TextProviderException) {
        throw providerError
    } catch (error: Exception) {
        throw TextProviderException("$service translation request failed", retryable = true, cause = error)
    }

    private fun requireKey(service: String, apiKey: String) {
        if (apiKey.isBlank()) {
            throw TextProviderException("$service API key is not set", retryable = false)
        }
    }
}

internal fun googleLanguage(language: String): String {
    val tag = language.replace('_', '-').lowercase(Locale.ROOT)
    return when (tag) {
        "zh", "zh-cn", "zh-hans" -> "zh-CN"
        "zh-tw", "zh-hk", "zh-hant" -> "zh-TW"
        "iw" -> "he"
        "in" -> "id"
        "fil" -> "tl"
        else -> tag.substringBefore('-')
    }
}

internal fun deepLLanguage(language: String): String {
    val tag = language.replace('_', '-').lowercase(Locale.ROOT)
    return when (tag) {
        "en", "en-us" -> "EN-US"
        "en-gb" -> "EN-GB"
        "pt", "pt-pt" -> "PT-PT"
        "pt-br" -> "PT-BR"
        "zh", "zh-cn", "zh-hans" -> "ZH-HANS"
        "zh-tw", "zh-hk", "zh-hant" -> "ZH-HANT"
        "no", "nn" -> "NB"
        "iw" -> "HE"
        "in" -> "ID"
        else -> tag.substringBefore('-').uppercase(Locale.ROOT)
    }
}

internal fun yandexLanguage(language: String): String {
    val tag = language.replace('_', '-').lowercase(Locale.ROOT)
    return when (tag) {
        "iw" -> "he"
        "in" -> "id"
        "fil" -> "tl"
        "nb", "nn" -> "no"
        else -> tag.substringBefore('-')
    }
}

/** Splits at a late newline or space so Google's per-request limit is not hit mid-word. */
internal fun chunkText(text: String, limit: Int = 4_000): List<Pair<String, String>> {
    if (text.length <= limit) return listOf(text to "")
    val chunks = mutableListOf<Pair<String, String>>()
    var rest = text
    while (rest.length > limit) {
        val window = rest.substring(0, limit)
        val split = maxOf(window.lastIndexOf('\n'), window.lastIndexOf(' '))
        if (split <= 0) {
            chunks += window to ""
            rest = rest.substring(limit)
        } else {
            chunks += rest.substring(0, split) to rest[split].toString()
            rest = rest.substring(split + 1)
        }
    }
    if (rest.isNotEmpty()) chunks += rest to ""
    return chunks
}

/** Keeps each DeepL/Yandex request below their per-request character limits. */
internal fun subBatches(texts: List<TextToolText>, limit: Int = 9_000): List<List<TextToolText>> {
    val batches = mutableListOf<List<TextToolText>>()
    var current = mutableListOf<TextToolText>()
    var length = 0
    for (text in texts) {
        if (current.isNotEmpty() && length + text.text.length > limit) {
            batches += current
            current = mutableListOf()
            length = 0
        }
        current += text
        length += text.text.length
    }
    if (current.isNotEmpty()) batches += current
    return batches
}
