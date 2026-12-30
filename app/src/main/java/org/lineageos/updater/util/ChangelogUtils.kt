/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-FileCopyrightText: 2026 Michikoextv2
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.updater.util

import android.content.Context
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.lineageos.updater.R
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Resolves the changelog URL for [device] from the OTA repository.
 *
 * Changelogs are stored as <device>-YYYY-MM-DD.txt, so the newest dated changelog
 * for the device is looked up from the repository listing. Falls back to the
 * undated changelog if the listing can't be fetched.
 */
object ChangelogUtils {
    private val client = OkHttpClient.Builder()
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    fun getChangelogUrl(context: Context, device: String): String {
        val baseUrl = context.getString(R.string.changelog_base_url)
        require(baseUrl.startsWith("https://")) { "Changelog URL must use HTTPS: $baseUrl" }
        val base = baseUrl.trimEnd('/')
        val fallback = "$base/$device"

        if (device.isBlank()) return fallback

        val names = runCatching { fetchChangelogNames(context) }.getOrNull() ?: return fallback
        val datedPattern = Regex("^${Regex.escape(device)}-\\d{4}-\\d{2}-\\d{2}\\.txt$")
        val fileName = names.filter(datedPattern::matches).maxOrNull()
            ?: listOf("$device.txt", device).firstOrNull { it in names }
            ?: return fallback

        return "$base/$fileName"
    }

    private fun fetchChangelogNames(context: Context): List<String> {
        val indexUrl = context.getString(R.string.changelog_index_url)
        require(indexUrl.startsWith("https://")) { "Changelog index URL must use HTTPS: $indexUrl" }
        val request = Request.Builder().url(indexUrl).build()
        val body = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unexpected HTTP status: ${response.code}")
            }
            response.body?.string() ?: throw IOException("Empty response body")
        }
        return json.parseToJsonElement(body).jsonArray.mapNotNull {
            it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
        }
    }
}
