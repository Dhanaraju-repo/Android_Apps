package com.example.util

import androidx.compose.runtime.mutableStateMapOf

/**
 * Tracks actual unsaved form modifications per Admin Dashboard tab index so
 * leaving/switching tabs prompts confirmation ONLY when real edits exist.
 */
object AdminUnsavedChangesRegistry {
    private val dirtyTabs = mutableStateMapOf<Int, Boolean>()

    fun setDirty(tabIndex: Int, isDirty: Boolean) {
        if (isDirty) {
            dirtyTabs[tabIndex] = true
        } else {
            dirtyTabs.remove(tabIndex)
        }
    }

    fun isDirty(tabIndex: Int): Boolean = dirtyTabs[tabIndex] == true

    fun hasAnyDirty(): Boolean = dirtyTabs.values.any { it }

    fun clearDirty(tabIndex: Int) {
        dirtyTabs.remove(tabIndex)
    }

    fun clearAll() {
        dirtyTabs.clear()
    }
}
