package uk.shigure.zcode

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

object ChromeTabs {
    private const val CHROME_PACKAGE = "com.android.chrome"

    fun open(context: Context, url: String) {
        val uri = Uri.parse(url)
        val customTabs = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setUrlBarHidingEnabled(true)
            .build()
        customTabs.intent.setPackage(CHROME_PACKAGE)
        customTabs.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            customTabs.launchUrl(context, uri)
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, uri)
                        .setPackage(CHROME_PACKAGE)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.onFailure {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
    }
}
