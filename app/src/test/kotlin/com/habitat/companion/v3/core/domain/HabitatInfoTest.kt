package com.habitat.companion.v3.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HabitatInfoTest {
    @Test
    fun constants_matchSlice6Rc1Identity() {
        assertEquals("com.habitat.companion.v3", HabitatInfo.PACKAGE_ID)
        assertEquals(6, HabitatInfo.SLICE)
        assertEquals("Habitat Companion V3", HabitatInfo.APP_NAME)
        assertEquals("1.0.0-rc1", HabitatInfo.VERSION_LABEL)
    }
}
