package dev.subpulse.app

import dev.subpulse.app.update.AppUpdater
import dev.subpulse.app.update.GitHubAssetDto
import dev.subpulse.app.update.GitHubReleaseDto
import org.junit.Assert.*
import org.junit.Test

class AppUpdaterTest {
    @Test fun selectOnlyCompleteOfficialApks() {
        for (tag in listOf("v1.3.3", "android-v1.3.3")) {
            val name = "subpulse-android-$tag.apk"
            val url = "https://github.com/judgementbutcher/SubPulse/releases/download/$tag/$name"
            val asset = GitHubAssetDto(name, 4000000L, url, "sha256:" + "a".repeat(64))
            fun select(candidate: GitHubAssetDto) = AppUpdater.toUpdateInfo(
                GitHubReleaseDto(tagName = tag, assets = listOf(candidate)), "1.3.2")
            assertEquals("1.3.3", select(asset)?.version)
            assertNull(select(asset.copy(digest = null)))
            assertNull(select(asset.copy(downloadUrl = "http://example.test/$name")))
            assertNull(select(asset.copy(name = "unsigned.apk")))
            assertNull(select(asset.copy(size = Long.MAX_VALUE)))
        }
    }
}
