package ir.postyar.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteOptimizerTest {
    @Test
    fun coordinateValidationRejectsMissingAndOutOfRangeValues() {
        assertTrue(isValidCoordinate(35.7, 51.4))
        assertTrue(isValidCoordinate(-90.0, -180.0))
        assertTrue(isValidCoordinate(90.0, 180.0))
        assertFalse(isValidCoordinate(null, 51.4))
        assertFalse(isValidCoordinate(35.7, null))
        assertFalse(isValidCoordinate(91.0, 51.4))
        assertFalse(isValidCoordinate(35.7, 181.0))
        assertFalse(isValidCoordinate(Double.NaN, 51.4))
        assertFalse(isValidCoordinate(35.7, Double.POSITIVE_INFINITY))
    }

    @Test
    fun roadMatrixOptimizerReturnsEveryStopExactlyOnce() {
        val costs = arrayOf(
            doubleArrayOf(0.0, 8.0, 2.0, 9.0),
            doubleArrayOf(8.0, 0.0, 7.0, 3.0),
            doubleArrayOf(2.0, 7.0, 0.0, 6.0),
            doubleArrayOf(9.0, 3.0, 6.0, 0.0)
        )
        val route = optimizeRoadMatrix(costs, 3)
        assertEquals(3, route.size)
        assertEquals(setOf(0, 1, 2), route.toSet())
    }

    @Test
    fun roadMatrixOptimizerDoesNotIncreaseGreedyRouteCost() {
        val costs = arrayOf(
            doubleArrayOf(0.0, 4.0, 2.0, 9.0, 8.0),
            doubleArrayOf(4.0, 0.0, 8.0, 3.0, 7.0),
            doubleArrayOf(2.0, 8.0, 0.0, 6.0, 5.0),
            doubleArrayOf(9.0, 3.0, 6.0, 0.0, 2.0),
            doubleArrayOf(8.0, 7.0, 5.0, 2.0, 0.0)
        )
        val route = optimizeRoadMatrix(costs, 4)
        val greedy = mutableListOf<Int>()
        val remaining = (0 until 4).toMutableSet()
        var current = 0
        while (remaining.isNotEmpty()) {
            val next = remaining.minBy { costs[current][it + 1] }
            greedy.add(next)
            remaining.remove(next)
            current = next + 1
        }
        assertTrue(matrixRouteCost(costs, route) <= matrixRouteCost(costs, greedy) + 0.01)
    }

    @Test
    fun directDistanceFallbackKeepsAllStopsAndReturnsFiniteDistance() {
        val stops = listOf(
            point(1, 0.01, 0.01),
            point(2, 0.02, 0.02),
            point(3, 0.03, 0.01),
            point(4, 0.01, 0.03)
        )
        val route = optimizeOpenRoute(0.0, 0.0, stops)
        assertEquals(stops.map { it.delivery.id }.toSet(), route.map { it.delivery.id }.toSet())
        assertEquals(stops.size, route.size)
        assertTrue(routeDistance(0.0, 0.0, route).isFinite())
    }

    @Test
    fun distanceIsZeroForIdenticalCoordinates() {
        assertEquals(0.0, distanceMeters(35.0, 51.0, 35.0, 51.0), 0.0)
    }


    @Test
    fun routeStopLimitAcceptsNinetyNineAndRejectsOneHundred() {
        assertTrue(isValidRouteStopCount(1))
        assertTrue(isValidRouteStopCount(99))
        assertFalse(isValidRouteStopCount(100))
        assertFalse(isValidRouteStopCount(0))
    }

    @Test
    fun geocodeCacheKeyNormalizesWhitespaceAndCase() {
        assertEquals("address:خیابان آزادی تهران", geocodeCacheKey("  خیابان   آزادی تهران "))
        assertEquals(geocodeCacheKey("Tehran Main Street"), geocodeCacheKey("  TEHRAN   MAIN STREET "))
        assertEquals(null, geocodeCacheKey("   "))
    }

    @Test
    fun cachedCoordinateParserAcceptsOnlyValidCoordinatePairs() {
        assertEquals(35.7 to 51.4, parseCachedCoordinate("35.7,51.4"))
        assertEquals(null, parseCachedCoordinate(null))
        assertEquals(null, parseCachedCoordinate("35.7"))
        assertEquals(null, parseCachedCoordinate("91,51"))
        assertEquals(null, parseCachedCoordinate("NaN,51"))
        assertEquals(null, parseCachedCoordinate("35.7,Infinity"))
    }

    @Test
    fun roadMatrixOptimizerHandlesMaximumNinetyNineStopsExactlyOnce() {
        val stopCount = 99
        val costs = Array(stopCount + 1) { row ->
            DoubleArray(stopCount + 1) { column ->
                if (row == column) 0.0 else 1.0
            }
        }

        val route = optimizeRoadMatrix(costs, stopCount)

        assertEquals(stopCount, route.size)
        assertEquals((0 until stopCount).toSet(), route.toSet())
        assertEquals(stopCount, route.distinct().size)
        assertTrue(matrixRouteCost(costs, route).isFinite())
    }

    @Test
    fun roadGeometryParserReadsGeoJsonCoordinatesAsLatitudeLongitude() {
        val response = """{"code":"Ok","routes":[{"geometry":{"type":"LineString","coordinates":[[51.4,35.7],[51.5,35.8]]}}]}"""
        assertEquals(listOf(35.7 to 51.4, 35.8 to 51.5), parseRoadGeometry(response))
    }

    @Test
    fun roadGeometryParserRejectsInvalidCoordinatesAndMissingRoutes() {
        val invalid = """{"code":"Ok","routes":[{"geometry":{"type":"LineString","coordinates":[[181,35.7]]}}]}"""
        val missing = """{"code":"NoRoute","routes":[]}"""
        assertTrue(runCatching { parseRoadGeometry(invalid) }.isFailure)
        assertTrue(runCatching { parseRoadGeometry(missing) }.isFailure)
    }

    private fun point(id: Int, latitude: Double, longitude: Double) = RoutePoint(
        Delivery(
            id = id,
            recipient = "گیرنده $id",
            address = "آدرس $id",
            trackingCode = "TRACK$id",
            phone = "000"
        ),
        latitude,
        longitude
    )
}
