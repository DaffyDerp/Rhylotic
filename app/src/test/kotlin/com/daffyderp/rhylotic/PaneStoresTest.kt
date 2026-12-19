package com.daffyderp.rhylotic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PaneStoresTest {
    class Probe : ViewModel() { var cleared = false; override fun onCleared() { cleared = true } }

    @Test fun eachNoteKeepsItsStateUntilItsPaneLetsGo() {
        val panes = PaneStores()
        val a1 = ViewModelProvider(panes.owner("a"))[Probe::class.java]
        assertSame(a1, ViewModelProvider(panes.owner("a"))[Probe::class.java]) // a recomposition or rotation finds the same
        val b = ViewModelProvider(panes.owner("b"))[Probe::class.java]
        panes.release(keep = "b") // showing b now: a's state goes
        assertTrue(a1.cleared); assertEquals(1, panes.size)
        assertNotSame(a1, ViewModelProvider(panes.owner("a"))[Probe::class.java])
        panes.release(keep = null) // pane closed
        assertTrue(b.cleared); assertEquals(0, panes.size)
    }
}
