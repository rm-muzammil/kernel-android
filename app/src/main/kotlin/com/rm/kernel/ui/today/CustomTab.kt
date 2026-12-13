package com.rm.kernel.ui.today

import android.app.Activity
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Opens [url] in a Chrome Custom Tab. Chrome is asked for first; if it is
 * not installed, any browser that supports Custom Tabs (or a plain browser)
 * is used. The URL is built by buildOpenUrl, which only allows https on the
 * app's own host. The app's sign-in token is never put in the address: the
 * page uses whatever session the browser has.
 *
 * @return false if no browser could open it.
 */
fun openInCustomTab(activity: Activity, url: String): Boolean {
    val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
    val uri = Uri.parse(url)
    return try {
        tab.intent.setPackage(CHROME_PACKAGE)
        tab.launchUrl(activity, uri)
        true
    } catch (e: ActivityNotFoundException) {
        try {
            tab.intent.setPackage(null)
            tab.launchUrl(activity, uri)
            true
        } catch (e2: ActivityNotFoundException) {
            false
        }
    }
}

private const val CHROME_PACKAGE = "com.android.chrome"
