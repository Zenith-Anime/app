package com.ineedmypills.zenith.data.launcher

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.service.ExternalUrlLauncher

public class AndroidExternalUrlLauncher(private val context: Context,) : ExternalUrlLauncher {
    override fun openUrl(url: String) {
        try {
            val intent =
                Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Logger.withTag("ExternalUrlLauncher").e(e) { "Failed to open external url: $url" }
        } catch (e: SecurityException) {
            Logger.withTag("ExternalUrlLauncher").e(e) { "Failed to open external url: $url" }
        } catch (e: IllegalArgumentException) {
            Logger.withTag("ExternalUrlLauncher").e(e) { "Failed to open external url: $url" }
        }
    }
}
