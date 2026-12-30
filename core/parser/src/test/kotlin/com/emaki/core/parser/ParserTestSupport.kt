package com.emaki.core.parser

internal fun readFixture(name: String): String =
    requireNotNull(object {}.javaClass.getResourceAsStream("/fixtures/$name")) { "Missing fixture: $name" }
        .use { stream -> stream.reader(Charsets.UTF_8).readText() }

internal fun <T> ParseResult<T>.successValue(): T = when (this) {
    is ParseResult.Success -> value
    else -> throw AssertionError("Expected Success but was $this")
}

internal fun <T> ParseResult<T>.failureValue(): ParseResult.Failure = when (this) {
    is ParseResult.Failure -> this
    else -> throw AssertionError("Expected Failure but was $this")
}

internal fun <T> ParseResult<T>.restrictedValue(): ParseResult.Restricted = when (this) {
    is ParseResult.Restricted -> this
    else -> throw AssertionError("Expected Restricted but was $this")
}
