package com.universalrp.smartgallery

import org.junit.*

class AdjustTest {
    @Test fun undoAndRedo() {
        val history=History()
        var adjustment by history
        adjustment=adjustment.copy(turns=1)
        adjustment=adjustment.copy(flip=true)
        history.undo()
        Assert.assertFalse(adjustment.flip)
        Assert.assertEquals(1,adjustment.turns)
        history.redo()
        Assert.assertTrue(adjustment.flip)
    }
    @Test fun retentionUsesBinTimeOnly() {
        val day = 86400000L
        Assert.assertFalse(due(0, 7, 200*day))
        Assert.assertFalse(due(day, 0, 200*day))
        Assert.assertFalse(due(day, 7, 8*day-1))
        Assert.assertTrue(due(day, 7, 8*day))
        Assert.assertTrue(validSegment("My photos"))
        Assert.assertFalse(validSegment("../escape"))
    }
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
