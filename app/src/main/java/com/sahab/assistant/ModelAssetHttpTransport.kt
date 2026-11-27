package com.sahab.assistant

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI

/**
 * HTTPS-only, sequential HTTP transport for one model-asset response.
 *
 * It validates response metadata before exposing body bytes to the durable
 * checkpoint writer. It deliberately accepts no caller-supplied headers,
 * cookies, credentials, or request interceptors. The caller owns retry policy,
 * transfer-state transitions, and repeated requests for subsequent ranges.
 */
internal class ModelAssetHttpTransport(
    private val checkpointWriter: ModelAssetTransferCheckpointWriter,
    private val connectionFactory: ConnectionFactory = UrlConnectionFactory,
    private val connectTimeoutMillis: Int = DEFAULT_CONNECT_TIMEOUT_MILLIS,
    private val readTimeoutMillis: Int = DEFAULT_READ_TIMEOUT_MILLIS,
    private val maxRedirects: Int = DEFAULT_MAX_REDIRECTS,
    private val rangeChunkBytes: Long = DEFAULT_RANGE_CHUNK_BYTES
) {
    interface ConnectionFactory {
        @Throws(IOException::class)
        fun open(uri: URI): Connection
    }

    interface Connection {
        var connectTimeout: Int
        var readTimeout: Int
        var useCaches: Boolean
        var allowUserInteraction: Boolean
        var instanceFollowRedirects: Boolean
        fun setRequestMethod(method: String)
        fun setRequestProperty(name: String, value: String)
        @Throws(IOException::class)
        fun responseCode(): Int
        fun header(name: String): String?
        @Throws(IOException::class)
        fun body(): InputStream
        fun disconnect()
    }

    enum class Status {
        COMPLETE,
        PARTIAL_RESPONSE_COMMITTED,
        RESTART_REQUIRED,
        RESPONSE_REJECTED,
        SHORT_RESPONSE_BODY,
        OVERLONG_RESPONSE_BODY,
        CHECKPOINT_NOT_COMMITTED,
        NETWORK_ERROR,
        RETRYABLE_HTTP,
        CANCELLED,
        IO_FAILURE,
        REDIRECT_REJECTED
    }

    data class Result(
        val status: Status,
        val reasonCode: String,
        val httpStatus: Int? = null,
        val bytesCommitted: Long = 0L,
        val latest: ModelAssetTransferStore.VersionedTransfer? = null,
        val checkpointReport: ModelAssetTransferCheckpointWriter.Report? = null,
        val retryAfterMillis: Long? = null
    )

    init {
        require(connectTimeoutMillis in 1..120_000) { "Invalid connect timeout" }
        require(readTimeoutMillis in 1..300_000) { "Invalid read timeout" }
        require(maxRedirects in 0..MAX_ALLOWED_REDIRECTS) { "Invalid redirect limit" }
        require(rangeChunkBytes in MIN_RANGE_CHUNK_BYTES..MAX_RANGE_CHUNK_BYTES) {
            "Invalid range chunk size"
        }
    }

    fun download(
        transfer: ModelAssetTransferStore.VersionedTransfer,
        sourceUrl: String,
        nowEpochMillis: Long,
        cancellation: ModelAssetCancellationToken? = null,
        allowedRedirectHosts: Set<String>? = null
    ): Result {
        if (cancellation?.isCancelled == true) {
            return result(Status.CANCELLED, "TRANSFER_CANCELLED", latest = transfer)
        }
        val record = transfer.record
        if (record.state != ModelAssetTransferRecord.State.DOWNLOADING) {
            return result(Status.CHECKPOINT_NOT_COMMITTED, "TRANSFER_NOT_DOWNLOADING", latest = transfer)
        }
        val source = parseHttpsUri(sourceUrl)
            ?: return result(Status.RESPONSE_REJECTED, "SOURCE_URL_NOT_HTTPS", latest = transfer)
        if (allowedRedirectHosts != null &&
            (source.host.lowercase(java.util.Locale.ROOT) !in allowedRedirectHosts ||
                source.port != -1 && source.port != 443)
        ) return result(Status.RESPONSE_REJECTED, "SOURCE_HOST_NOT_ALLOWLISTED", latest = transfer)

        val offset = record.downloadedBytes
        val validator = record.validator
        if (offset > 0L && validator?.usableIfRangeValue() == null) {
            return result(Status.RESTART_REQUIRED, "RESUME_VALIDATOR_MISSING", latest = transfer)
        }

        val requestHeaders = linkedMapOf(
            "Accept-Encoding" to "identity"
        )
        if (offset > 0L) {
            val requestedLength = minOf(rangeChunkBytes, record.expectedBytes - offset)
            val end = offset + requestedLength - 1L
            requestHeaders["Range"] = "bytes=$offset-$end"
            requestHeaders["If-Range"] = validator!!.usableIfRangeValue()!!
        }

        val opened = openFollowingRedirects(source, requestHeaders, cancellation, allowedRedirectHosts)
        if (opened.connection == null) {
            return result(
                opened.failureStatus ?: Status.NETWORK_ERROR,
                opened.failureCode ?: "CONNECTION_FAILED",
                latest = transfer
            )
        }

        val connection = opened.connection
        val statusCode = opened.statusCode
        try {
            if (cancellation?.isCancelled == true) {
                return result(Status.CANCELLED, "TRANSFER_CANCELLED", statusCode, latest = transfer)
            }
            if (statusCode == 408 || statusCode == 429 || statusCode in 500..599) {
                return result(
                    Status.RETRYABLE_HTTP,
                    "HTTP_RETRYABLE_STATUS",
                    statusCode,
                    latest = transfer,
                    retryAfterMillis = parseRetryAfter(connection.header("Retry-After"), nowEpochMillis)
                )
            }
            val response = ModelAssetTransferPolicy.Response(
                statusCode = statusCode,
                contentLength = parseContentLength(connection.header("Content-Length")),
                contentRange = connection.header("Content-Range"),
                etag = connection.header("ETag"),
                lastModified = connection.header("Last-Modified"),
                contentEncoding = connection.header("Content-Encoding")
            )
            val decision = ModelAssetTransferPolicy.evaluate(
                expectedTotalBytes = record.expectedBytes,
                requestedOffset = offset,
                storedValidator = validator,
                response = response
            )

            if (decision.decision == ModelAssetTransferPolicy.Decision.RESTART_FROM_ZERO) {
                return result(Status.RESTART_REQUIRED, decision.reason, statusCode, latest = transfer)
            }
            if (decision.decision == ModelAssetTransferPolicy.Decision.REJECT) {
                return result(Status.RESPONSE_REJECTED, decision.reason, statusCode, latest = transfer)
            }

            val responseValidator = ModelAssetTransferPolicy.Validator(
                etag = response.etag,
                lastModified = response.lastModified
            )
            if (offset == 0L && validator != null && !validator.matches(responseValidator)) {
                return result(Status.RESTART_REQUIRED, "PROBED_VALIDATOR_CHANGED", statusCode, latest = transfer)
            }

            var activeTransfer = transfer
            if (offset == 0L && validator == null &&
                responseValidator.usableIfRangeValue() != null
            ) {
                activeTransfer = checkpointWriter.persistInitialValidator(
                    initial = transfer,
                    validator = responseValidator,
                    nowEpochMillis = nowEpochMillis
                ) ?: return result(
                    Status.CHECKPOINT_NOT_COMMITTED,
                    "VALIDATOR_CAS_CONFLICT",
                    statusCode,
                    latest = transfer
                )
            }

            val expectedBodyBytes = decision.expectedBodyBytes ?: record.expectedBytes
            val body = try {
                connection.body()
            } catch (_: IOException) {
                return if (cancellation?.isCancelled == true) {
                    result(Status.CANCELLED, "TRANSFER_CANCELLED", statusCode, latest = activeTransfer)
                } else {
                    result(Status.NETWORK_ERROR, "HTTP_BODY_OPEN_FAILED", statusCode, latest = activeTransfer)
                }
            }
            val guardedBody = NetworkGuardInputStream(body)
            val boundedBody = ExactLengthInputStream(guardedBody, expectedBodyBytes)
            val report = checkpointWriter.append(
                initial = activeTransfer,
                input = boundedBody,
                nowEpochMillis = nowEpochMillis,
                chunkBytes = minOf(rangeChunkBytes, MAX_WRITER_CHUNK_BYTES)
            )
            val consumed = boundedBody.bytesRead
            val extraByte = if (consumed == expectedBodyBytes) guardedBody.read() else -1
            if (extraByte >= 0) {
                return result(
                    Status.OVERLONG_RESPONSE_BODY,
                    "RESPONSE_BODY_EXCEEDS_DECLARED_RANGE",
                    statusCode,
                    report.bytesWritten,
                    report.latest,
                    report
                )
            }
            if (consumed != expectedBodyBytes || report.bytesWritten != expectedBodyBytes) {
                return result(
                    Status.SHORT_RESPONSE_BODY,
                    "RESPONSE_BODY_SHORTER_THAN_DECLARED_RANGE",
                    statusCode,
                    report.bytesWritten,
                    report.latest,
                    report
                )
            }

            return when (report.status) {
                ModelAssetTransferCheckpointWriter.Status.COMPLETE ->
                    result(Status.COMPLETE, "ASSET_BYTES_COMPLETE", statusCode,
                        report.bytesWritten, report.latest, report)

                ModelAssetTransferCheckpointWriter.Status.INPUT_EXHAUSTED ->
                    result(Status.PARTIAL_RESPONSE_COMMITTED, "RANGE_CHECKPOINT_COMMITTED",
                        statusCode, report.bytesWritten, report.latest, report)

                else ->
                    result(Status.CHECKPOINT_NOT_COMMITTED, report.status.name,
                        statusCode, report.bytesWritten, report.latest, report)
            }
        } catch (_: NetworkReadException) {
            return if (cancellation?.isCancelled == true) {
                result(Status.CANCELLED, "TRANSFER_CANCELLED", statusCode, latest = transfer)
            } else {
                result(Status.NETWORK_ERROR, "HTTP_STREAM_INTERRUPTED", statusCode, latest = transfer)
            }
        } catch (_: IOException) {
            return if (cancellation?.isCancelled == true) {
                result(Status.CANCELLED, "TRANSFER_CANCELLED", statusCode, latest = transfer)
            } else {
                result(Status.IO_FAILURE, "LOCAL_STORAGE_IO_FAILURE", statusCode, latest = transfer)
            }
        } finally {
            opened.cancellationRegistration?.close()
            connection.disconnect()
        }
    }

    private data class OpenResult(
        val connection: Connection?,
        val statusCode: Int = 0,
        val failureStatus: Status? = null,
        val failureCode: String? = null,
        val cancellationRegistration: AutoCloseable? = null
    )

    private fun openFollowingRedirects(
        initialUri: URI,
        headers: Map<String, String>,
        cancellation: ModelAssetCancellationToken?,
        allowedRedirectHosts: Set<String>?
    ): OpenResult {
        var current = initialUri
        var redirects = 0
        while (true) {
            val connection = try {
                connectionFactory.open(current)
            } catch (_: IOException) {
                return OpenResult(null, failureStatus = Status.NETWORK_ERROR, failureCode = "HTTP_IO_FAILURE")
            } catch (_: IllegalArgumentException) {
                return OpenResult(null, failureStatus = Status.REDIRECT_REJECTED, failureCode = "INVALID_REDIRECT_TARGET")
            }

            val cancellationRegistration = cancellation?.onCancel { connection.disconnect() }
            if (cancellation?.isCancelled == true) {
                cancellationRegistration?.close()
                connection.disconnect()
                return OpenResult(null, failureStatus = Status.CANCELLED, failureCode = "TRANSFER_CANCELLED")
            }
            try {
                connection.connectTimeout = connectTimeoutMillis
                connection.readTimeout = readTimeoutMillis
                connection.useCaches = false
                connection.allowUserInteraction = false
                connection.instanceFollowRedirects = false
                connection.setRequestMethod("GET")
                headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                // No Cookie, Authorization, Proxy-Authorization, or caller headers are ever forwarded.
                connection.setRequestProperty("Cookie", "")
                val code = connection.responseCode()
                if (code !in REDIRECT_CODES) {
                    return OpenResult(
                        connection,
                        code,
                        cancellationRegistration = cancellationRegistration
                    )
                }

                val location = connection.header("Location")
                cancellationRegistration?.close()
                connection.disconnect()
                if (redirects >= maxRedirects || location.isNullOrBlank()) {
                    return OpenResult(null, failureStatus = Status.REDIRECT_REJECTED,
                        failureCode = "REDIRECT_LIMIT_OR_LOCATION_MISSING")
                }
                val next = runCatching { current.resolve(location) }.getOrNull()
                    ?: return OpenResult(null, failureStatus = Status.REDIRECT_REJECTED,
                        failureCode = "INVALID_REDIRECT_TARGET")
                val nextUri = parseHttpsUri(next.toString())
                if (nextUri == null || nextUri.port != -1 && nextUri.port != 443) {
                    return OpenResult(null, failureStatus = Status.REDIRECT_REJECTED,
                        failureCode = "HTTPS_REDIRECT_REQUIRED")
                }
                if (allowedRedirectHosts != null &&
                    nextUri.host.lowercase(java.util.Locale.ROOT) !in allowedRedirectHosts
                ) {
                    return OpenResult(null, failureStatus = Status.REDIRECT_REJECTED,
                        failureCode = "REDIRECT_HOST_NOT_ALLOWLISTED")
                }
                current = next
                redirects += 1
            } catch (_: IOException) {
                cancellationRegistration?.close()
                connection.disconnect()
                return if (cancellation?.isCancelled == true) {
                    OpenResult(null, failureStatus = Status.CANCELLED, failureCode = "TRANSFER_CANCELLED")
                } else {
                    OpenResult(null, failureStatus = Status.NETWORK_ERROR, failureCode = "HTTP_IO_FAILURE")
                }
            }
        }
    }

    private fun parseHttpsUri(value: String): URI? {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) ||
            uri.host.isNullOrBlank() ||
            uri.userInfo != null ||
            uri.fragment != null
        ) return null
        return uri
    }

    private fun parseRetryAfter(value: String?, nowEpochMillis: Long): Long? {
        val candidate = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val seconds = candidate.toLongOrNull()
        if (seconds != null) {
            if (seconds < 0L) return null
            return if (seconds > MAX_RETRY_AFTER_MILLIS / 1_000L) {
                MAX_RETRY_AFTER_MILLIS
            } else {
                seconds * 1_000L
            }
        }
        val retryAt = runCatching {
            val parser = java.text.SimpleDateFormat(
                "EEE, dd MMM yyyy HH:mm:ss z",
                java.util.Locale.US
            ).apply {
                isLenient = false
                timeZone = java.util.TimeZone.getTimeZone("GMT")
            }
            val position = java.text.ParsePosition(0)
            val parsed = parser.parse(candidate, position)
            parsed?.time?.takeIf { position.index == candidate.length }
        }.getOrNull() ?: return null
        return (retryAt - nowEpochMillis).coerceAtLeast(0L)
            .coerceAtMost(MAX_RETRY_AFTER_MILLIS)
    }

    private fun parseContentLength(value: String?): Long? {
        if (value == null) return null
        return value.trim().takeIf { it.isNotEmpty() }?.toLongOrNull() ?: -1L
    }

    private fun result(
        status: Status,
        reason: String,
        httpStatus: Int? = null,
        bytes: Long = 0L,
        latest: ModelAssetTransferStore.VersionedTransfer? = null,
        report: ModelAssetTransferCheckpointWriter.Report? = null,
        retryAfterMillis: Long? = null
    ) = Result(status, reason, httpStatus, bytes, latest, report, retryAfterMillis)

    private class NetworkReadException(cause: IOException) : IOException(cause)

    private class NetworkGuardInputStream(input: InputStream) : FilterInputStream(input) {
        override fun read(): Int = try {
            super.read()
        } catch (error: IOException) {
            throw NetworkReadException(error)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = try {
            super.read(buffer, offset, length)
        } catch (error: IOException) {
            throw NetworkReadException(error)
        }
    }

    private class ExactLengthInputStream(
        input: InputStream,
        private val expectedBytes: Long
    ) : FilterInputStream(input) {
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            if (bytesRead >= expectedBytes) return -1
            val value = super.read()
            if (value >= 0) bytesRead += 1L
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (bytesRead >= expectedBytes) return -1
            val allowed = minOf(length.toLong(), expectedBytes - bytesRead).toInt()
            val count = super.read(buffer, offset, allowed)
            if (count > 0) bytesRead += count.toLong()
            return count
        }

        override fun close() {
            // The connection owns the stream; disconnect() closes it.
        }
    }

    private object UrlConnectionFactory : ConnectionFactory {
        override fun open(uri: URI): Connection {
            val url = uri.toURL()
            require(url.protocol.equals("https", ignoreCase = true)) { "HTTPS required" }
            val delegate = url.openConnection() as? javax.net.ssl.HttpsURLConnection
                ?: throw IOException("HTTPS connection unavailable")
            return HttpsConnection(delegate)
        }
    }

    private class HttpsConnection(
        private val delegate: javax.net.ssl.HttpsURLConnection
    ) : Connection {
        override var connectTimeout: Int
            get() = delegate.connectTimeout
            set(value) { delegate.connectTimeout = value }
        override var readTimeout: Int
            get() = delegate.readTimeout
            set(value) { delegate.readTimeout = value }
        override var useCaches: Boolean
            get() = delegate.useCaches
            set(value) { delegate.useCaches = value }
        override var allowUserInteraction: Boolean
            get() = delegate.allowUserInteraction
            set(value) { delegate.allowUserInteraction = value }
        override var instanceFollowRedirects: Boolean
            get() = delegate.instanceFollowRedirects
            set(value) { delegate.instanceFollowRedirects = value }

        override fun setRequestMethod(method: String) {
            delegate.requestMethod = method
        }
        override fun setRequestProperty(name: String, value: String) {
            delegate.setRequestProperty(name, value)
        }
        override fun responseCode(): Int = delegate.responseCode
        override fun header(name: String): String? = delegate.getHeaderField(name)
        override fun body(): InputStream = delegate.inputStream
        override fun disconnect() = delegate.disconnect()
    }

    companion object {
        private const val DEFAULT_CONNECT_TIMEOUT_MILLIS = 15_000
        private const val DEFAULT_READ_TIMEOUT_MILLIS = 30_000
        private const val DEFAULT_MAX_REDIRECTS = 5
        private const val MAX_ALLOWED_REDIRECTS = 10
        private const val DEFAULT_RANGE_CHUNK_BYTES = 8L * 1024L * 1024L
        private const val MIN_RANGE_CHUNK_BYTES = 64L * 1024L
        private const val MAX_RANGE_CHUNK_BYTES = 32L * 1024L * 1024L
        private const val MAX_WRITER_CHUNK_BYTES = 32L * 1024L * 1024L
        private const val MAX_RETRY_AFTER_MILLIS = 24L * 60L * 60L * 1_000L
        private val REDIRECT_CODES = setOf(
            HttpURLConnection.HTTP_MOVED_PERM,
            HttpURLConnection.HTTP_MOVED_TEMP,
            HttpURLConnection.HTTP_SEE_OTHER,
            307,
            308
        )
    }
}
