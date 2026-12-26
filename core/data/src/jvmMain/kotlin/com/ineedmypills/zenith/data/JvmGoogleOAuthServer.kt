package com.ineedmypills.zenith.data

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket

internal class JvmGoogleOAuthServer(private val port: Int = 8989, private val scope: CoroutineScope,) {
    private var activeServerSocket: ServerSocket? = null
    private var serverJob: Job? = null

    fun start(onExchangeCode: suspend (String) -> Boolean) {
        stop()
        serverJob =
            scope.launch {
                try {
                    val server = ServerSocket(port)
                    activeServerSocket = server
                    server.soTimeout = 120_000
                    server.use { s ->
                        handleClientConnection(s.accept(), onExchangeCode)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    Logger.withTag("GoogleOAuthServer").d { "Loopback server finished: ${e.message.orEmpty()}" }
                } catch (e: IllegalStateException) {
                    Logger.withTag("GoogleOAuthServer").d { "Loopback server finished: ${e.message.orEmpty()}" }
                } finally {
                    activeServerSocket = null
                }
            }
    }

    private suspend fun handleClientConnection(
        clientSocket: Socket,
        onExchangeCode: suspend (String) -> Boolean,
    ) {
        val reader = BufferedReader(InputStreamReader(clientSocket.getInputStream()))
        val firstLine = reader.readLine() ?: ""
        val isError = firstLine.contains("error=")
        val code =
            if (!isError && firstLine.contains("code=")) {
                firstLine.substringAfter("code=").substringBefore(" ").substringBefore("&")
            } else {
                null
            }
        val success = if (!code.isNullOrBlank()) onExchangeCode(code) else false
        val errorMessage = resolveOAuthErrorMessage(success, isError, firstLine, code)
        val html = generateOAuthFeedbackHtml(success = success, errorMessage = errorMessage)
        writeHtmlResponse(clientSocket, html)
    }

    private fun resolveOAuthErrorMessage(
        success: Boolean,
        isError: Boolean,
        firstLine: String,
        code: String?,
    ): String? =
        when {
            success -> null

            isError -> {
                val err = firstLine.substringAfter("error=").substringBefore(" ").substringBefore("&")
                "Авторизация отменена пользователем ($err)"
            }

            code == null -> "Код авторизации не получен от Google"

            else -> "Не удалось обменять код авторизации на токен доступа Google Drive"
        }

    private fun writeHtmlResponse(
        clientSocket: Socket,
        html: String,
    ) {
        val responseBytes = html.toByteArray(Charsets.UTF_8)
        val headers =
            "HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${responseBytes.size}\r\n" +
                "Connection: close\r\n\r\n"
        clientSocket.getOutputStream().write(headers.toByteArray(Charsets.US_ASCII))
        clientSocket.getOutputStream().write(responseBytes)
        clientSocket.getOutputStream().flush()
        clientSocket.close()
    }

    fun stop() {
        try {
            activeServerSocket?.close()
        } catch (_: Exception) {
        }
        activeServerSocket = null
        serverJob?.cancel()
        serverJob = null
    }
}
