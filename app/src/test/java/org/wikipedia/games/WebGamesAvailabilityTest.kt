package org.wikipedia.games

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebGamesAvailabilityTest {

    @Test
    fun `games are disabled without a remote config`() {
        assertFalse(WebGamesAvailability.isEnabledFor(forced = null, remoteEnabled = false, versionSupported = true))
    }

    @Test
    fun `games require an explicit remote true`() {
        assertFalse(WebGamesAvailability.isEnabledFor(forced = null, remoteEnabled = false, versionSupported = true))
        assertTrue(WebGamesAvailability.isEnabledFor(forced = null, remoteEnabled = true, versionSupported = true))
    }

    @Test
    fun `developer override takes precedence`() {
        assertTrue(WebGamesAvailability.isEnabledFor(forced = true, remoteEnabled = false, versionSupported = false))
        assertFalse(WebGamesAvailability.isEnabledFor(forced = false, remoteEnabled = true, versionSupported = true))
    }

    @Test
    fun `minimum version still applies when enabled`() {
        assertFalse(WebGamesAvailability.isEnabledFor(forced = null, remoteEnabled = true, versionSupported = false))
        assertTrue(WebGamesAvailability.isEnabledFor(forced = null, remoteEnabled = true, versionSupported = true))
    }
}
