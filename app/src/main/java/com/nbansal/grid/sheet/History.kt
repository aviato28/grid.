package com.nbansal.grid.sheet

const val HISTORY_LIMIT = 50
const val COALESCE_MS = 1000L

/** Undo/redo stacks of snapshots. Not thread safe: use from the main thread. */
class History<T>(private val clock: () -> Long, private val limit: Int = HISTORY_LIMIT) {
    private val undos = ArrayDeque<T>()
    private val redos = ArrayDeque<T>()
    private var lastKey: String? = null
    private var lastAt = 0L

    val canUndo get() = undos.isNotEmpty()
    val canRedo get() = redos.isNotEmpty()

    /** Call after a change, with the state from before it. Same [key] within [COALESCE_MS] stays one step. */
    fun record(before: T, key: String? = null) {
        val now = clock()
        val merge = key != null && key == lastKey && now - lastAt <= COALESCE_MS && undos.isNotEmpty()
        if (!merge) {
            undos.addLast(before)
            if (undos.size > limit) undos.removeFirst()
        }
        redos.clear()
        lastKey = key
        lastAt = now
    }

    fun undo(current: T): T? = step(undos, redos, current)
    fun redo(current: T): T? = step(redos, undos, current)

    private fun step(from: ArrayDeque<T>, to: ArrayDeque<T>, current: T): T? {
        val s = from.removeLastOrNull() ?: return null
        to.addLast(current)
        lastKey = null
        return s
    }

    /** Rewrites every snapshot (background photo import). */
    fun patch(f: (T) -> T) {
        for (stack in listOf(undos, redos)) for (i in stack.indices) stack[i] = f(stack[i])
    }

    fun clear() { undos.clear(); redos.clear(); lastKey = null }
}
