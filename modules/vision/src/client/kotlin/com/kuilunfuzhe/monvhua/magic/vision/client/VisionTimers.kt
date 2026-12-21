package com.kuilunfuzhe.monvhua.magic.vision.client

/** Keep the original fractional HUD increments, including the extra tick at some durations. */
class Charge<T : Any> {
    var target: T? = null
        private set
    var locked = false
        private set
    private var duration = 1
    var progress = 0f
        private set

    fun start(target: T, ticks: Int) {
        require(ticks > 0)
        check(!locked && this.target == null)
        this.target = target
        duration = ticks
        progress = 0f
    }

    fun advance(ticks: Int = duration): Boolean {
        if (target == null) return false
        require(ticks > 0)
        progress = (progress + 1f / ticks).coerceAtMost(1f)
        if (progress < 1f) return false
        finish()
        return true
    }

    fun finish() {
        release()
        locked = true
    }

    fun release() {
        target = null
        locked = false
        progress = 0f
    }
}

class Cooldown {
    private var remaining = 0
    private var lastNotice = 0

    val ready: Boolean get() = remaining == 0
    val seconds: Int get() = (remaining + 19L).div(20).toInt()

    fun beginSeconds(seconds: Int) = begin(seconds.toLong() * 20)
    fun beginMinutes(minutes: Int) = begin(minutes.toLong() * 1200)

    private fun begin(ticks: Long) {
        remaining = ticks.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
        lastNotice = 0
    }

    fun tick() {
        if (!ready) remaining--
    }

    fun notice(): Int? {
        val next = seconds
        if (ready || lastNotice == next) return null
        lastNotice = next
        return next
    }

    val wholeSeconds get() = remaining / 20

    fun resetNotice() {
        lastNotice = 0
    }

    fun clear() = begin(0)
}
