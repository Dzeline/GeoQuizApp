package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/** The rectangle a Plus Code stands for. */
data class CodeArea(
    val southLatitude: Double,
    val westLongitude: Double,
    val northLatitude: Double,
    val eastLongitude: Double,
    val codeLength: Int,
) {
    val center: LatLng
        get() = LatLng(
            min(southLatitude + (northLatitude - southLatitude) / 2, 90.0),
            min(westLongitude + (eastLongitude - westLongitude) / 2, 180.0),
        )
}

/**
 * Plus Codes (Open Location Code): short, offline addresses for any spot on Earth, such as
 * `6GCRPVJ8+9W` (a 14 × 14 m square) or, near a known place, just `PVJ8+9W`. Riders can read
 * them in any SMS app and type them into Google Maps or OsmAnd.
 *
 * Follows the open specification at https://github.com/google/open-location-code.
 */
object PlusCode {

    private const val ALPHABET = "23456789CFGHJMPQRVWX"
    private const val SEPARATOR = '+'
    private const val SEPARATOR_POSITION = 8
    private const val PADDING = '0'
    private const val BASE = 20
    private const val PAIR_CODE_LENGTH = 10
    private const val MAX_DIGITS = 15
    private const val GRID_COLUMNS = 4
    private const val GRID_ROWS = 5
    private const val PAIR_PRECISION = 8_000L // BASE^3
    private const val PAIR_FIRST_PLACE_VALUE = 160_000L // BASE^4
    private const val GRID_LAT_FIRST_PLACE_VALUE = 625L // GRID_ROWS^4
    private const val GRID_LNG_FIRST_PLACE_VALUE = 256L // GRID_COLUMNS^4
    private const val FINAL_LAT_PRECISION = PAIR_PRECISION * 3_125 // × GRID_ROWS^5
    private const val FINAL_LNG_PRECISION = PAIR_PRECISION * 1_024 // × GRID_COLUMNS^5
    private val PAIR_RESOLUTIONS = doubleArrayOf(20.0, 1.0, 0.05, 0.0025, 0.000125)

    /** Standard length: 10 digits, a square about 14 m across. */
    const val DEFAULT_LENGTH = 10

    fun encode(point: LatLng, length: Int = DEFAULT_LENGTH): String = encode(point.latitude, point.longitude, length)

    fun encode(latitude: Double, longitude: Double, length: Int = DEFAULT_LENGTH): String {
        require(length in 2..MAX_DIGITS && (length >= PAIR_CODE_LENGTH || length % 2 == 0)) { "Bad code length $length" }
        var lat = latitude.coerceIn(-90.0, 90.0)
        val lng = normalizeLongitude(longitude)
        if (lat == 90.0) lat -= 0.9 * latitudePrecision(length)

        var latVal = floorRounded((lat + 90) * FINAL_LAT_PRECISION)
        var lngVal = floorRounded((lng + 180) * FINAL_LNG_PRECISION)
        val code = StringBuilder()
        if (length > PAIR_CODE_LENGTH) {
            repeat(MAX_DIGITS - PAIR_CODE_LENGTH) {
                val digit = (latVal % GRID_ROWS) * GRID_COLUMNS + (lngVal % GRID_COLUMNS)
                code.insert(0, ALPHABET[digit.toInt()])
                latVal /= GRID_ROWS
                lngVal /= GRID_COLUMNS
            }
        } else {
            latVal /= 3_125
            lngVal /= 1_024
        }
        repeat(PAIR_CODE_LENGTH / 2) {
            code.insert(0, ALPHABET[(lngVal % BASE).toInt()])
            code.insert(0, ALPHABET[(latVal % BASE).toInt()])
            latVal /= BASE
            lngVal /= BASE
        }
        code.insert(SEPARATOR_POSITION, SEPARATOR)
        return if (length >= SEPARATOR_POSITION) {
            code.substring(0, length + 1)
        } else {
            code.substring(0, length) + PADDING.toString().repeat(SEPARATOR_POSITION - length) + SEPARATOR
        }
    }

    /** The area of a full code, or null if [code] isn't a valid full code. */
    fun decode(code: String): CodeArea? {
        if (!isFull(code)) return null
        val clean = code.uppercase().filter { it != SEPARATOR && it != PADDING }.take(MAX_DIGITS)
        var normalLat = -90 * PAIR_PRECISION
        var normalLng = -180 * PAIR_PRECISION
        var gridLat = 0L
        var gridLng = 0L
        val pairDigits = min(clean.length, PAIR_CODE_LENGTH)
        var placeValue = PAIR_FIRST_PLACE_VALUE
        var i = 0
        while (i < pairDigits) {
            normalLat += ALPHABET.indexOf(clean[i]) * placeValue
            normalLng += ALPHABET.indexOf(clean[i + 1]) * placeValue
            if (i < pairDigits - 2) placeValue /= BASE
            i += 2
        }
        var latPrecision = placeValue.toDouble() / PAIR_PRECISION
        var lngPrecision = placeValue.toDouble() / PAIR_PRECISION
        if (clean.length > PAIR_CODE_LENGTH) {
            var rowValue = GRID_LAT_FIRST_PLACE_VALUE
            var colValue = GRID_LNG_FIRST_PLACE_VALUE
            for (j in PAIR_CODE_LENGTH until clean.length) {
                val digit = ALPHABET.indexOf(clean[j])
                gridLat += (digit / GRID_COLUMNS) * rowValue
                gridLng += (digit % GRID_COLUMNS) * colValue
                if (j < clean.length - 1) {
                    rowValue /= GRID_ROWS
                    colValue /= GRID_COLUMNS
                }
            }
            latPrecision = rowValue.toDouble() / FINAL_LAT_PRECISION
            lngPrecision = colValue.toDouble() / FINAL_LNG_PRECISION
        }
        val south = normalLat.toDouble() / PAIR_PRECISION + gridLat.toDouble() / FINAL_LAT_PRECISION
        val west = normalLng.toDouble() / PAIR_PRECISION + gridLng.toDouble() / FINAL_LNG_PRECISION
        return CodeArea(south, west, south + latPrecision, west + lngPrecision, clean.length)
    }

