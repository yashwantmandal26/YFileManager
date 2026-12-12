package com.yfilemanager.app

import com.yfilemanager.app.data.update.GitHubUpdates
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdatesTest {
    @Test
    fun comparesStableVersionsNumerically() {
        assertTrue(GitHubUpdates.isNewer("v1.10.0", "1.2.9"))
        assertFalse(GitHubUpdates.isNewer("v1.2.9", "1.2.9"))
        assertFalse(GitHubUpdates.isNewer("v1.2.8", "1.2.9"))
        assertFalse(GitHubUpdates.isNewer("v2.0.0-beta", "1.2.9"))
    }

    @Test
    fun acceptsOnlyTheReleaseApkFromTheOfficialRepository() {
        val name = "YFileManager-v1.1.0.apk"
        val base = "https://github.com/yashwantmandal26/YFileManager/releases/download"
        assertTrue(GitHubUpdates.matchesAsset("v1.1.0", name, "$base/v1.1.0/$name"))
        assertFalse(GitHubUpdates.matchesAsset("v1.1.0", name, "$base/v1.0.0/$name"))
        assertFalse(GitHubUpdates.matchesAsset("v1.1.0", "app-debug.apk", "$base/v1.1.0/app-debug.apk"))
        assertFalse(GitHubUpdates.matchesAsset("v1.1.0", name, "https://example.com/$name"))
    }
}
