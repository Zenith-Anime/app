package com.ineedmypills.zenith.data

/**
 * Loads and renders the modern, branded HTML response page for the local desktop loopback server.
 * Uses the standalone template file from resources (oauth/oauth_redirect.html).
 */
internal fun generateOAuthFeedbackHtml(
    success: Boolean,
    errorMessage: String? = null,
): String {
    val template =
        JvmGoogleOAuthServer::class.java
            .getResourceAsStream("/oauth/oauth_redirect.html")
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: return fallbackHtml(success, errorMessage)

    val view = buildFeedbackView(success, errorMessage)
    return template
        .replace("{{PAGE_TITLE}}", view.title)
        .replace("{{TITLE}}", view.title)
        .replace("{{BADGE_CLASS}}", view.badgeClass)
        .replace("{{BADGE_TEXT}}", view.badgeText)
        .replace("{{DESCRIPTION}}", view.description)
        .replace("{{BUTTON_TEXT}}", view.buttonText)
        .replace("{{BUTTON_CLASS}}", view.buttonClass)
        .replace("{{RECT_FILL}}", view.rectFill)
        .replace("{{BOLT_COLOR}}", view.boltColor)
}

private data class OAuthFeedbackView(
    val title: String,
    val badgeClass: String,
    val badgeText: String,
    val description: String,
    val buttonText: String,
    val buttonClass: String,
    val rectFill: String,
    val boltColor: String,
)

private fun buildFeedbackView(
    success: Boolean,
    errorMessage: String?,
): OAuthFeedbackView =
    if (success) {
        OAuthFeedbackView(
            title = "Вход выполнен успешно",
            badgeClass = "badge-success",
            badgeText = "Google Drive подключен",
            description = "Ваш аккаунт успешно синхронизирован с Zenith. Теперь закладки и история будут обновляться автоматически.",
            buttonText = "Закрыть вкладку",
            buttonClass = "btn-primary",
            rectFill = "#080808",
            boltColor = "#72FF30",
        )
    } else {
        OAuthFeedbackView(
            title = "Ошибка авторизации",
            badgeClass = "badge-error",
            badgeText = "Требуется действие",
            description = errorMessage
                ?: "Не удалось подтвердить вход в Google. Закройте эту вкладку и повторите попытку в приложении.",
            buttonText = "Закрыть окно",
            buttonClass = "btn-secondary",
            rectFill = "#141414",
            boltColor = "#FF5252",
        )
    }

private fun fallbackHtml(
    success: Boolean,
    errorMessage: String?,
): String {
    val title = if (success) "Zenith: Вход выполнен успешно!" else "Zenith: Ошибка авторизации"
    val desc =
        errorMessage
            ?: if (success) {
                "Вы можете закрыть эту вкладку (Ctrl+W) и вернуться в приложение."
            } else {
                "Повторите попытку в приложении."
            }
    return "<!DOCTYPE html><html><body style='background:#080808;color:#fff;text-align:center;padding:50px;font-family:sans-serif;'><h2>$title</h2><p>$desc</p></body></html>"
}
