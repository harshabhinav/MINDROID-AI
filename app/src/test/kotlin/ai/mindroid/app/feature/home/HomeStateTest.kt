package ai.mindroid.app.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HomeStateTest {

    @Test
    fun `dayparts split the day at the expected hours`() {
        assertEquals(Daypart.Night, Daypart.at(4))
        assertEquals(Daypart.Morning, Daypart.at(5))
        assertEquals(Daypart.Morning, Daypart.at(11))
        assertEquals(Daypart.Afternoon, Daypart.at(12))
        assertEquals(Daypart.Afternoon, Daypart.at(16))
        assertEquals(Daypart.Evening, Daypart.at(17))
        assertEquals(Daypart.Evening, Daypart.at(21))
        assertEquals(Daypart.Night, Daypart.at(22))
        assertEquals(Daypart.Night, Daypart.at(0))
    }

    @Test
    fun `every day shows the right number of distinct suggestions`() {
        for (daypart in Daypart.entries) {
            for (day in 1..366) {
                val suggestions = SuggestionCatalog.forDay(daypart, day)
                assertEquals(SuggestionCatalog.VISIBLE_COUNT, suggestions.size)
                assertEquals(SuggestionCatalog.VISIBLE_COUNT, suggestions.toSet().size)
            }
        }
    }

    @Test
    fun `suggestions change from one day to the next`() {
        assertNotEquals(
            SuggestionCatalog.forDay(Daypart.Evening, 10),
            SuggestionCatalog.forDay(Daypart.Evening, 11),
        )
    }

    @Test
    fun `suggestions are stable within a day`() {
        assertEquals(
            SuggestionCatalog.forDay(Daypart.Morning, 200),
            SuggestionCatalog.forDay(Daypart.Morning, 200),
        )
    }
}
