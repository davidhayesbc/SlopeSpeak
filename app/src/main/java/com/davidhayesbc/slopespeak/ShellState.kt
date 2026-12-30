package com.davidhayesbc.slopespeak

enum class Mode { Leisure, Work }

/** M0 shell: mode preview only. Actual notification processing is not implemented. */
data class ShellState(val mode: Mode = Mode.Leisure) {
    val announcementsAvailable: Boolean get() = false
    fun selectMode(mode: Mode): ShellState = copy(mode = mode)
}
