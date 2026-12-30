package com.woocommerce.android.ui.login

internal fun String.sanitizeDisplayIdentifier(): String = filterNot { ch ->
    ch.isISOControl() || ch in UNSAFE_DISPLAY_CHARS
}.trim()

internal fun String.isolateLtr(): String = "\u2066${sanitizeDisplayIdentifier()}\u2069"

/**
 * Host, non-default port and path of a site URL that `QrLoginPayloadParser` already normalized. The host is
 * in punycode and the path is percent-encoded, so lookalike and invisible characters show up.
 */
internal fun String.toDisplaySiteAddress(): String = substringAfter("://")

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
