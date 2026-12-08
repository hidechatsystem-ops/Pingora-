package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

@Serializable
data class SupabaseAuthUser(
    val id: String,
    val email: String? = null
)

@Serializable
data class SupabaseAuthResponse(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long = 3600L,
    val user: SupabaseAuthUser? = null,
    val msg: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
    val error: String? = null
)

class SupabaseException(message: String, val code: Int = 0) : Exception(message)

class SupabaseClient(private val sessionManager: SessionManager) {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    // Dedicated authenticated OkHttpClient for private Supabase Storage downloads (Coil, Media, Docs)
    val mediaHttpClient: OkHttpClient = httpClient.newBuilder()
        .addInterceptor(Interceptor { chain ->
            val original = chain.request()
            val url = original.url.toString()
            if (SupabaseConfig.isConfigured && url.startsWith(SupabaseConfig.supabaseUrl)) {
                val token = runBlocking { sessionManager.currentSession()?.accessToken }
                val builder = original.newBuilder()
                    .header("apikey", SupabaseConfig.supabaseAnonKey)
                if (!token.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $token")
                }
                chain.proceed(builder.build())
            } else {
                chain.proceed(original)
            }
        })
        .build()

    private val refreshMutex = Mutex()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun requireConfigured() {
        if (!SupabaseConfig.isConfigured) {
            throw SupabaseException("Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets.")
        }
    }

    suspend fun currentAuthHeaders(): Map<String, String> {
        val token = runCatching { ensureValidToken().accessToken }.getOrNull().orEmpty()
        return buildMap {
            if (SupabaseConfig.isConfigured) {
                put("apikey", SupabaseConfig.supabaseAnonKey)
            }
            if (token.isNotBlank()) {
                put("Authorization", "Bearer $token")
            }
        }
    }

    suspend fun signUp(
        email: String,
        password: String,
        displayName: String,
        userCode: String
    ): AuthSession = withContext(Dispatchers.IO) {
        requireConfigured()
        val bodyJson = """
            {
              "email": ${jsonString(email)},
              "password": ${jsonString(password)},
              "data": {
                "display_name": ${jsonString(displayName)},
                "user_code": ${jsonString(userCode)}
              }
            }
        """.trimIndent()

        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/auth/v1/signup")
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        val responseBody = executeRaw(request)
        val parsed = json.decodeFromString<SupabaseAuthResponse>(responseBody)
        val accessToken = parsed.accessToken
        val user = parsed.user
        if (accessToken.isNullOrBlank() || user == null) {
            throw SupabaseException("Account created! Please confirm your email in Supabase if email confirmation is enabled, then sign in.")
        }
        val session = AuthSession(
            accessToken = accessToken,
            refreshToken = parsed.refreshToken.orEmpty(),
            userId = user.id,
            email = user.email ?: email,
            expiresAtMs = System.currentTimeMillis() + (parsed.expiresIn * 1000L)
        )
        sessionManager.saveSession(session)
        session
    }

    suspend fun signIn(email: String, password: String): AuthSession = withContext(Dispatchers.IO) {
        requireConfigured()
        val bodyJson = """
            {
              "email": ${jsonString(email)},
              "password": ${jsonString(password)}
            }
        """.trimIndent()

        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/auth/v1/token?grant_type=password")
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        val responseBody = executeRaw(request)
        val parsed = json.decodeFromString<SupabaseAuthResponse>(responseBody)
        val accessToken = parsed.accessToken ?: throw SupabaseException("Invalid login response.")
        val user = parsed.user ?: throw SupabaseException("Missing user in login response.")
        val session = AuthSession(
            accessToken = accessToken,
            refreshToken = parsed.refreshToken.orEmpty(),
            userId = user.id,
            email = user.email ?: email,
            expiresAtMs = System.currentTimeMillis() + (parsed.expiresIn * 1000L)
        )
        sessionManager.saveSession(session)
        session
    }

