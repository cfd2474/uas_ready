package com.taksolutions.uasready.domain.model

import com.taksolutions.uasready.data.repository.ScenarioSimulator
import org.junit.Assert.*
import org.junit.Test

/** Chunk 15: before a GPS fix the location is unknown and never assessed (it used to be a fixed city). */
class NoGpsFixTest {

    @Test
    fun unknownLocationHasNoFixAndNoPlace() {
        val u = LocationInfo.unknown()
        assertFalse(u.hasFix)
        assertEquals("Acquiring GPS...", u.displayName) // Home card shows the coordinates line instead
        assertEquals("Searching for satellites...", u.formattedCoordinates)
        assertNull(u.nearestAirportIdent)
        assertNull(u.ctafFrequency)
        assertEquals("CTAF: no location yet", u.ctafDisplay) // was an invented "CTAF 122.800 MHz (Multicom/Unicom)"
        assertEquals("Waiting for GPS fix",
            com.taksolutions.uasready.ui.presentation.OverviewCardText.weather(null, null, awaitingLocation = true).secondary)
    }

    @Test
    fun onlyAGpsFixCountsAsAFix() {
        assertTrue(LocationInfo(latitude = 34.0, longitude = -117.0, isGpsDerived = true).hasFix)
        // The scenario/demo point is for simulations only and must never pass as a real fix.
        assertFalse(ScenarioSimulator.DEMO_LOCATION.hasFix)
        assertEquals("Demo location", ScenarioSimulator.DEMO_LOCATION.displayName)
    }
}
