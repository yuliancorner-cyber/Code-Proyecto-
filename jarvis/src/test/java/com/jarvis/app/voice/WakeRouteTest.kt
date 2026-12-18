package com.jarvis.app.voice

import org.junit.Assert.assertEquals
import org.junit.Test

/** Como se muestra JARVIS al oir "Hey Jarvis", segun los permisos. */
class WakeRouteTest {

    private fun route(locked: Boolean = false, overlay: Boolean = true, xiaomi: Boolean? = null, fullScreen: Boolean = true, failures: Int = 0) =
        WakeRoute.choose(locked, overlay, xiaomi, fullScreen, failures)

    @Test
    fun `unlocked with permission opens the window`() {
        assertEquals(WakeRoute.WINDOW, route())
        assertEquals(WakeRoute.WINDOW, route(xiaomi = true))
    }

    @Test
    fun `locked opens over the lock screen if allowed`() {
        assertEquals(WakeRoute.OVER_LOCK_SCREEN, route(locked = true, overlay = false))
        assertEquals(WakeRoute.VOICE_ONLY, route(locked = true, fullScreen = false))
    }

    @Test
    fun `when the window can't open it goes straight to voice, so your command isn't lost`() {
        assertEquals(WakeRoute.VOICE_ONLY, route(overlay = false))
        assertEquals(WakeRoute.VOICE_ONLY, route(xiaomi = false))
        assertEquals(WakeRoute.VOICE_ONLY, route(locked = true, xiaomi = false))
        assertEquals(WakeRoute.WINDOW, route(failures = 1))
        assertEquals(WakeRoute.VOICE_ONLY, route(failures = WakeRoute.MAX_FAILURES))
    }
}
