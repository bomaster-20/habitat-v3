package com.habitat.companion.v3.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HabitatInfoTest {
    @Test
    fun constants_matchSlice5bIdentity() {
        assertEquals("com.habitat.companion.v3", HabitatInfo.PACKAGE_ID)
        assertEquals(5, HabitatInfo.SLICE)
        assertEquals("Habitat Companion V3", HabitatInfo.APP_NAME)
        assertEquals("0.7.0-slice5b", HabitatInfo.VERSION_LABEL)
    }
}
