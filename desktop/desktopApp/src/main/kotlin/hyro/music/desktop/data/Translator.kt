package hyro.music.desktop.data

import com.sun.jna.platform.win32.Crypt32Util
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Someone who translates, reached with the user's own key. [models] start with the suggested one. */
class TranslationService(val name: String, val url: String, val keyPage: String, val models: List<String> = emptyList())

/** The same services as in the Android app. All but DeepL are asked in the way OpenAI introduced. */
val TranslationServices = listOf(
    TranslationService(
        "OpenRouter", "https://openrouter.ai/api/v1/chat/completions", "https://openrouter.ai/keys",
        listOf("google/gemini-2.5-flash-lite", "google/gemini-2.5-flash", "openai/gpt-4o-mini"),
    ),
    TranslationService("DeepL", "https://api.deepl.com/v2/translate", "https://www.deepl.com/pro-api"),
    TranslationService(
        "Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", "https://aistudio.google.com/apikey",
        listOf("gemini-2.5-flash-lite", "gemini-2.5-flash", "gemini-2.5-pro"),
    ),
    TranslationService(
        "Groq", "https://api.groq.com/openai/v1/chat/completions", "https://console.groq.com/keys",
        listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "openai/gpt-oss-120b"),
    ),
    TranslationService("OpenAI", "https://api.openai.com/v1/chat/completions", "https://platform.openai.com/api-keys", listOf("gpt-4o-mini", "gpt-4o")),
    TranslationService(
        "Claude", "https://api.anthropic.com/v1/chat/completions", "https://platform.claude.com/keys/api-keys",
        listOf("claude-haiku-5-5", "claude-sonnet-5-5", "claude-opus-5-5"),
    ),
    TranslationService(
        "Mistral", "https://api.mistral.ai/v1/chat/completions", "https://console.mistral.ai/api-keys",
        listOf("mistral-large-latest", "mistral-medium-latest", "mistral-small-latest"),
    ),
    TranslationService("xAI", "https://api.x.ai/v1/chat/completions", "https://console.x.ai", listOf("grok-4-1-fast")),
    TranslationService("Perplexity", "https://api.perplexity.ai/chat/completions", "https://www.perplexity.ai/settings/api", listOf("sonar", "sonar-pro")),
    TranslationService(
        "Nvidia", "https://integrate.api.nvidia.com/v1/chat/completions", "https://build.nvidia.com",
        listOf("meta/llama-3.1-70b-instruct", "meta/llama-3.1-405b-instruct", "meta/llama-3.1-8b-instruct"),
    ),
    TranslationService("Puter", "https://api.puter.com/puterai/openai/v1/chat/completions", "https://puter.com/dashboard", listOf("gpt-4o-mini")),
    TranslationService("Custom", "", ""),
)

enum class TranslateMode(val label: String) { MEANING("Meaning"), SOUND("Sound") }

/** What can go wrong, in words for the user. Never contains the key. */
class TranslationProblem(message: String) : Exception(message)

/** Sends all [lines] in one request and returns exactly as many. */
suspend fun translate(
    lines: List<String>, language: String, mode: TranslateMode, service: TranslationService, key: String, model: String, address: String = service.url,
): Result<List<String>> = runInterruptible(Dispatchers.IO) {
    try {
        val deepL = service.name == "DeepL"
        // Keys for DeepL's free plan end like this and only work at its other address.
        val url = if (deepL && key.endsWith(":fx")) address.replace("//api.deepl", "//api-free.deepl") else address
        val body = if (deepL) deepLBody(lines, language) else chatBody(lines, language, mode, model)
        val answer = send(url, if (deepL) "DeepL-Auth-Key $key" else "Bearer $key", body, service.name)
        Result.success(if (deepL) readDeepL(answer, lines.size) else readChat(answer, lines.size))
    } catch (e: TranslationProblem) {
        Result.failure(e)
    } catch (e: IOException) {
        Result.failure(TranslationProblem("Couldn't reach ${service.name}. Check your connection."))
    }
}

/** A key must not travel unprotected, except to a program on this PC. */
internal fun safeAddress(address: String): Boolean {
    val uri = runCatching { URI(address.trim()) }.getOrNull() ?: return false
    if (uri.host.isNullOrEmpty()) return false
    return uri.scheme == "https" || (uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1", "[::1]"))
}

private fun send(url: String, authorization: String, body: JsonObject, name: String): String {
    if (!safeAddress(url)) throw TranslationProblem("The address has to start with https://")
    val connection = URI(url.trim()).toURL().openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 120_000
        // Following a redirect could hand the key to someone else.
        connection.instanceFollowRedirects = false
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        if (authorization.substringAfter(' ').isNotEmpty()) connection.setRequestProperty("Authorization", authorization)
        connection.outputStream.use { it.write(body.toString().encodeToByteArray()) }
        val code = connection.responseCode
        if (code == 200) return connection.inputStream.use { it.readBytes().decodeToString() }
        throw TranslationProblem(
            when (code) {
                401, 403 -> "$name didn't accept the key."
                402, 456 -> "Your $name plan has no credit left."
                404 -> "$name doesn't know this model or address."
                429 -> "$name is busy or your limit is reached. Try again later."
                in 500..599 -> "$name has a problem right now. Try again later."
                else -> "$name couldn't translate this (error $code)."
            },
        )
    } finally {
        connection.disconnect()
    }
}

