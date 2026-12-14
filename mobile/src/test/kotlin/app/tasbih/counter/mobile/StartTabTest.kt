package app.tasbih.counter.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class StartTabTest {
    @Test
    fun opensOnTheChosenTab() {
        assertEquals(Tab.PRAYER, chooseStartTab(requested = null, preferred = Tab.PRAYER))
        assertEquals(Tab.TASBIH, chooseStartTab(requested = null, preferred = Tab.TASBIH))
    }

    @Test
    fun aNotificationsTabWins() {
        assertEquals(Tab.PRAYER, chooseStartTab(Tab.PRAYER.name, preferred = Tab.TASBIH))
        assertEquals(Tab.SETTINGS, chooseStartTab(Tab.SETTINGS.name, preferred = Tab.PRAYER))
    }

    @Test
    fun anUnknownRequestFallsBackToTheChosenTab() {
        assertEquals(Tab.PRAYER, chooseStartTab("NOPE", preferred = Tab.PRAYER))
    }

    @Test
    fun savedValuesOutsideTheChoicesFallBackToTasbih() {
        assertEquals(Tab.TASBIH, parseStartTab(null))
        assertEquals(Tab.TASBIH, parseStartTab("garbage"))
        assertEquals(Tab.TASBIH, parseStartTab(Tab.SETTINGS.name))
        assertEquals(Tab.PRAYER, parseStartTab(Tab.PRAYER.name))
    }
}
