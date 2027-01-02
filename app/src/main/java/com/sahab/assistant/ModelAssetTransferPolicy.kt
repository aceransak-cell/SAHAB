package com.sahab.assistant

/**
 * Pure HTTP response policy for safe model-asset transfer and resume.
 *
 * This class does not perform network I/O or touch files. The downloader must
 * send Range + If-Range and pass the actual response metadata to this policy
 * before appending any response bytes to a partial file.
 */
internal object ModelAssetTransferPolicy {
    data class Validator(
        val etag: String? = null,
        val lastModified: String? = null
    ) {
        fun usableIfRangeValue(): String? = validStrongEtag(etag)
            ?: validLastModified(lastModified)

        fun matches(response: Validator): Boolean {
            val expectedEtag = validStrongEtag(etag)
            if (expectedEtag != null) return validStrongEtag(response.etag) == expectedEtag
            val expectedModified = validLastModified(lastModified) ?: return false
            return validLastModified(response.lastModified) == expectedModified
        }

        private fun validStrongEtag(value: String?): String? {
            val candidate = value?.trim() ?: return null
            if (candidate.length !in 2..512 || candidate.startsWith("W/", ignoreCase = true)) {
                return null
            }
            return candidate.takeIf {
                it.matches(Regex("^\"[!#-~\\u0080-\\u00FF]*\"$"))
            }
        }

        private fun validLastModified(value: String?): String? {
            val candidate = value?.trim() ?: return null
            if (candidate.length !in 29..64 || candidate.any { it == '\r' || it == '\n' }) {
                return null
            }
            return candidate.takeIf {
                it.matches(Regex("^(Mon|Tue|Wed|Thu|Fri|Sat|Sun), [0-9]{2} (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) [0-9]{4} [0-9]{2}:[0-9]{2}:[0-9]{2} GMT$"))
            }
        }
    }

    data class Response(
        val statusCode: Int,
        val contentLength: Long?,
        val contentRange: String? = null,
        val etag: String? = null,
        val lastModified: String? = null,
        val contentEncoding: String? = null
    )

    enum class Decision {
        ACCEPT_FULL,
        ACCEPT_RESUME,
        RESTART_FROM_ZERO,
        REJECT
    }

    data class Result(
        val decision: Decision,
        val reason: String,
        val expectedBodyBytes: Long? = null
    )

    private data class ParsedRange(
        val start: Long,
        val end: Long,
        val total: Long
    )

    fun evaluate(
        expectedTotalBytes: Long,
        requestedOffset: Long,
        storedValidator: Validator?,
        response: Response
    ): Result {
        if (expectedTotalBytes <= 0L || requestedOffset < 0L ||
            requestedOffset > expectedTotalBytes
        ) {
            return reject("INVALID_EXPECTED_SIZE_OR_OFFSET")
        }
        if (response.contentLength != null && response.contentLength < 0L) {
            return reject("NEGATIVE_CONTENT_LENGTH")
        }
        val encoding = response.contentEncoding?.trim()
        if (!encoding.isNullOrEmpty() && !encoding.equals("identity", ignoreCase = true)) {
            return reject("NON_IDENTITY_CONTENT_ENCODING")
        }

        if (requestedOffset == 0L) {
            if (response.statusCode != 200) return reject("FULL_DOWNLOAD_REQUIRES_HTTP_200")
            if (response.contentLength != null && response.contentLength != expectedTotalBytes) {
                return reject("FULL_RESPONSE_LENGTH_MISMATCH")
            }
            return Result(Decision.ACCEPT_FULL, "FULL_RESPONSE_VALIDATED", response.contentLength)
        }

        val validator = storedValidator
            ?: return Result(Decision.RESTART_FROM_ZERO, "RESUME_VALIDATOR_MISSING")
        if (validator.usableIfRangeValue() == null) {
            return Result(Decision.RESTART_FROM_ZERO, "NO_STRONG_RESUME_VALIDATOR")
        }

        if (response.statusCode == 200 || response.statusCode == 416) {
            return Result(Decision.RESTART_FROM_ZERO, "SERVER_DID_NOT_HONOR_RESUME_RANGE")
        }
        if (response.statusCode != 206) return reject("RESUME_REQUIRES_HTTP_206")

        val parsed = parseContentRange(response.contentRange)
            ?: return reject("INVALID_CONTENT_RANGE")
        if (parsed.start != requestedOffset) {
            // A server that answers 206 with a different start has not honoured the
            // requested range. That is malformed metadata, handled like an unparsable
            // range rather than retried as a fresh full download.
            return reject("CONTENT_RANGE_START_MISMATCH")
        }
        if (parsed.total != expectedTotalBytes || parsed.end >= expectedTotalBytes) {
            return Result(Decision.RESTART_FROM_ZERO, "REMOTE_TOTAL_SIZE_CHANGED")
        }
        val bodyBytes = parsed.end - parsed.start + 1L
        if (response.contentLength != null && response.contentLength != bodyBytes) {
            return reject("RANGE_BODY_LENGTH_MISMATCH")
        }
        if (!validator.matches(Validator(response.etag, response.lastModified))) {
            return Result(Decision.RESTART_FROM_ZERO, "REMOTE_VALIDATOR_CHANGED")
        }
        return Result(Decision.ACCEPT_RESUME, "RANGE_RESPONSE_VALIDATED", bodyBytes)
    }

    private fun parseContentRange(value: String?): ParsedRange? {
        val match = value?.trim()?.let {
            Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+)$", RegexOption.IGNORE_CASE).matchEntire(it)
        } ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: return null
        if (start < 0L || end < start || total <= end) return null
        return ParsedRange(start, end, total)
    }

    private fun reject(reason: String) = Result(Decision.REJECT, reason)
}
