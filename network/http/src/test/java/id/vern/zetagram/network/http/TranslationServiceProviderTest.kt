package id.vern.zetagram.network.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.common.TextToolsProviderConfig
import id.vern.zetagram.core.models.TextToolText

class TranslationServiceProviderTest {
    @Test
    fun googleParsesSegmentsAndSendsTargetLanguageWithoutKey() = runBlocking {
        var request: HttpRequestData? = null
        val client = mockClient {
            request = it
            jsonResponse("""[[["Halo dunia","Hello world",null,null,3],[" Apa kabar?"," How are you?",null,null,3]],null,"en"]""")
        }
        val result = TranslationServiceProvider(client).translate(
            listOf(TextToolText("Hello world. How are you?")),
            "id",
            TextToolsProviderConfig(provider = "google"),
        )
        assertEquals(listOf(TextToolText("Halo dunia Apa kabar?")), result)
        assertEquals("translate.googleapis.com", request?.url?.host)
        val form = (request?.body as? FormDataContent)?.formData
        assertEquals("id", form?.get("tl"))
        assertEquals("gtx", form?.get("client"))
        assertEquals("Hello world. How are you?", form?.get("q"))
    }

    @Test
    fun deepLFreeKeyUsesFreeHostAndRegionalTarget() = runBlocking {
        var request: HttpRequestData? = null
        val client = mockClient {
            request = it
            jsonResponse("""{"translations":[{"detected_source_language":"DE","text":"Hello"}]}""")
        }
        val result = TranslationServiceProvider(client).translate(
            listOf(TextToolText("Hallo")),
            "en",
            TextToolsProviderConfig(provider = "deepl", apiKey = "user-key:fx"),
        )
        assertEquals(listOf(TextToolText("Hello")), result)
        assertEquals("api-free.deepl.com", request?.url?.host)
        assertEquals("DeepL-Auth-Key user-key:fx", request?.headers?.get(HttpHeaders.Authorization))
        assertTrue((request?.body as? TextContent)?.text.orEmpty().contains("\"target_lang\":\"EN-US\""))
    }

    @Test
    fun yandexSendsApiKeyHeaderAndBatch() = runBlocking {
        var request: HttpRequestData? = null
        val client = mockClient {
            request = it
            jsonResponse("""{"translations":[{"text":"Hello"},{"text":"World"}]}""")
        }
        val result = TranslationServiceProvider(client).translate(
            listOf(TextToolText("Привет"), TextToolText("Мир")),
            "en",
            TextToolsProviderConfig(provider = "yandex", apiKey = "user-key"),
        )
        assertEquals(listOf(TextToolText("Hello"), TextToolText("World")), result)
        assertEquals("translate.api.cloud.yandex.net", request?.url?.host)
        assertEquals("Api-Key user-key", request?.headers?.get(HttpHeaders.Authorization))
        val body = (request?.body as? TextContent)?.text.orEmpty()
        assertTrue(body.contains("\"targetLanguageCode\":\"en\""))
        assertTrue(!body.contains("folderId"))
    }

    @Test
    fun missingKeyFailsBeforeNetworkAndNamesService() = runBlocking {
        var calls = 0
        val client = mockClient {
            calls++
            jsonResponse("{}")
        }
        val error = runCatching {
            TranslationServiceProvider(client).translate(
                listOf(TextToolText("Hallo")),
                "en",
                TextToolsProviderConfig(provider = "deepl"),
            )
        }.exceptionOrNull()
        assertTrue(error is TextProviderException)
        assertTrue(error?.message?.contains("DeepL API key") == true)
        assertEquals(0, calls)
    }

    @Test
    fun httpFailureNamesServiceAndStatusWithoutKey() = runBlocking {
        val client = mockClient {
            respond("forbidden", HttpStatusCode.Forbidden, headersOf(HttpHeaders.ContentType, ContentType.Text.Plain.toString()))
        }
        val error = runCatching {
            TranslationServiceProvider(client).translate(
                listOf(TextToolText("Hallo")),
                "en",
                TextToolsProviderConfig(provider = "yandex", apiKey = "secret-key"),
            )
        }.exceptionOrNull()
        assertTrue(error?.message?.contains("Yandex translation request failed (403)") == true)
        assertTrue(error?.message?.contains("secret-key") == false)
    }

    @Test
    fun languageMappingAndChunking() {
        assertEquals("zh-CN", googleLanguage("zh"))
        assertEquals("pt", googleLanguage("pt-BR"))
        assertEquals("EN-GB", deepLLanguage("en-GB"))
        assertEquals("ZH-HANT", deepLLanguage("zh-TW"))
        assertEquals("he", yandexLanguage("iw"))
        val text = "word ".repeat(1_500).trim()
        val chunks = chunkText(text, limit = 100)
        assertTrue(chunks.all { it.first.length <= 100 })
        assertEquals(text, chunks.joinToString("") { it.first + it.second })
    }

    @Test
    fun providerConfigSemantics() {
        assertTrue(TextToolsProviderConfig(provider = "google").isConfigured)
        assertTrue(TextToolsProviderConfig(provider = "google").isExternalTranslation)
        assertTrue(!TextToolsProviderConfig(provider = "deepl").isConfigured)
        assertTrue(TextToolsProviderConfig(provider = "deepl", apiKey = "k").isConfigured)
        assertTrue(!TextToolsProviderConfig(provider = "yandex").isConfigured)
        assertTrue(!TextToolsProviderConfig(provider = "unknown").isConfigured)
    }

    private fun mockClient(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): HttpClient =
        HttpClient(MockEngine { request -> handler(request) }) {
            expectSuccess = false
            install(ContentNegotiation) { json() }
        }

    private fun MockRequestHandleScope.jsonResponse(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
}