    suspend fun signInWithGoogleIdToken(idToken: String): AuthSession = withContext(Dispatchers.IO) {
        requireConfigured()
        val bodyJson = """
            {
              "provider": "google",
              "id_token": ${jsonString(idToken)}
            }
        """.trimIndent()

        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/auth/v1/token?grant_type=id_token")
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        val responseBody = executeRaw(request)
        val parsed = json.decodeFromString<SupabaseAuthResponse>(responseBody)
        val accessToken = parsed.accessToken ?: throw SupabaseException("Google sign-in failed: missing access token.")
        val user = parsed.user ?: throw SupabaseException("Google sign-in failed: missing user.")
        val session = AuthSession(
            accessToken = accessToken,
            refreshToken = parsed.refreshToken.orEmpty(),
            userId = user.id,
            email = user.email ?: "",
            expiresAtMs = System.currentTimeMillis() + (parsed.expiresIn * 1000L)
        )
        sessionManager.saveSession(session)
        session
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val token = sessionManager.currentSession()?.accessToken
        if (SupabaseConfig.isConfigured && !token.isNullOrBlank()) {
            runCatching {
                val request = Request.Builder()
                    .url("${SupabaseConfig.supabaseUrl}/auth/v1/logout")
                    .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
                    .addHeader("Authorization", "Bearer $token")
                    .post("{}".toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(request).execute().close()
            }
        }
        sessionManager.clearSession()
    }

    suspend fun ensureValidToken(): AuthSession {
        requireConfigured()
        val current = sessionManager.currentSession()
            ?: throw SupabaseException("Not authenticated", 401)
        if (System.currentTimeMillis() + 60_000L < current.expiresAtMs || current.refreshToken.isBlank()) {
            return current
        }
        return refreshSession(current)
    }

    private suspend fun refreshSession(current: AuthSession): AuthSession = refreshMutex.withLock {
        val latest = sessionManager.currentSession() ?: throw SupabaseException("Not authenticated", 401)
        if (System.currentTimeMillis() + 60_000L < latest.expiresAtMs) {
            return latest
        }
        if (latest.refreshToken.isBlank()) {
            return latest
        }
        return withContext(Dispatchers.IO) {
            val bodyJson = """{"refresh_token": ${jsonString(latest.refreshToken)}}"""
            val request = Request.Builder()
                .url("${SupabaseConfig.supabaseUrl}/auth/v1/token?grant_type=refresh_token")
                .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toRequestBody(jsonMediaType))
                .build()

            val response = httpClient.newCall(request).execute()
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                sessionManager.clearSession()
                throw SupabaseException("Session expired. Please sign in again.", response.code)
            }
            val parsed = json.decodeFromString<SupabaseAuthResponse>(bodyStr)
            val newSession = AuthSession(
                accessToken = parsed.accessToken ?: latest.accessToken,
                refreshToken = parsed.refreshToken ?: latest.refreshToken,
                userId = parsed.user?.id ?: latest.userId,
                email = parsed.user?.email ?: latest.email,
                expiresAtMs = System.currentTimeMillis() + (parsed.expiresIn * 1000L)
            )
            sessionManager.saveSession(newSession)
            newSession
        }
    }

    suspend fun restGet(table: String, query: String = ""): String = executeAuthed { token ->
        val url = if (query.isBlank()) {
            "${SupabaseConfig.supabaseUrl}/rest/v1/$table"
        } else {
            "${SupabaseConfig.supabaseUrl}/rest/v1/$table?$query"
        }
        Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .get()
            .build()
    }

    suspend fun restPost(
        table: String,
        bodyJson: String,
        upsert: Boolean = false,
        onConflict: String? = null
    ): String = executeAuthed { token ->
        val url = if (upsert && !onConflict.isNullOrBlank()) {
            "${SupabaseConfig.supabaseUrl}/rest/v1/$table?on_conflict=${encode(onConflict)}"
        } else {
            "${SupabaseConfig.supabaseUrl}/rest/v1/$table"
        }
        val prefer = if (upsert) {
            "resolution=merge-duplicates,return=representation"
        } else {
            "return=representation"
        }
        Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", prefer)
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()
    }

    suspend fun restPatch(table: String, query: String, bodyJson: String): String = executeAuthed { token ->
        Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/rest/v1/$table?$query")
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .patch(bodyJson.toRequestBody(jsonMediaType))
            .build()
    }

    suspend fun restDelete(table: String, query: String): String = executeAuthed { token ->
        Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/rest/v1/$table?$query")
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Prefer", "return=representation")
            .delete()
            .build()
    }

    suspend fun rpc(functionName: String, bodyJson: String = "{}"): String = executeAuthed { token ->
        Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/rest/v1/rpc/$functionName")
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()
    }

    suspend fun invokeEdgeFunction(functionName: String, bodyJson: String = "{}"): String = executeAuthed { token ->
        Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/functions/v1/$functionName")
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()
    }

    suspend fun uploadStorageObject(
        bucket: String,
        objectPath: String,
        bytes: ByteArray,
        mimeType: String
    ): String = withContext(Dispatchers.IO) {
        val session = ensureValidToken()
        val cleanPath = objectPath.trimStart('/')
        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/storage/v1/object/$bucket/$cleanPath")
            .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .addHeader("x-upsert", "true")
            .addHeader("Content-Type", mimeType)
            .post(bytes.toRequestBody(mimeType.toMediaType()))
            .build()

        executeRaw(request)
        // Return authenticated private bucket path protected by storage.objects RLS
        "${SupabaseConfig.supabaseUrl}/storage/v1/object/authenticated/$bucket/$cleanPath"
    }

    private suspend fun executeAuthed(buildRequest: (String) -> Request): String = withContext(Dispatchers.IO) {
        val session = ensureValidToken()
        val response = httpClient.newCall(buildRequest(session.accessToken)).execute()
        val body = response.body?.string().orEmpty()
        if (response.code == 401 && session.refreshToken.isNotBlank()) {
            response.close()
            val refreshed = refreshSession(session)
            val retryResp = httpClient.newCall(buildRequest(refreshed.accessToken)).execute()
            val retryBody = retryResp.body?.string().orEmpty()
            if (!retryResp.isSuccessful) {
                throw SupabaseException(extractErrorMessage(retryBody, retryResp.code), retryResp.code)
            }
            return@withContext retryBody
        }
        if (!response.isSuccessful) {
            throw SupabaseException(extractErrorMessage(body, response.code), response.code)
        }
        body
    }

    private fun executeRaw(request: Request): String {
        val response = httpClient.newCall(request).execute()
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw SupabaseException(extractErrorMessage(body, response.code), response.code)
        }
        return body
    }

    private fun extractErrorMessage(body: String, code: Int): String {
        if (body.isBlank()) return "Request failed ($code)"
        return runCatching {
            val obj: JsonObject = json.parseToJsonElement(body).jsonObject
            obj["message"]?.jsonPrimitive?.content
                ?: obj["error_description"]?.jsonPrimitive?.content
                ?: obj["msg"]?.jsonPrimitive?.content
                ?: obj["error"]?.jsonPrimitive?.content
                ?: obj["hint"]?.jsonPrimitive?.content
                ?: "Request failed ($code)"
        }.getOrElse { "Request failed ($code)" }
    }

    fun jsonString(value: String): String = json.encodeToString(kotlinx.serialization.serializer(), value)

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
