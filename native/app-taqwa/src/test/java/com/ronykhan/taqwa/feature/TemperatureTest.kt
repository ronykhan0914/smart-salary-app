package com.ronykhan.taqwa.feature

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemperatureTest {

    private val now = 1_800_000_000_000L
    private val minute = 60_000L
    private val hour = 60L * minute

    private fun reading(ageMs: Long, celsius: Double = 24.3,
                        lat: Double = 23.8103, lon: Double = 90.4125) =
        TemperatureReading(celsius, now - ageMs, lat, lon)

    // ---------- Open-Meteo JSON পাঠ ----------

    @Test
    fun `parses current temperature from open-meteo response`() {
        val json = """{"latitude":23.8125,"longitude":90.4375,
            "current_units":{"time":"iso8601","interval":"seconds",
            "temperature_2m":"°C"},
            "current":{"time":"2027-01-02T11:30","interval":900,
            "temperature_2m":24.3}}"""
        assertEquals(24.3, TemperatureLogic.parseOpenMeteo(json)!!, 0.0001)
    }

    @Test
    fun `parses negative and integer temperatures`() {
        assertEquals(-2.5, TemperatureLogic.parseOpenMeteo(
            """{"current":{"temperature_2m":-2.5}}""")!!, 0.0001)
        assertEquals(31.0, TemperatureLogic.parseOpenMeteo(
            """{"current":{"temperature_2m":31}}""")!!, 0.0001)
    }

    @Test
    fun `rejects missing malformed or wrong-unit responses`() {
        assertNull(TemperatureLogic.parseOpenMeteo("""{"current":{}}"""))
        assertNull(TemperatureLogic.parseOpenMeteo("not json"))
        assertNull(TemperatureLogic.parseOpenMeteo(
            """{"current":{"temperature_2m":null}}"""))
        // ফারেনহাইট একক হলে সেলসিয়াস বলে দেখানো যাবে না।
        assertNull(TemperatureLogic.parseOpenMeteo(
            """{"current_units":{"temperature_2m":"°F"},
               "current":{"temperature_2m":75.7}}"""))
        // hourly-র মান current বলে ধরা যাবে না।
        assertNull(TemperatureLogic.parseOpenMeteo(
            """{"hourly":{"temperature_2m":[24.3]}}"""))
    }

    @Test
    fun `rejects unrealistic temperatures`() {
        assertNull(TemperatureLogic.parseOpenMeteo(
            """{"current":{"temperature_2m":99.9}}"""))
        assertNull(TemperatureLogic.parseOpenMeteo(
            """{"current":{"temperature_2m":-80.0}}"""))
    }

    // ---------- পুরোনো চিহ্নের হিসাব ----------

    @Test
    fun `fresh reading has no age label`() {
        assertEquals("", TemperatureLogic.ageLabel(now - 5 * minute, now))
        assertEquals("", TemperatureLogic.ageLabel(now - 29 * minute, now))
    }

    @Test
    fun `stale reading shows clear bengali age label`() {
        assertEquals("৪৫ মিনিট আগের",
            TemperatureLogic.ageLabel(now - 45 * minute, now))
        assertEquals("৩ ঘণ্টা আগের",
            TemperatureLogic.ageLabel(now - 3 * hour - 20 * minute, now))
        assertEquals("২ দিন আগের",
            TemperatureLogic.ageLabel(now - 50 * hour, now))
    }

    @Test
    fun `display text shows temperature and stale mark`() {
        assertEquals("🌡 ২৪.৩°সে", TemperatureLogic.displayText(
            reading(10 * minute), now, 23.8103, 90.4125))
        assertEquals("🌡 ২৪.৩°সে (৩ ঘণ্টা আগের)",
            TemperatureLogic.displayText(
                reading(3 * hour), now, 23.8103, 90.4125))
    }

    @Test
    fun `no data or other place shows clear message not a guess`() {
        assertEquals("তাপমাত্রা পাওয়া যায়নি",
            TemperatureLogic.displayText(null, now, 23.8103, 90.4125))
        // ঢাকার মান চট্টগ্রামে দেখানো যাবে না।
        assertEquals("তাপমাত্রা পাওয়া যায়নি",
            TemperatureLogic.displayText(
                reading(5 * minute), now, 22.3569, 91.7832))
    }

    // ---------- হালনাগাদের ছন্দ ----------

    @Test
    fun `refresh only after thirty minutes or location change`() {
        assertFalse(TemperatureLogic.needsRefresh(
            reading(29 * minute), now, 23.8103, 90.4125))
        assertTrue(TemperatureLogic.needsRefresh(
            reading(30 * minute), now, 23.8103, 90.4125))
        assertTrue(TemperatureLogic.needsRefresh(
            reading(1 * minute), now, 22.3569, 91.7832))
        assertTrue(TemperatureLogic.needsRefresh(null, now, 23.8103, 90.4125))
    }

    @Test
    fun `celsius formatting uses bengali digits one decimal`() {
        assertEquals("২৪.৩", TemperatureLogic.formatCelsius(24.34))
        assertEquals("২৪.৪", TemperatureLogic.formatCelsius(24.36))
        assertEquals("-২.৫", TemperatureLogic.formatCelsius(-2.5))
        assertEquals("০.০", TemperatureLogic.formatCelsius(0.0))
    }
}