    fun isValid(code: String): Boolean {
        val text = code.uppercase()
        val separator = text.indexOf(SEPARATOR)
        if (text.length < 2 || separator < 0 || separator != text.lastIndexOf(SEPARATOR)) return false
        if (separator > SEPARATOR_POSITION || separator % 2 == 1) return false
        val padding = text.indexOf(PADDING)
        if (padding >= 0) {
            if (separator < SEPARATOR_POSITION || padding == 0) return false
            val pad = text.substring(padding, separator)
            if (pad.any { it != PADDING } || pad.length % 2 == 1) return false
            if (separator != text.length - 1) return false
        }
        if (text.length - separator - 1 == 1) return false
        return text.all { it == SEPARATOR || it == PADDING || it in ALPHABET }
    }

    fun isShort(code: String): Boolean = isValid(code) && code.indexOf(SEPARATOR) < SEPARATOR_POSITION

    fun isFull(code: String): Boolean {
        if (!isValid(code) || isShort(code)) return false
        val text = code.uppercase()
        if (ALPHABET.indexOf(text[0]) * BASE >= 180) return false
        return text.length <= 1 || ALPHABET.indexOf(text[1]) * BASE < 360
    }

    /**
     * Shortens a full code when [reference] is close enough, e.g. `6GCRPVJ8+9W` near Nakuru
     * becomes `PVJ8+9W`. Returns the full code when it can't be shortened.
     */
    fun shorten(code: String, reference: LatLng): String {
        val area = decode(code) ?: return code
        if (code.contains(PADDING)) return code.uppercase()
        val center = area.center
        val range = max(abs(center.latitude - reference.latitude), abs(center.longitude - normalizeLongitude(reference.longitude)))
        for (i in PAIR_RESOLUTIONS.size - 2 downTo 1) {
            if (range < PAIR_RESOLUTIONS[i] * 0.3) return code.uppercase().substring((i + 1) * 2)
        }
        return code.uppercase()
    }

    /** Turns a short code back into the full code of the matching square nearest to [reference]. */
    fun recoverNearest(shortCode: String, reference: LatLng): String? {
        if (isFull(shortCode)) return shortCode.uppercase()
        if (!isShort(shortCode)) return null
        val refLat = reference.latitude.coerceIn(-90.0, 90.0)
        val refLng = normalizeLongitude(reference.longitude)
        val text = shortCode.uppercase()
        val paddingLength = SEPARATOR_POSITION - text.indexOf(SEPARATOR)
        val resolution = BASE.toDouble().pow(2 - paddingLength / 2)
        val half = resolution / 2
        val area = decode(encode(refLat, refLng).substring(0, paddingLength) + text) ?: return null
        var lat = area.center.latitude
        var lng = area.center.longitude
        if (refLat + half < lat && lat - resolution >= -90) {
            lat -= resolution
        } else if (refLat - half > lat && lat + resolution <= 90) {
            lat += resolution
        }
        if (refLng + half < lng) lng -= resolution else if (refLng - half > lng) lng += resolution
        return encode(lat, lng, area.codeLength)
    }

    /**
     * The point a code stands for: a full code on its own, or a short code near [reference].
     * Returns null for text that isn't a code (or a short code without a reference).
     */
    fun toLatLng(code: String, reference: LatLng? = null): LatLng? {
        val text = code.trim()
        val full = when {
            isFull(text) -> text
            isShort(text) && reference != null -> recoverNearest(text, reference)
            else -> null
        } ?: return null
        return decode(full)?.center
    }

    private val CODE_PATTERN = Regex("(?i)(?<![0-9A-Z+])[23456789CFGHJMPQRVWX]{2,8}0*\\+[23456789CFGHJMPQRVWX]{0,7}(?![0-9A-Z+])")

    /** The first Plus Code written anywhere in [text] ("Pick me at PVJ8+9W Nakuru"), if any. */
    fun findIn(text: String): String? =
        CODE_PATTERN.findAll(text).map { it.value }.firstOrNull { isValid(it) }?.uppercase()

    private fun latitudePrecision(length: Int): Double =
        if (length <= PAIR_CODE_LENGTH) BASE.toDouble().pow(length / -2 + 2)
        else BASE.toDouble().pow(-3) / GRID_ROWS.toDouble().pow(length - PAIR_CODE_LENGTH)

    private fun normalizeLongitude(longitude: Double): Double {
        var lng = longitude
        while (lng < -180) lng += 360
        while (lng >= 180) lng -= 360
        return lng
    }

    /** Rounds away floating-point noise (6 decimals), then floors, as the reference code does. */
    private fun floorRounded(value: Double): Long = floor((value * 1e6).roundToLong() / 1e6).toLong()
}
