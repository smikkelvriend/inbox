package com.smikkelvriend.inbox.data

import android.content.Context
import android.provider.Telephony

/** De apps waarvan de inbox berichten toont. */
enum class Source(val label: String, val color: Long) {
    WHATSAPP("WhatsApp", 0xFF25D366),
    INSTAGRAM("Instagram", 0xFFE1306C),
    FACEBOOK("Facebook", 0xFF1877F2),
    SIGNAL("Signal", 0xFF3A76F0),
    SMS("Sms", 0xFF6B7280);

    companion object {
        private val byPackage = mapOf(
            "com.whatsapp" to WHATSAPP,
            "com.whatsapp.w4b" to WHATSAPP,
            "com.instagram.android" to INSTAGRAM,
            "com.instagram.lite" to INSTAGRAM,
            "com.facebook.orca" to FACEBOOK,   // Messenger
            "com.facebook.mlite" to FACEBOOK,  // Messenger Lite
            "com.facebook.katana" to FACEBOOK, // Facebook
            "com.facebook.lite" to FACEBOOK,
            "org.thoughtcrime.securesms" to SIGNAL,
        )

        /** Bekende sms-apps; de standaard-sms-app van de telefoon telt altijd mee. */
        val smsPackages = setOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.mms",
            "com.android.messaging",
            "com.oneplus.mms",
            "com.motorola.messaging",
            "com.sonyericsson.conversations",
            "com.miui.smsextra",
            "com.android.mms.service",
        )

        fun of(pkg: String, defaultSms: String?): Source? =
            // Signal eerst: ook als Signal je standaard-sms-app is, zijn het Signal-berichten.
            byPackage[pkg] ?: if (pkg == defaultSms || pkg in smsPackages) SMS else null

        fun of(context: Context, pkg: String): Source? =
            of(pkg, runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull())
    }
}
