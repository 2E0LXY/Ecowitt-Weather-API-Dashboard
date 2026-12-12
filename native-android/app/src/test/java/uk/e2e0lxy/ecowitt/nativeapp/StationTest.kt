package uk.e2e0lxy.ecowitt.nativeapp
import org.junit.Assert.*
import org.junit.Test
class StationTest {
    @Test fun coordinatesAndDistance() {
        assertFalse(Coordinates(Double.NaN, 0.0).valid())
        assertFalse(Coordinates(91.0, 0.0).valid())
        assertEquals(0.0, distanceMiles(Coordinates(0.0,0.0), Coordinates(0.0,0.0)), 0.001)
        assertEquals(69.1, distanceMiles(Coordinates(0.0,0.0), Coordinates(0.0,1.0)), 0.2)
    }
    @Test fun credentialsValidation() {
        assertTrue(Credentials("test", "test", "AA:BB:CC:DD:EE:FF").valid())
        assertFalse(Credentials("", "test", "AA:BB:CC:DD:EE:FF").valid())
        assertFalse(Credentials("test", "test", "invalid").valid())
    }
}
