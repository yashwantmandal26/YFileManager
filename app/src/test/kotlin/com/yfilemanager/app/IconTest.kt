package com.yfilemanager.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import org.junit.Assert.assertNotNull
import org.junit.Test

class IconTest {

    @Test
    fun testIcons() {
        val i1 = Icons.Rounded.Speed
        val i2 = Icons.Rounded.Security
        val i3 = Icons.Rounded.FolderShared
        assertNotNull(i1)
        assertNotNull(i2)
        assertNotNull(i3)
        println("Icons loaded successfully!")
    }
}
