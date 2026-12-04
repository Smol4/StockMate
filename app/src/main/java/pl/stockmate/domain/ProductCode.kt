package pl.stockmate.domain

fun normalizeProductCode(raw: String): String? =
    raw.trim().takeIf { it.isNotEmpty() && it.length <= 512 && it.none(Char::isISOControl) }
