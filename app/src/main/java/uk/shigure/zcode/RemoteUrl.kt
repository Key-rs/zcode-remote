package uk.shigure.zcode

import android.net.Uri

object RemoteUrl {
    const val DEFAULT = "https://zcode.z.ai/remote/v4?app_version=4.0.0"

    fun resolve(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null

        if (uri.scheme.equals("zcode", ignoreCase = true) && uri.host == "remote") {
            val base = Uri.parse(DEFAULT).buildUpon()
            uri.encodedQuery?.let { base.encodedQuery(it) }
            uri.encodedFragment?.let { base.encodedFragment(it) }
            return base.build().toString()
        }

        if (
            uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("zcode.z.ai", ignoreCase = true) &&
            uri.path?.startsWith("/remote") == true
        ) {
            return uri.toString()
        }

        return null
    }
}
