package com.universalrp.rpastrology.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinateParserTest {

    private fun assertPair(text: String, lat: Double, lon: Double) {
        val parsed = CoordinateParser.parse(text)
        assertEquals("parse($text)", lat, parsed!!.lat, 1e-6)
        assertEquals("parse($text)", lon, parsed.lon, 1e-6)
    }

    @Test
    fun plainPair() {
        assertPair("10.7236858, 77.8915704", 10.7236858, 77.8915704)
    }

    @Test
    fun plainPairInsideMapsShareText() {
        assertPair(
            "Pallapatti\n10.7236858, 77.8915704\nhttps://maps.app.goo.gl/abcXYZ123",
            10.7236858, 77.8915704
        )
    }

    @Test
    fun geoUri() {
        assertPair("geo:10.7236858,77.8915704?z=17", 10.7236858, 77.8915704)
    }

    @Test
    fun mapsAtUrl() {
        assertPair(
            "https://www.google.com/maps/@10.7236858,77.8915704,17z",
            10.7236858, 77.8915704
        )
    }

    @Test
    fun mapsQueryParam() {
        assertPair(
            "https://www.google.com/maps?q=10.7236858,77.8915704",
            10.7236858, 77.8915704
        )
        assertPair(
            "https://www.google.com/maps?q=10.7236858%2C77.8915704",
            10.7236858, 77.8915704
        )
        assertPair(
            "https://maps.google.com/?ll=10.7236858,77.8915704",
            10.7236858, 77.8915704
        )
    }

    @Test
    fun dms() {
        // Pallapatti Maps pin in DMS: 10°43'25.3"N 77°53'30.1"E
        assertPair("10°43'25.3\"N 77°53'30.1\"E", 10.723694444444444, 77.89169444444445)
    }

    @Test
    fun decimalDegreesWithHemisphere() {
        assertPair("10.7237° N, 77.8917° E", 10.7237, 77.8917)
        assertPair("33.8688° S, 151.2093° E", -33.8688, 151.2093)
    }

    @Test
    fun spaceSeparatedFallback() {
        assertPair("10.7236858 77.8915704", 10.7236858, 77.8915704)
    }

    @Test
    fun invalidInputsReturnNull() {
        assertNull(CoordinateParser.parse(""))
        assertNull(CoordinateParser.parse("Pallapatti, Tamil Nadu"))
        assertNull(CoordinateParser.parse("no numbers here"))
        assertNull(CoordinateParser.parse("95.0, 77.0"))
        assertNull(CoordinateParser.parse("10.0, 200.0"))
    }

    @Test
    fun formatTrimsZeros() {
        assertEquals("10.7236858", CoordinateParser.format(10.7236858))
        assertEquals("77.5", CoordinateParser.format(77.5))
        assertEquals("77.8915704", CoordinateParser.format(77.8915704))
        assertEquals("0", CoordinateParser.format(-0.00000001))
        assertEquals("-33.8688", CoordinateParser.format(-33.8688))
    }
}
