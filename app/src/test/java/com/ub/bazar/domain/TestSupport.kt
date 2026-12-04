package com.ub.bazar.domain

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

/**
 * Runs a suspend function to completion on the test thread. The fakes used in these tests never really
 * suspend, so the block finishes before startCoroutine returns. No coroutine library is needed.
 */
fun <T> runSuspend(block: suspend () -> T): T {
    var outcome: Result<T>? = null
    block.startCoroutine(Continuation(EmptyCoroutineContext) { outcome = it })
    return (outcome ?: error("The test block suspended; fakes must not suspend")).getOrThrow()
}
