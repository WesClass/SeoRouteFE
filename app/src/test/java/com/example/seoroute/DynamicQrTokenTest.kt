package com.example.seoroute

import com.example.seoroute.network.SeoRouteApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rotating ticket QR must match the backend exactly, or every ticket is rejected at the gate.
 * The fixture below is shared with the backend test `matches_android_qr_fixture`
 * (backendWesclass/src/services/tickets.rs): both sides must produce the same code.
 */
class DynamicQrTokenTest {
    private val ticketId = "00000000-0000-0000-0000-000000000000"
    private val secret = "seoroute-test-secret"
    private val fixtureUnix = 1_764_000_000L // counter 117600000 at a 15 s period
    private val fixtureCode = "6ca934d09b5c5647ec8c50543bc76c89fd6540c69fe4d4909b8c4858766f569f"

    private fun tokenAt(unixSeconds: Long) =
        SeoRouteApiClient.generateDynamicQrToken(ticketId, secret, periodSecs = 15L, unixTimeSeconds = unixSeconds)

    @Test
    fun matchesBackendFixture() {
        assertEquals("$ticketId:$fixtureCode", tokenAt(fixtureUnix))
    }

    @Test
    fun sameCodeForTheWholeWindowThenRotates() {
        assertEquals(tokenAt(fixtureUnix), tokenAt(fixtureUnix + 14))
        assertNotEquals(tokenAt(fixtureUnix), tokenAt(fixtureUnix + 15))
    }

    @Test
    fun codeIsLowercaseHexOf64Characters() {
        val code = tokenAt(fixtureUnix + 15).substringAfter(':')
        assertEquals(64, code.length)
        assertTrue(code.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun phoneClockFiveMinutesBehindFollowsServer() {
        val serverNow = fixtureUnix
        val phoneNow = serverNow - 300
        val skew = SeoRouteApiClient.qrClockSkewSeconds(serverNow / 15, 15L, phoneNow)
        assertEquals(300L, skew)
        assertEquals(tokenAt(serverNow), tokenAt(phoneNow + skew))
    }

    @Test
    fun smallOrUnknownSkewIsIgnored() {
        // Within one window the gate accepts the code anyway, so the phone clock is used as is.
        assertEquals(0L, SeoRouteApiClient.qrClockSkewSeconds(fixtureUnix / 15, 15L, fixtureUnix + 15))
        assertEquals(0L, SeoRouteApiClient.qrClockSkewSeconds(fixtureUnix / 15, 15L, fixtureUnix - 14))
        assertEquals(0L, SeoRouteApiClient.qrClockSkewSeconds(0L, 15L, fixtureUnix))
    }
}
