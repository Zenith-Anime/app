package com.ineedmypills.zenith.data.network

/**
 * Lightweight error diagnostic helper for classifying network, HTTP, scraper, and media resolution errors.
 * Provides clear human-readable explanations in Russian for debugging and UI diagnostics.
 */
public object NetworkErrorExplainer {
    private data class ErrorRule(
        val classTokens: List<String> = emptyList(),
        val messageTokens: List<String> = emptyList(),
        val customMatch: ((String, String) -> Boolean)? = null,
        val explanation: String,
    ) {
        fun matches(
            className: String,
            msg: String,
        ): Boolean =
            classTokens.any { className.contains(it) } ||
                messageTokens.any { msg.contains(it, ignoreCase = true) } ||
                (customMatch?.invoke(className, msg) == true)
    }

    private val errorRules =
        listOf(
            ErrorRule(
                classTokens = listOf("UnresolvedAddress", "UnknownHost"),
                messageTokens = listOf("UnresolvedAddress", "UnknownHost", "No address associated with hostname"),
                explanation = "Ошибка DNS (домен недоступен или заблокирован)",
            ),
            ErrorRule(
                classTokens = listOf("SSL", "CertPath", "Certificate"),
                messageTokens = listOf("SSL", "CertPathValidator", "CertificateExpired", "Handshake"),
                explanation = "Ошибка SSL-сертификата (сбой защищенного соединения)",
            ),
            ErrorRule(
                messageTokens = listOf("Connection reset", "SocketException", "Broken pipe", "Software caused connection abort"),
                explanation = "Блокировка провайдером (соединение сброшено)",
            ),
            ErrorRule(
                classTokens = listOf("ConnectException"),
                messageTokens = listOf("Connection refused", "refused", "отказано"),
                explanation = "Сервер недоступен (отказ в подключении)",
            ),
            ErrorRule(
                classTokens = listOf("Timeout"),
                messageTokens = listOf("Timeout", "timed out", "HttpRequestTimeoutException", "SocketTimeoutException"),
                explanation = "Таймаут соединения (сервер не ответил вовремя)",
            ),
            ErrorRule(
                messageTokens = listOf("cloudflare", "challenge", "cf-ray", "1020", "ddos"),
                explanation = "Защита Cloudflare / требование проверки (DDoS challenge)",
            ),
            ErrorRule(
                messageTokens = listOf("401", "403", "Unauthorized", "Forbidden"),
                customMatch = { _, msg ->
                    msg.contains("token", ignoreCase = true) &&
                    msg.contains("invalid", ignoreCase = true)
                },
                explanation = "Ошибка авторизации (недействительный или просроченный API-токен)",
            ),
            ErrorRule(
                messageTokens = listOf("429", "Too Many Requests"),
                explanation = "Превышен лимит запросов (Rate Limit 429)",
            ),
            ErrorRule(
                messageTokens = listOf("404", "410", "Not Found"),
                explanation = "Эндпоинт или видеопоток не найден (404)",
            ),
            ErrorRule(
                messageTokens = listOf("500", "502", "503", "504", "Bad Gateway", "Service Unavailable", "Gateway Timeout"),
                explanation = "Сбой на стороне сервера (HTTP 5xx)",
            ),
            ErrorRule(
                classTokens = listOf("Serialization"),
                messageTokens = listOf("SerializationException", "NoTransformationFound", "JSON", "Field '"),
                explanation = "Некорректный формат ответа (ошибка десериализации JSON)",
            ),
            ErrorRule(
                messageTokens = listOf("cipher", "decrypt", "decode"),
                explanation = "Сбой расшифровки медиа-потока",
            ),
        )

    public fun explain(throwable: Throwable?): String {
        if (throwable == null) return "Неизвестная ошибка"
        val msg = throwable.message.orEmpty()
        val className = throwable::class.simpleName.orEmpty()
        val matched = errorRules.firstOrNull { it.matches(className, msg) }
        if (matched != null) return matched.explanation

        val line = msg
            .lines()
            .firstOrNull { it.isNotBlank() }
            ?.take(60)
            ?.trim()
        return if (!line.isNullOrBlank()) line else "Ошибка сетевого запроса (${className.ifBlank { "Exception" }})"
    }

    public fun explainHttpStatus(
        statusCode: Int,
        statusText: String? = null
    ): String =
        when (statusCode) {
            in 200..299 -> "Успешно (HTTP $statusCode)"
            in 300..399 -> "Перенаправление (HTTP $statusCode)"
            400 -> "Некорректный запрос (HTTP 400 Bad Request)"
            401 -> "Не авторизован (HTTP 401: требуется или устарел API-токен)"
            403 -> "Доступ запрещен (HTTP 403: недействительный токен или блокировка)"
            404 -> "Ресурс не найден (HTTP 404 Not Found)"
            408 -> "Таймаут запроса (HTTP 408 Request Timeout)"
            410 -> "Ресурс удален навсегда (HTTP 410 Gone)"
            429 -> "Превышен лимит запросов (HTTP 429 Too Many Requests)"
            500 -> "Внутренняя ошибка сервера (HTTP 500 Internal Server Error)"
            502 -> "Ошибочный шлюз (HTTP 502 Bad Gateway / Cloudflare)"
            503 -> "Сервис временно недоступен (HTTP 503 Service Unavailable)"
            504 -> "Таймаут шлюза (HTTP 504 Gateway Timeout)"
            else -> "HTTP $statusCode ${statusText.orEmpty()}".trim()
        }

    public fun isAuthError(throwable: Throwable?): Boolean {
        val msg = throwable?.message.orEmpty()
        return msg.contains("401") ||
            msg.contains("403") ||
            msg.contains("Unauthorized", ignoreCase = true) ||
            msg.contains("Forbidden", ignoreCase = true) ||
            msg.contains("token", ignoreCase = true)
    }

    public fun isRateLimit(throwable: Throwable?): Boolean {
        val msg = throwable?.message.orEmpty()
        return msg.contains("429") || msg.contains("Too Many Requests", ignoreCase = true)
    }

    public fun isConnectionError(throwable: Throwable?): Boolean {
        if (throwable == null) return false
        val msg = throwable.message.orEmpty()
        val className = throwable::class.simpleName.orEmpty()
        return className.contains("Connect") ||
            className.contains("UnknownHost") ||
            className.contains("Timeout") ||
            msg.contains("reset", ignoreCase = true) ||
            msg.contains("refused", ignoreCase = true)
    }
}
