package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng

/** Kinds of local places people save. [code] is what goes in the SMS. */
enum class PlaceKind(val code: String, val label: String) {
    STAGE("stage", "Boda stage"),
    LANDMARK("landmark", "Landmark"),
    ESTATE("estate", "Estate / area"),
    BUILDING("building", "Building"),
    SHOP("shop", "Shop / market"),
    OTHER("other", "Other");

    companion object {
        fun fromCode(code: String?): PlaceKind = entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: OTHER
    }
}

/** A place as shared between phones. */
data class SharedPlace(val name: String, val kind: PlaceKind, val point: LatLng, val note: String = "")

/**
 * The place SMS format, readable by people without the app too:
 *
 * ```
 * PLACE
 * Name: Free Area Stage
 * Kind: stage
 * At: 6GFRP448+98
 * Note: Opposite the church
 * ```
 */
object PlaceSms {

    const val PREFIX = "PLACE"
    private const val NAME = "Name:"
    private const val KIND = "Kind:"
    private const val AT = "At:"
    private const val NOTE = "Note:"

    fun encode(place: SharedPlace): String = buildString {
        append(PREFIX)
        append('\n').append(NAME).append(' ').append(place.name.oneLine())
        append('\n').append(KIND).append(' ').append(place.kind.code)
        append('\n').append(AT).append(' ').append(PlusCode.encode(place.point, 11))
        if (place.note.isNotBlank()) append('\n').append(NOTE).append(' ').append(place.note.oneLine())
    }

    fun isPlace(body: String): Boolean {
        val lines = body.trim().lines()
        return lines.firstOrNull()?.trim().equals(PREFIX, ignoreCase = true) && lines.any { it.trim().startsWith(AT) }
    }

    fun parse(body: String): SharedPlace? {
        if (!isPlace(body)) return null
        val lines = body.lines().map { it.trim() }
        fun valueOf(label: String) = lines.firstOrNull { it.startsWith(label, ignoreCase = true) }?.substring(label.length)?.trim().orEmpty()
        val at = valueOf(AT)
        val point = LatLng.parse(at) ?: PlusCode.toLatLng(at) ?: return null
        val name = valueOf(NAME).ifBlank { return null }
        return SharedPlace(name, PlaceKind.fromCode(valueOf(KIND)), point, valueOf(NOTE))
    }

    private fun String.oneLine() = replace('\n', ' ').trim()
}