private fun deepLBody(lines: List<String>, language: String) = buildJsonObject {
    putJsonArray("text") { lines.forEach { add(it) } }
    put(
        "target_lang",
        when (language.lowercase()) {
            "en" -> "EN-US"
            "en-gb" -> "EN-GB"
            "pt" -> "PT-BR"
            "pt-pt" -> "PT-PT"
            "no" -> "NB"
            "iw" -> "HE"
            else -> language.substringBefore('-').uppercase()
        },
    )
    put("preserve_formatting", true)
}

/** The Android app's instructions, word for word. */
private fun chatBody(lines: List<String>, language: String, mode: TranslateMode, model: String): JsonObject {
    val n = lines.size
    val text = lines.joinToString("\n")
    val name = Languages.firstOrNull { it.first == language }?.second ?: language
    val system = """You are a precise lyrics translation assistant. Your output must ALWAYS be a valid JSON array of strings.

CRITICAL RULES:
1. Output ONLY a JSON array: ["line1", "line2", "line3"]
2. NO explanations, NO questions, NO additional text
3. Each input line maps to exactly one output line
4. Preserve empty lines as empty strings ""
5. Return EXACTLY $n items in the array
6. If uncertain, provide best approximation but maintain line count"""
    val user = if (mode == TranslateMode.SOUND) """Transcribe/transliterate the following $n lines phonetically into $name script.

CRITICAL REQUIREMENTS:
- Convert the SOUND/PRONUNCIATION of the original text into $name script
- DO NOT translate the meaning - only represent how the original words SOUND
- Use the native script of $name
- Preserve the original pronunciation as closely as possible
- Keep punctuation and formatting

Input ($n lines):
$text

Output MUST be a JSON array with EXACTLY $n strings.""" else """Translate the following $n lines to $name.

IMPORTANT:
- Provide natural, accurate translation
- Maintain poetic flow and meaning
- Keep punctuation appropriate for target language
- Preserve line-by-line structure exactly

Input ($n lines):
$text

Output MUST be a JSON array with EXACTLY $n strings."""
    return buildJsonObject {
        if (model.isNotBlank()) put("model", model)
        putJsonArray("messages") {
            addJsonObject { put("role", "system"); put("content", system) }
            addJsonObject { put("role", "user"); put("content", user) }
        }
        // No temperature, because newer Claude models refuse it.
        put("max_tokens", (n * 100).coerceAtLeast(4000))
    }
}

private const val Incomplete = "The translation came back incomplete. Try again."

private fun readDeepL(answer: String, expected: Int): List<String> = runCatching {
    Json.parseToJsonElement(answer).jsonObject["translations"]!!.jsonArray.map { it.jsonObject["text"]!!.jsonPrimitive.content }
}.getOrNull()?.takeIf { it.size == expected } ?: throw TranslationProblem(Incomplete)

internal fun readChat(answer: String, expected: Int): List<String> {
    val lines = runCatching {
        val message = Json.parseToJsonElement(answer).jsonObject["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject
        val content = message["content"]!!.jsonPrimitive.content
        // Some models wrap the list in a code block or put a sentence around it.
        val list = content.substring(content.indexOf('['), content.lastIndexOf(']') + 1)
        (Json.parseToJsonElement(list) as JsonArray).map { (it as JsonPrimitive).contentOrNull.orEmpty().trim() }
    }.getOrNull()
    // One line too few would put every later translation under the wrong line.
    if (lines == null || lines.size != expected) throw TranslationProblem(Incomplete)
    return lines
}

/** The user's keys, in a file only this Windows user on this PC can decrypt. */
class KeyStore(private val file: File) {
    private val format = MapSerializer(String.serializer(), String.serializer())
    private var keys: Map<String, String> =
        if (!file.exists()) emptyMap()
        else runCatching { Json.decodeFromString(format, Crypt32Util.cryptUnprotectData(file.readBytes()).decodeToString()) }.getOrDefault(emptyMap())

    fun get(service: String): String? = keys[service]

    /** Null removes the key. Returns false when it couldn't be encrypted and saved, and then nothing changes. */
    fun set(service: String, key: String?): Boolean = runCatching {
        val next = if (key.isNullOrBlank()) keys - service else keys + (service to key.trim())
        if (next.isEmpty()) {
            Files.deleteIfExists(file.toPath())
        } else {
            file.parentFile.mkdirs()
            val temp = File(file.path + ".tmp")
            temp.writeBytes(Crypt32Util.cryptProtectData(Json.encodeToString(format, next).encodeToByteArray()))
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        keys = next
    }.isSuccess
}

/** Finished translations, so a song is only paid for once. The oldest make room after [limit] songs. */
class TranslationCache(private val dir: File, private val limit: Int = 500) {
    private val format = ListSerializer(String.serializer())

    fun name(lines: List<String>, language: String, mode: TranslateMode): String =
        MessageDigest.getInstance("SHA-256").digest((listOf(language, mode.name) + lines).joinToString("\n").encodeToByteArray())
            .take(16).joinToString("") { "%02x".format(it) }

    fun read(name: String): List<String>? = runCatching { Json.decodeFromString(format, File(dir, "$name.json").readText()) }.getOrNull()

    fun write(name: String, lines: List<String>) {
        runCatching {
            dir.mkdirs()
            File(dir, "$name.json").writeText(Json.encodeToString(format, lines))
            dir.listFiles()?.takeIf { it.size > limit }?.sortedBy { it.lastModified() }?.dropLast(limit)?.forEach { it.delete() }
        }
    }
}
