package com.sahab.assistant

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Masks password and verification-code controls before a screen image reaches OCR.
 * Only accessibility metadata and screen geometry are used; field contents are never read.
 */
internal object AccessibilitySensitiveRegionRedactor {

    fun redact(
        bitmap: Bitmap,
        root: AccessibilityNodeInfo?,
        metrics: DisplayMetrics
    ) {
        root ?: return
        val scaleX = bitmap.width.toFloat() / metrics.widthPixels.coerceAtLeast(1)
        val scaleY = bitmap.height.toFloat() / metrics.heightPixels.coerceAtLeast(1)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            style = Paint.Style.FILL
        }
        val canvas = Canvas(bitmap)

        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || !node.isVisibleToUser) return
            val metadata = listOf(
                node.hintText?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty()
            ).joinToString(" ").lowercase()
            val sensitiveHint = listOf(
                "password", "passcode", "pin", "otp", "verification code",
                "security code", "cvv", "card number", "كلمة المرور", "رمز التحقق",
                "الرقم السري", "رمز الامان", "رمز الأمان"
            ).any(metadata::contains)

            if (node.isPassword || (node.isEditable && sensitiveHint)) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (bounds.width() > 0 && bounds.height() > 0) {
                    canvas.drawRect(
                        RectF(
                            bounds.left * scaleX,
                            bounds.top * scaleY,
                            bounds.right * scaleX,
                            bounds.bottom * scaleY
                        ),
                        paint
                    )
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                visit(child, depth + 1)
            }
        }

        visit(root, 0)
    }
}
