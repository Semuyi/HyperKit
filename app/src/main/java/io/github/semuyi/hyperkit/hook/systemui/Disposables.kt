package io.github.semuyi.hyperkit.hook.systemui

/** Hot reload can run while an attached view is registering or removing a listener. */
internal class Disposables {
    private val actions = mutableListOf<() -> Unit>()
    private var closed = false

    fun add(action: () -> Unit) {
        synchronized(this) {
            if (!closed) {
                actions.add(action)
                return
            }
        }
        action()
    }

    fun close() {
        val pending = synchronized(this) {
            if (closed) return
            closed = true
            actions.toList().also { actions.clear() }
        }
        pending.asReversed().forEach { it() }
    }
}
