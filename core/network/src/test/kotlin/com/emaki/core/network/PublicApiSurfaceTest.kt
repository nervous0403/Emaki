package com.emaki.core.network

import org.junit.Assert.assertTrue
import org.junit.Test

class PublicApiSurfaceTest {
    @Test
    fun rawResponseExposesOnlyJdkTypes() {
        val fieldTypes = RawResponse::class.java.declaredFields.filterNot { it.type.isPrimitive }
        val allowedPrefixes = listOf("java.", "kotlin.", "[B")
        val names = fieldTypes.map { it.type.name }
        assertTrue(
            "Unexpected RawResponse field types: $names",
            names.all { type -> allowedPrefixes.any { type.startsWith(it) } },
        )
    }

    @Test
    fun publicHttpApiNeverExposesOkHttpResponse() {
        val exposedTypes = buildList {
            addAll(RawResponse::class.java.declaredFields.map { it.type.name })
            addAll(
                HttpClient::class.java.declaredMethods.flatMap { method ->
                    listOf(method.returnType.name) + method.parameterTypes.map { it.name }
                },
            )
            addAll(RequestDiagnostic::class.java.declaredFields.map { it.type.name })
        }
        assertTrue(
            "OkHttp Response leaked in public API: $exposedTypes",
            exposedTypes.none { it == "okhttp3.Response" },
        )
    }
}
