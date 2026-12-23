package com.iosphone.app.util

import kotlin.coroutines.cancellation.CancellationException

suspend inline fun <T> safely(block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}
