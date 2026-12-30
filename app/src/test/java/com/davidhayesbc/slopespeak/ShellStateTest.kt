package com.davidhayesbc.slopespeak

import org.junit.Assert.*
import org.junit.Test

class ShellStateTest {
    @Test fun startsInLeisureWithReaderUnavailable() {
        val state = ShellState()
        assertEquals(Mode.Leisure, state.mode)
        assertFalse(state.announcementsAvailable)
    }
    @Test fun workModeSelectionNeverArmsReader() {
        val state = ShellState().selectMode(Mode.Work)
        assertEquals(Mode.Work, state.mode)
        assertFalse(state.announcementsAvailable)
        assertEquals(Mode.Leisure, state.selectMode(Mode.Leisure).mode)
    }
}
