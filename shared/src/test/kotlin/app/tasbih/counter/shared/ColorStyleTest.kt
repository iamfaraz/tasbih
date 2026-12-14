package app.tasbih.counter.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorStyleTest {
    @Test
    fun materialYouIsTheDefault() {
        assertEquals(ColorStyle.MATERIAL_YOU, Settings().colorStyle)
        assertEquals(ColorStyle.MATERIAL_YOU, ColorStyle.parse(null))
    }

    @Test
    fun readsASavedStyle() {
        assertEquals(ColorStyle.APP, ColorStyle.parse("APP"))
        assertEquals(ColorStyle.MATERIAL_YOU, ColorStyle.parse("MATERIAL_YOU"))
    }

    @Test
    fun anUnknownStyleFallsBackToMaterialYou() {
        assertEquals(ColorStyle.MATERIAL_YOU, ColorStyle.parse("garbage"))
        assertEquals(ColorStyle.MATERIAL_YOU, ColorStyle.parse(""))
    }

    @Test
    fun dynamicColourOnlyWhenChosenAndAvailable() {
        assertTrue(ColorStyle.MATERIAL_YOU.usesDynamicColor(available = true))
        assertFalse(ColorStyle.MATERIAL_YOU.usesDynamicColor(available = false))
        assertFalse(ColorStyle.APP.usesDynamicColor(available = true))
        assertFalse(ColorStyle.APP.usesDynamicColor(available = false))
    }

    @Test
    fun otherSettingChangesKeepTheStyle() {
        val chosen = Settings(colorStyle = ColorStyle.APP)
        assertEquals(ColorStyle.APP, chosen.useSingle(Tasbih.SALAWAT).colorStyle)
        assertEquals(ColorStyle.APP, chosen.addCustom("Ya Latif").colorStyle)
    }
}
