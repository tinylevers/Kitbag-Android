package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PlaceCandidateTests {
    private fun candidate(
        name: String?,
        locality: String? = null,
        area: String? = null,
        country: String? = null,
        lat: Double = 43.07,
        lon: Double = -89.4,
    ): PlaceCandidate = PlaceCandidate(
        name = name,
        locality = locality,
        administrativeArea = area,
        country = country,
        latitude = lat,
        longitude = lon,
    )

    @Test
    fun aCityIsNamedAndLocatedByItsRegionAndCountry() {
        val place = Place.make(candidate("Madison", locality = "Madison", area = "WI", country = "United States"))
        assertNotNull(place)
        assertEquals("Madison", place!!.name)
        assertEquals("WI, United States", place.detail)
        assertEquals(43.07, place.latitude)
    }

    @Test
    fun aCampusKeepsItsNameAndSaysWhichCityItIsIn() {
        val place = Place.make(
            candidate("University of Wisconsin–Madison", locality = "Madison", area = "WI", country = "United States"),
        )
        assertNotNull(place)
        assertEquals("University of Wisconsin–Madison", place!!.name)
        assertEquals("Madison, WI, United States", place.detail)
    }

    @Test
    fun withoutANameTheCityIsUsed() {
        val place = Place.make(candidate(null, locality = "Sendai", area = "Miyagi", country = "Japan"))
        assertNotNull(place)
        assertEquals("Sendai", place!!.name)
        assertEquals("Miyagi, Japan", place.detail)
        val blank = Place.make(candidate("  ", locality = "Sendai"))
        assertEquals("Sendai", blank?.name)
    }

    @Test
    fun anythingWithoutAUsableNameOrPositionIsDropped() {
        assertNull(Place.make(candidate(null)))
        assertNull(Place.make(candidate("")))
        assertNull(Place.make(candidate("X", lat = 91.0)))
        assertNull(Place.make(candidate("X", lon = -181.0)))
        assertNull(Place.make(candidate("X", lat = Double.NaN)))
        assertNull(Place.make(candidate("X", lon = Double.POSITIVE_INFINITY)))
    }

    @Test
    fun theSameRegionIsNotRepeatedInTheDetail() {
        val place = Place.make(candidate("Tokyo", locality = "Tokyo", area = "Tokyo", country = "Japan"))
        assertEquals("Japan", place?.detail)
    }

    @Test
    fun listsKeepTheOrderAndDropRepeatsAndStopAtTheLimit() {
        val results = Place.results(
            candidates = listOf(
                candidate("Madison", locality = "Madison", area = "WI", country = "US", lat = 43.07, lon = -89.40),
                candidate("Madison", locality = "Madison", area = "WI", country = "US", lat = 43.08, lon = -89.38),
                candidate("Madison", locality = "Madison", area = "AL", country = "US", lat = 34.7, lon = -86.7),
                candidate(null),
                candidate("Madison", locality = "Madison", area = "WI", country = "United States", lat = 43.071, lon = -89.401),
                candidate("Madison Heights", locality = "Madison Heights", area = "MI", country = "US", lat = 42.5, lon = -83.1),
            ),
            limit = 3,
        )
        assertEquals(listOf("Madison", "Madison", "Madison Heights"), results.map { it.name })
        assertEquals(listOf("WI, US", "AL, US", "MI, US"), results.map { it.detail })
    }
}
