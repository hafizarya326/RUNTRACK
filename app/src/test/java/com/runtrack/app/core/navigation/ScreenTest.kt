package com.runtrack.app.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTest {

    @Test
    fun bottomNavItems_hasExactFiveLockedTabsInOrder() {
        val routes = Screen.bottomNavItems.map { it.route }
        assertEquals(listOf("home", "explore", "run", "stats", "profile"), routes)
    }

    @Test
    fun bottomNavItems_marksOnlyRunAsPrimaryAction() {
        val primaryTabs = Screen.bottomNavItems.filter { it.isPrimaryAction }
        assertEquals(1, primaryTabs.size)
        assertTrue(primaryTabs.first() is Screen.Run)
    }
}
