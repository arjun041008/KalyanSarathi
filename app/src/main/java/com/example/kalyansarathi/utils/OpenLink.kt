/** Opens https links in the browser and tel: links in the dialer; never throws. */
package com.example.kalyansarathi.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens an official link in the browser. Only https links from the corpus are ever passed in. Returns false on failure. */
fun openLink(context: Context, url: String): Boolean {
    if (!url.startsWith("https://")) return false
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/** Opens the dialer (no permission needed; the user presses call). Returns false if there is no dialer. */
fun openDialer(context: Context, telUri: String): Boolean {
    if (!telUri.startsWith("tel:")) return false
    return try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse(telUri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
