package com.sahab.assistant

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/**
 * Read-only device/OEM fingerprint built only from public Android APIs.
 *
 * The profile is diagnostic input, not permission to call hidden APIs or to
 * assume that an OEM launcher exposes private implementation details.
 */
internal data class OemDeviceProfile(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val sdkInt: Int,
    val homeComponent: ComponentName?,
    val homeVersionName: String?,
    val homeVersionCode: Long?,
    val family: DeviceFamily,
    val onePlusIntegration: OnePlusIntegrationStatus
) {
    enum class DeviceFamily { ONEPLUS, OPPO, REALME, OTHER }

    enum class OnePlusIntegrationStatus {
        NOT_ONEPLUS,
        HOME_COMPONENT_UNRESOLVED,
        HOME_VERSION_UNVERIFIED,
        GENERIC_PUBLIC_API_FALLBACK
    }

    val hasResolvedHome: Boolean get() = homeComponent != null

    companion object {
        fun read(context: Context): OemDeviceProfile {
            val manufacturer = Build.MANUFACTURER.orEmpty()
            val brand = Build.BRAND.orEmpty()
            val family = classifyFamily(manufacturer, brand)
            val home = resolveHome(context)
            val homeVersion = home?.packageName?.let { packageName ->
                readPackageVersion(context, packageName)
            }

            val integrationStatus = when {
                family != DeviceFamily.ONEPLUS -> OnePlusIntegrationStatus.NOT_ONEPLUS
                home == null -> OnePlusIntegrationStatus.HOME_COMPONENT_UNRESOLVED
                homeVersion == null -> OnePlusIntegrationStatus.HOME_VERSION_UNVERIFIED
                // No private OnePlus launcher hook is enabled. Until a public,
                // versioned capability contract is independently established,
                // use the generic Android launch and accessibility path.
                else -> OnePlusIntegrationStatus.GENERIC_PUBLIC_API_FALLBACK
            }

            return OemDeviceProfile(
                manufacturer = manufacturer,
                brand = brand,
                model = Build.MODEL.orEmpty(),
                device = Build.DEVICE.orEmpty(),
                sdkInt = Build.VERSION.SDK_INT,
                homeComponent = home,
                homeVersionName = homeVersion?.first,
                homeVersionCode = homeVersion?.second,
                family = family,
                onePlusIntegration = integrationStatus
            )
        }

        internal fun classifyFamily(manufacturer: String, brand: String): DeviceFamily {
            val values = listOf(manufacturer, brand).map { it.trim().lowercase() }
            return when {
                values.any { it == "oneplus" || it.startsWith("oneplus ") } -> DeviceFamily.ONEPLUS
                values.any { it == "oppo" || it.startsWith("oppo ") } -> DeviceFamily.OPPO
                values.any { it == "realme" || it.startsWith("realme ") } -> DeviceFamily.REALME
                else -> DeviceFamily.OTHER
            }
        }

        private fun resolveHome(context: Context): ComponentName? {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            return try {
                intent.resolveActivity(context.packageManager)
            } catch (_: Exception) {
                null
            }
        }

        private fun readPackageVersion(context: Context, packageName: String): Pair<String?, Long>? {
            return try {
                val info = if (Build.VERSION.SDK_INT >= 33) {
                    context.packageManager.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(0L)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(packageName, 0)
                }
                val versionCode = if (Build.VERSION.SDK_INT >= 28) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
                info.versionName to versionCode
            } catch (_: Exception) {
                null
            }
        }
    }
}
