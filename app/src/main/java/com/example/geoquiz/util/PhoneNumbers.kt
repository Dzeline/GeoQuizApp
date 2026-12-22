package com.example.geoquiz.util

/**
 * Returns a key for matching phone numbers written in different ways.
 *
 * Incoming SMS usually arrive in international form (+254712345678) while numbers typed by hand
 * are often local (0712345678). Both share the same last nine digits, so that is the key.
 * Short codes and alphanumeric senders (e.g. "Safaricom") are compared as typed.
 */
fun phoneKey(phone: String?): String {
    if (phone == null) return ""
    val digits = phone.filter { it.isDigit() }
    return if (digits.length >= MIN_DIGITS_FOR_LOOSE_MATCH) {
        digits.takeLast(SIGNIFICANT_DIGITS)
    } else {
        phone.trim().lowercase()
    }
}

/** True when [a] and [b] look like the same phone number. */
fun samePhoneNumber(a: String?, b: String?): Boolean =
    a != null && b != null && phoneKey(a) == phoneKey(b)

private const val MIN_DIGITS_FOR_LOOSE_MATCH = 7
private const val SIGNIFICANT_DIGITS = 9
