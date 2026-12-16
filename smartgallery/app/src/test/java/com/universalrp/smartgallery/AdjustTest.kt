package com.universalrp.smartgallery

import org.junit.*

class AdjustTest {
    @Test fun deletionKeepsViewerInCollection() {
        val album = listOf("first", "middle", "last")
        Assert.assertEquals("middle", album.neighbourAfterRemoval(0))
        Assert.assertEquals("last", album.neighbourAfterRemoval(1))
        Assert.assertEquals("middle", album.neighbourAfterRemoval(2))
        Assert.assertNull(listOf("only").neighbourAfterRemoval(0))
    }
    @Test fun nonDestructiveDefaults() {
        val original = Adjust()
        val changed = original.copy(square = true, light = 50f)
        Assert.assertFalse(original.square)
        Assert.assertEquals(0f, original.light, 0f)
        Assert.assertTrue(changed.square)
    }
}
