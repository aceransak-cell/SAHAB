package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelAssetTransferPolicyTest {
    private val validator = ModelAssetTransferPolicy.Validator(
        etag = "\"model-v1\"",
        lastModified = "Tue, 25 Nov 2026 10:00:00 GMT"
    )

    private fun response(
        status: Int = 206,
        length: Long? = 400L,
        range: String? = "bytes 600-999/1000",
        etag: String? = "\"model-v1\"",
        modified: String? = "Tue, 25 Nov 2026 10:00:00 GMT",
        encoding: String? = null
    ) = ModelAssetTransferPolicy.Response(
        statusCode = status,
        contentLength = length,
        contentRange = range,
        etag = etag,
        lastModified = modified,
        contentEncoding = encoding
    )

    @Test
    fun acceptsFullResponseOnlyForExactExpectedLength() {
        assertEquals(
            ModelAssetTransferPolicy.Decision.ACCEPT_FULL,
            ModelAssetTransferPolicy.evaluate(
                1_000L, 0L, null,
                response(status = 200, length = 1_000L, range = null)
            ).decision
        )
        assertEquals(
            "FULL_RESPONSE_LENGTH_MISMATCH",
            ModelAssetTransferPolicy.evaluate(
                1_000L, 0L, null,
                response(status = 200, length = 999L, range = null)
            ).reason
        )
    }

    @Test
    fun acceptsRangeOnlyWhenOffsetTotalLengthAndValidatorMatch() {
        val result = ModelAssetTransferPolicy.evaluate(1_000L, 600L, validator, response())
        assertEquals(ModelAssetTransferPolicy.Decision.ACCEPT_RESUME, result.decision)
        assertEquals(400L, result.expectedBodyBytes)
    }

    @Test
    fun restartsWhenServerIgnoresRangeOrReportsUnsatisfiedRange() {
        listOf(200, 416).forEach { status ->
            assertEquals(
                ModelAssetTransferPolicy.Decision.RESTART_FROM_ZERO,
                ModelAssetTransferPolicy.evaluate(
                    1_000L, 600L, validator,
                    response(status = status, length = 1_000L, range = null)
                ).decision
            )
        }
    }

    @Test
    fun restartsWhenValidatorOrRemoteObjectChanges() {
        assertEquals(
            "REMOTE_VALIDATOR_CHANGED",
            ModelAssetTransferPolicy.evaluate(
                1_000L, 600L, validator,
                response(etag = "\"model-v2\"")
            ).reason
        )
        assertEquals(
            "REMOTE_TOTAL_SIZE_CHANGED",
            ModelAssetTransferPolicy.evaluate(
                1_000L, 600L, validator,
                response(range = "bytes 600-999/1200")
            ).reason
        )
    }

    @Test
    fun refusesWeakOrMissingResumeValidators() {
        val weak = ModelAssetTransferPolicy.Validator(etag = "W/\"weak\"")
        assertEquals(
            ModelAssetTransferPolicy.Decision.RESTART_FROM_ZERO,
            ModelAssetTransferPolicy.evaluate(1_000L, 600L, weak, response()).decision
        )
        assertEquals(
            ModelAssetTransferPolicy.Decision.RESTART_FROM_ZERO,
            ModelAssetTransferPolicy.evaluate(1_000L, 600L, null, response()).decision
        )
    }

    @Test
    fun rejectsMalformedRangeAndMismatchedBodyLength() {
        assertEquals(
            ModelAssetTransferPolicy.Decision.REJECT,
            ModelAssetTransferPolicy.evaluate(
                1_000L, 600L, validator,
                response(range = "bytes 500-999/1000")
            ).decision
        )
        assertEquals(
            "RANGE_BODY_LENGTH_MISMATCH",
            ModelAssetTransferPolicy.evaluate(
                1_000L, 600L, validator,
                response(length = 399L)
            ).reason
        )
    }

    @Test
    fun rejectsCompressedResponsesAndInvalidOffsets() {
        assertEquals(
            "NON_IDENTITY_CONTENT_ENCODING",
            ModelAssetTransferPolicy.evaluate(
                1_000L, 600L, validator,
                response(encoding = "gzip")
            ).reason
        )
        assertEquals(
            ModelAssetTransferPolicy.Decision.REJECT,
            ModelAssetTransferPolicy.evaluate(1_000L, 1_001L, validator, response()).decision
        )
    }

    @Test
    fun refusesMalformedOrHeaderInjectedResumeValidators() {
        assertEquals(
            null,
            ModelAssetTransferPolicy.Validator(
                etag = "\"model\"\\r\\nAuthorization: attacker"
            ).usableIfRangeValue()
        )
        assertEquals(
            null,
            ModelAssetTransferPolicy.Validator(
                lastModified = "Tue, 25 Nov 2026 10:00:00 GMT\\r\\nRange: bytes=0-9"
            ).usableIfRangeValue()
        )
    }

    @Test
    fun fallsBackToLastModifiedWhenNoStrongEtagExists() {
        val lastModifiedOnly = ModelAssetTransferPolicy.Validator(
            etag = "W/\"weak\"",
            lastModified = "Tue, 25 Nov 2026 10:00:00 GMT"
        )
        assertEquals(
            ModelAssetTransferPolicy.Decision.ACCEPT_RESUME,
            ModelAssetTransferPolicy.evaluate(
                1_000L, 600L, lastModifiedOnly,
                response(etag = "W/\"weak\"")
            ).decision
        )
    }
}
