package io.github.jsnjack.apps.core

import java.security.MessageDigest

/** SHA-256 of the certificate that signs every personal app (AGENTS.android.md, "Signing"). */
const val APP_CERT_SHA256 = "53d59cccec238bea3efb034a95734a69134d15b220330c2bab7ebedbb6613ebf"

/** Lower-case hex SHA-256 of [bytes]. */
fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/** True when the APK has signers and every one of them is the app key's certificate ([certificates] in DER form). */
fun signedByAppKey(certificates: List<ByteArray>): Boolean =
    certificates.isNotEmpty() && certificates.all { sha256Hex(it) == APP_CERT_SHA256 }
