package com.sahab.assistant

import java.net.URI
import java.util.Locale

/** Fail-closed image reuse policy. Framework code license never substitutes for image license. */
internal object ImageLicensePolicy {
    enum class Decision { ALLOW_WITH_ATTRIBUTION, ALLOW_PUBLIC_DOMAIN, REJECT, REVIEW_REQUIRED }
    data class ImageAttribution(
        val sourceUrl: String, val creator: String?, val licenseId: String,
        val licenseUrl: String?, val title: String? = null
    )
    data class Assessment(val decision: Decision, val requiresAttribution: Boolean, val reason: String)

    fun assess(image: ImageAttribution): Assessment {
        if (!https(image.sourceUrl)) return Assessment(Decision.REJECT, false, "Source must be HTTPS")
        val id = normalizeLicense(image.licenseId)
        val hasLicenseUrl = image.licenseUrl?.let(::https) == true
        return when {
            id in setOf("cc0", "cc0-1.0", "public-domain", "pdm", "publicdomain") ->
                Assessment(Decision.ALLOW_PUBLIC_DOMAIN, false, "Retain source provenance")
            id in setOf("cc-by-4.0", "cc-by-3.0", "cc-by-2.0") && hasLicenseUrl && !image.creator.isNullOrBlank() ->
                Assessment(Decision.ALLOW_WITH_ATTRIBUTION, true, "Creator and license attribution required")
            id in setOf("cc-by-sa-4.0", "cc-by-sa-3.0") && hasLicenseUrl && !image.creator.isNullOrBlank() ->
                Assessment(Decision.ALLOW_WITH_ATTRIBUTION, true, "Attribution and ShareAlike obligations required")
            id.startsWith("cc-by-nc") || id.startsWith("cc-by-nd") || id == "all-rights-reserved" ->
                Assessment(Decision.REJECT, false, "Non-commercial, no-derivatives or reserved-rights image rejected")
            else -> Assessment(Decision.REVIEW_REQUIRED, false, "Unknown or incomplete license metadata")
        }
    }

    internal fun normalizeLicense(value: String): String = value.trim().lowercase(Locale.ROOT)
        .replace(Regex("[\\s_]+"), "-").replace(Regex("-+"), "-")

    private fun https(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)
}
