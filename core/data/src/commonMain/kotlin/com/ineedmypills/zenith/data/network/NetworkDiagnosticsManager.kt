package com.ineedmypills.zenith.data.network

import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.ConnectivityResult
import com.ineedmypills.zenith.domain.repository.NetworkDiagnosticsRepository
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.request
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

@AppScope
public class NetworkDiagnosticsManager
    @Inject
    constructor(
        private val bootstrapClient: com.ineedmypills.zenith.di.BootstrapHttpClient,
        private val appDispatchers: com.ineedmypills.zenith.domain.repository.AppDispatchers,
    ) : NetworkDiagnosticsRepository {
        private val _providerStatuses = MutableStateFlow<Map<String, ConnectivityResult>>(emptyMap())
        override val providerStatuses: StateFlow<Map<String, ConnectivityResult>> = _providerStatuses

        override suspend fun checkProviderStatus(
            providerId: String,
            url: String,
        ) {
            withContext(appDispatchers.io) {
                updateProviderStatus(providerId, ConnectivityResult.Loading)
                try {
                    updateProviderStatus(providerId, probeProviderHead(url))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: HttpRequestTimeoutException) {
                    handleCheckFailure(providerId, url, e)
                } catch (e: IOException) {
                    handleCheckFailure(providerId, url, e)
                } catch (e: ResponseException) {
                    handleCheckFailure(providerId, url, e)
                } catch (e: IllegalArgumentException) {
                    handleCheckFailure(providerId, url, e)
                } catch (e: IllegalStateException) {
                    handleCheckFailure(providerId, url, e)
                }
            }
        }

        private suspend fun probeProviderHead(url: String): ConnectivityResult {
            val start = Clock.System.now().toEpochMilliseconds()
            val response =
                bootstrapClient.request(url) {
                    method = HttpMethod.Head
                }
            val ping = Clock.System.now().toEpochMilliseconds() - start
            val statusCode = response.status.value
            return if (statusCode in 200..299 || statusCode in listOf(400, 401, 403, 404, 405, 500)) {
                ConnectivityResult.Success(ping)
            } else {
                ConnectivityResult.Error(NetworkErrorExplainer.explainHttpStatus(statusCode))
            }
        }

        private fun handleCheckFailure(
            providerId: String,
            url: String,
            error: Throwable,
        ) {
            val explanation = NetworkErrorExplainer.explain(error)
            co.touchlab.kermit.Logger
                .withTag("ZenithDiagnostics")
                .w { "Provider $providerId check failed: $explanation (${error.message.orEmpty()}) URL: $url" }
            updateProviderStatus(providerId, ConnectivityResult.Error(explanation))
        }

        private fun updateProviderStatus(
            id: String,
            result: ConnectivityResult,
        ) {
            val current = _providerStatuses.value.toMutableMap()
            current[id] = result
            _providerStatuses.value = current
        }

        override fun resetStatuses() {
            _providerStatuses.value = emptyMap()
        }
    }
