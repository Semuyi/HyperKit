package io.github.semuyi.hyperkit.hook.systemui

/** One short, stationary, single-pointer tap. A swipe that comes back is still a swipe. */
internal class HandleTap {
    private var downAt = 0L
    private var downX = 0f
    private var downY = 0f
    private var maxDistance = 0f
    var tracking = false
        private set

    fun start(x: Float, y: Float, time: Long, slop: Int) {
        downX = x
        downY = y
        downAt = time
        maxDistance = slop.toFloat() * slop
        tracking = true
    }

    fun move(x: Float, y: Float) {
        val dx = x - downX
        val dy = y - downY
        if (dx * dx + dy * dy > maxDistance) cancel()
    }

    fun end(x: Float, y: Float, time: Long): Boolean {
        move(x, y)
        val accepted = tracking && time - downAt in 0L..240L
        cancel()
        return accepted
    }

    fun cancel() { tracking = false }
}
