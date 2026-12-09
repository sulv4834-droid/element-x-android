/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.login.impl.screens.onboarding

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/**
 * TEMA: an account in one step. No phone number, no e-mail, no password to invent:
 * the app creates a random account on the TEMA server and keeps its key on this phone.
 */
object TemaQuickStart {
    const val SERVER_NAME = "77-216-202-188.sslip.io"
    private const val SERVER_URL = "https://$SERVER_NAME"
    private const val PREFS = "tema_account"
    private const val KEY_USERNAME = "username"
    private const val KEY_PASSWORD = "password"
    const val KEY_PENDING_NAME = "pending_display_name"
    const val PREFS_NAME = PREFS

    data class Credentials(val username: String, val password: String)

    class RegistrationClosedException : Exception("Registration is closed on the TEMA server")

    /** The account already created on this phone, if any, so "Start" logs back into it instead of making a new one. */
    fun savedCredentials(context: Context): Credentials? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val username = prefs.getString(KEY_USERNAME, null) ?: return null
        val password = prefs.getString(KEY_PASSWORD, null) ?: return null
        return Credentials(username, password)
    }

    fun rememberName(context: Context, displayName: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PENDING_NAME, displayName).apply()
    }

    /** Creates a new account on the TEMA server and saves it on this phone. */
    suspend fun register(context: Context): Credentials = withContext(Dispatchers.IO) {
        val credentials = Credentials(
            username = "t" + randomString(10, "abcdefghijklmnopqrstuvwxyz0123456789"),
            password = randomString(32, "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"),
        )
        val body = JSONObject()
            .put("username", credentials.username)
            .put("password", credentials.password)
            .put("inhibit_login", true)
        var (code, response) = post(body)
        if (code == 401) {
            // User-interactive auth: Synapse asks for a session with the "dummy" stage when no verification is needed.
            val session = response.optString("session")
            val flows = response.optJSONArray("flows")?.toString().orEmpty()
            if (!flows.contains("m.login.dummy")) throw RegistrationClosedException()
            body.put("auth", JSONObject().put("type", "m.login.dummy").put("session", session))
            val retry = post(body)
            code = retry.first
            response = retry.second
        }
        if (code != 200) {
            if (code == 403) throw RegistrationClosedException()
            error("Registration failed: $code ${response.optString("error")}")
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_USERNAME, credentials.username)
            .putString(KEY_PASSWORD, credentials.password)
            .apply()
        credentials
    }

    private fun post(body: JSONObject): Pair<Int, JSONObject> {
        val connection = URL("$SERVER_URL/_matrix/client/v3/register").openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            code to (runCatching { JSONObject(text) }.getOrNull() ?: JSONObject())
        } finally {
            connection.disconnect()
        }
    }

    private fun randomString(length: Int, alphabet: String): String {
        val random = SecureRandom()
        return buildString(length) { repeat(length) { append(alphabet[random.nextInt(alphabet.length)]) } }
    }
}
