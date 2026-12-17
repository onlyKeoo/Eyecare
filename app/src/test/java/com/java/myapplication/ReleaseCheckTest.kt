package com.java.myapplication

import com.java.myapplication.data.ReleaseCheckResult
import com.java.myapplication.data.checkLatestRelease
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseCheckTest {
    @Test
    fun `compares version parts as numbers and accepts tag prefix`() = runBlocking {
        assertEquals(ReleaseCheckResult.Newer("2.10.0"), check("2.9.0", "v2.10.0"))
        assertEquals(ReleaseCheckResult.Newer("3.0.0"), check("2.20.10", "3.0.0"))
        assertEquals(ReleaseCheckResult.Newer("2.10.12"), check("2.10.2", "V2.10.12"))
    }

    @Test
    fun `equal or older releases do not offer an update`() = runBlocking {
        assertEquals(ReleaseCheckResult.NoUpdate, check("2.10.1", "v2.10.1"))
        assertEquals(ReleaseCheckResult.NoUpdate, check("2.10.1", "v2.9.9"))
    }

    @Test
    fun `missing malformed prerelease and oversized versions do not claim success`() = runBlocking {
        for (tag in listOf(null, "latest", "v3.0", "v3.0.0-rc1", "v3.01.0", "v2147483648.0.0")) {
            assertEquals("tag=$tag", ReleaseCheckResult.Unavailable, check("2.10.1", tag))
        }
    }

    @Test
    fun `unknown installed version does not send a request`() = runBlocking {
        assertEquals(ReleaseCheckResult.Unavailable, checkLatestRelease("未知", 1_000) {
            error("未知版本不需要联网")
        })
    }

    @Test
    fun `total deadline stops waiting for an unresponsive request`() = runBlocking {
        assertEquals(ReleaseCheckResult.TimedOut, checkLatestRelease("2.10.1", 50) {
            awaitCancellation()
        })
    }

    @Test
    fun `socket timeout and other network failure are distinct`() = runBlocking {
        assertEquals(ReleaseCheckResult.TimedOut, checkLatestRelease("2.10.1", 1_000) {
            throw SocketTimeoutException()
        })
        assertEquals(ReleaseCheckResult.Unavailable, checkLatestRelease("2.10.1", 1_000) {
            throw IOException()
        })
    }

    @Test
    fun `leaving the page cancels the check rather than returning a result`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var cancellationPropagated = false
        val check = launch {
            try {
                checkLatestRelease("2.10.1", 5_000) {
                    started.complete(Unit)
                    awaitCancellation()
                }
                error("取消后不应返回检查结果")
            } catch (_: CancellationException) {
                cancellationPropagated = true
            }
        }
        started.await()
        check.cancel()
        check.join()
        assertTrue(cancellationPropagated)
    }

    private suspend fun check(installed: String, tag: String?): ReleaseCheckResult =
        checkLatestRelease(installed, 1_000) { tag }
}
