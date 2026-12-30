package com.woocommerce.android.ui.login

internal fun String.sanitizeDisplayIdentifier(): String = filterNot { ch ->
    ch.isISOControl() || ch in UNSAFE_DISPLAY_CHARS
}.trim()

internal fun String.isolateLtr(): String = "\u2066${sanitizeDisplayIdentifier()}\u2069"

private val UNSAFE_DISPLAY_CHARS = setOf(
    '\u061C',
    '\u200E',
    '\u200F',
    '\u202A',
    '\u202B',
    '\u202C',
    '\u202D',
    '\u202E',
    '\u2066',
    '\u2067',
    '\u2068',
    '\u2069',
    '\u2028',
    '\u2029',
)
