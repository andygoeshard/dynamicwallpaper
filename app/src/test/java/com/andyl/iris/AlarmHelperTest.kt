package com.andyl.iris

import com.andyl.iris.domain.helper.AlarmHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlarmHelperTest {

    @Test
    fun baseFixedTimeStripsTargetSuffix() {
        assertEquals("10:30", AlarmHelper.baseFixedTime("10:30"))
        assertEquals("10:30", AlarmHelper.baseFixedTime("10:30-1"))
        assertEquals("10:30", AlarmHelper.baseFixedTime("10:30-2"))
    }

    @Test
    fun fixedTimePartsParsesAndValidates() {
        assertEquals(10 to 30, AlarmHelper.fixedTimeParts("10:30-2"))
        assertEquals(0 to 0, AlarmHelper.fixedTimeParts("00:00"))
        assertEquals(23 to 59, AlarmHelper.fixedTimeParts("23:59"))
        assertNull(AlarmHelper.fixedTimeParts("24:00"))
        assertNull(AlarmHelper.fixedTimeParts("10:60"))
        assertNull(AlarmHelper.fixedTimeParts("bad"))
    }

    @Test
    fun requestCodeIsStablePerPackAndTime() {
        val a = AlarmHelper.requestCodeFor("pack-a", "10:00")
        assertEquals(a, AlarmHelper.requestCodeFor("pack-a", "10:00"))
        assertNotEquals(a, AlarmHelper.requestCodeFor("pack-b", "10:00"))
        assertNotEquals(a, AlarmHelper.requestCodeFor("pack-a", "11:00"))
    }
}
