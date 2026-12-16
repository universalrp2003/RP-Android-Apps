package com.universalrp.smartgallery

import org.junit.*

class AdjustTest {
    @Test fun nonDestructiveDefaults() {
        val original = Adjust()
        val changed = original.copy(square = true, light = 50f)
        Assert.assertFalse(original.square)
        Assert.assertEquals(0f, original.light, 0f)
        Assert.assertTrue(changed.square)
    }
}
