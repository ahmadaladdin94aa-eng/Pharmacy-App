package dev.dotp.rx.feat.pharm

/**
 * Foreground new-order alert sound/vibration abstraction.
 * Platform real audio/vibration/notification channel replaces [FakeAlertPlayer] in Phase 4 (IOS_TODO.md).
 */
interface AlertPlayer {
    var isMuted: Boolean
    fun playNewOrderAlert()
    fun stopAlert()
}

/**
 * Deterministic in-memory [AlertPlayer] for unit tests and dev builds without hardware audio dependencies.
 */
class FakeAlertPlayer : AlertPlayer {
    override var isMuted: Boolean = false

    var playCount: Int = 0
        private set

    var stopCount: Int = 0
        private set

    var isPlaying: Boolean = false
        private set

    override fun playNewOrderAlert() {
        if (isMuted) return
        playCount++
        isPlaying = true
    }

    override fun stopAlert() {
        stopCount++
        isPlaying = false
    }
}
