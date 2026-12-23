package com.bgstudio.app.ui.editor

internal enum class ContinuousEditSource {
    ADJUST,
    CROP_GESTURE
}

/**
 * Pure, deterministic Undo/Redo stack with continuous gesture coalescing
 * so slider scrubs and pan/zoom drags collapse into single undoable checkpoints.
 */
internal class EditorUndoStack<T>(
    private val maxSteps: Int = 40,
    private val continuousCoalesceMs: Long = 450L
) {
    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()
    private var lastContinuousSource: ContinuousEditSource? = null
    private var lastContinuousEditMs: Long = 0L

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoSize: Int get() = undoStack.size
    val redoSize: Int get() = redoStack.size

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        lastContinuousSource = null
        lastContinuousEditMs = 0L
    }

    fun recordDiscrete(before: T, after: T): Boolean {
        lastContinuousSource = null
        lastContinuousEditMs = 0L
        if (before == after) return false
        pushUndo(before)
        return true
    }

    fun recordContinuous(
        source: ContinuousEditSource,
        before: T,
        after: T,
        nowMs: Long
    ): Boolean {
        if (before == after) return false
        val shouldPush = lastContinuousSource != source ||
            (nowMs - lastContinuousEditMs) > continuousCoalesceMs
        if (shouldPush) {
            pushUndo(before)
        }
        lastContinuousSource = source
        lastContinuousEditMs = nowMs
        return true
    }

    fun undo(current: T): T? {
        val prev = undoStack.removeLastOrNull() ?: return null
        lastContinuousSource = null
        lastContinuousEditMs = 0L
        redoStack.addLast(current)
        return prev
    }

    fun redo(current: T): T? {
        val next = redoStack.removeLastOrNull() ?: return null
        lastContinuousSource = null
        lastContinuousEditMs = 0L
        undoStack.addLast(current)
        return next
    }

    private fun pushUndo(snapshot: T) {
        if (undoStack.lastOrNull() == snapshot) return
        if (undoStack.size >= maxSteps) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
        redoStack.clear()
    }
}
