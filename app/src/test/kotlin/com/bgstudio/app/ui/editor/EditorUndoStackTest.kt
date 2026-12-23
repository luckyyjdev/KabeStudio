package com.bgstudio.app.ui.editor

import com.bgstudio.app.domain.AdjustmentParams
import com.bgstudio.app.domain.CropParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorUndoStackTest {

    @Test
    fun discreteEdits_undoAndRedoRoundTrip() {
        val stack = EditorUndoStack<EditorSnapshot>(maxSteps = 40, continuousCoalesceMs = 450L)
        val s0 = EditorSnapshot(AdjustmentParams(), CropParams(), null)
        val s1 = EditorSnapshot(AdjustmentParams(dimAlpha = 0.3f), CropParams(), null)
        val s2 = EditorSnapshot(AdjustmentParams(dimAlpha = 0.3f), CropParams(rotationDegrees = 90), null)

        assertFalse(stack.recordDiscrete(s0, s0))
        assertTrue(stack.recordDiscrete(s0, s1))
        assertTrue(stack.recordDiscrete(s1, s2))
        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)

        val afterUndo1 = stack.undo(s2)
        assertEquals(s1, afterUndo1)
        assertTrue(stack.canRedo)

        val afterUndo2 = stack.undo(s1)
        assertEquals(s0, afterUndo2)
        assertFalse(stack.canUndo)
        assertNull(stack.undo(s0))

        assertEquals(s1, stack.redo(s0))
        assertEquals(s2, stack.redo(s1))
        assertFalse(stack.canRedo)
    }

    @Test
    fun continuousEdits_coalesceWithinWindowAndSplitAcrossSourcesOrTimeouts() {
        val stack = EditorUndoStack<EditorSnapshot>(maxSteps = 40, continuousCoalesceMs = 450L)
        val s0 = EditorSnapshot(AdjustmentParams(brightness = 0f), CropParams(), null)
        val s1 = EditorSnapshot(AdjustmentParams(brightness = 0.1f), CropParams(), null)
        val s2 = EditorSnapshot(AdjustmentParams(brightness = 0.2f), CropParams(), null)
        val s3 = EditorSnapshot(AdjustmentParams(brightness = 0.2f), CropParams(scale = 1.5f), null)
        val s4 = EditorSnapshot(AdjustmentParams(brightness = 0.2f), CropParams(scale = 2.0f), null)

        // Rapid slider updates within 450ms collapse into one undo step pointing back to s0
        assertTrue(stack.recordContinuous(ContinuousEditSource.ADJUST, s0, s1, nowMs = 1000L))
        assertTrue(stack.recordContinuous(ContinuousEditSource.ADJUST, s1, s2, nowMs = 1200L))
        assertEquals(1, stack.undoSize)

        // Switching to CROP_GESTURE opens a new undo checkpoint at s2
        assertTrue(stack.recordContinuous(ContinuousEditSource.CROP_GESTURE, s2, s3, nowMs = 1300L))
        assertEquals(2, stack.undoSize)

        // After timeout (>450ms), another CROP_GESTURE creates a fresh checkpoint at s3
        assertTrue(stack.recordContinuous(ContinuousEditSource.CROP_GESTURE, s3, s4, nowMs = 2000L))
        assertEquals(3, stack.undoSize)

        assertEquals(s3, stack.undo(s4))
        assertEquals(s2, stack.undo(s3))
        assertEquals(s0, stack.undo(s2))
    }

    @Test
    fun maxStepsCap_evictsOldestAndNewEditClearsRedo() {
        val stack = EditorUndoStack<Int>(maxSteps = 3)
        stack.recordDiscrete(0, 1)
        stack.recordDiscrete(1, 2)
        stack.recordDiscrete(2, 3)
        stack.recordDiscrete(3, 4)

        assertEquals(3, stack.undoSize)
        assertEquals(3, stack.undo(4))
        assertTrue(stack.canRedo)

        // New edit after undo clears redo branch
        stack.recordDiscrete(3, 99)
        assertFalse(stack.canRedo)
        assertEquals(3, stack.undo(99))
        assertEquals(2, stack.undo(3))
        assertEquals(1, stack.undo(2))
        assertNull(stack.undo(1))
    }
}
