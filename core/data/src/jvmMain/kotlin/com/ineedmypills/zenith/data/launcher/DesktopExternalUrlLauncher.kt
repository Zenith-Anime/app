package com.ineedmypills.zenith.data.launcher

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.service.ExternalUrlLauncher
import java.awt.Desktop
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException

public class DesktopExternalUrlLauncher : ExternalUrlLauncher {
    override fun openUrl(url: String) {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            try {
                Desktop.getDesktop().browse(URI(url))
            } catch (e: IOException) {
                Logger.withTag("ExternalUrlLauncher").e(e) { "Failed to browse external url: $url" }
            } catch (e: URISyntaxException) {
                Logger.withTag("ExternalUrlLauncher").e(e) { "Failed to browse external url: $url" }
            } catch (e: UnsupportedOperationException) {
                Logger.withTag("ExternalUrlLauncher").e(e) { "Failed to browse external url: $url" }
            } catch (e: SecurityException) {
                Logger.withTag("ExternalUrlLauncher").e(e) { "Failed to browse external url: $url" }
            }
        }
    }
}
