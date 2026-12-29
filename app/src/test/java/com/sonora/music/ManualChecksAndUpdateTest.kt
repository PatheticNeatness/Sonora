package com.sonora.music

import android.content.pm.PackageInstaller
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.download.LicenseProgress
import com.sonora.music.download.LicenseQueue
import com.sonora.music.download.LicenseRows
import com.sonora.music.download.LicenseStep
import com.sonora.music.download.licenseNotificationContent
import com.sonora.music.download.pendingLicenses
import com.sonora.music.ui.RussianStrings
import com.sonora.music.update.GitHubReleaseAsset
import com.sonora.music.update.GitHubReleaseDto
import com.sonora.music.update.UpdateChecker
import com.sonora.music.update.UpdateState
import com.sonora.music.update.afterStatus
import com.sonora.music.update.verifyUpdateFile
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class ManualChecksAndUpdateTest {
    @get:Rule val folder = TemporaryFolder()
    private val saved = (1..3).map {
        OfflineTrack(Track("$it", "Song", "Artist"), OfflineKind.FULL, "dir$it", "audio", mainPssh = "m")
    }

    @Test fun allDownloadsExtendsAPlaylistWithoutRepeatingCompletedRequests() {
        val queue = LicenseQueue(1, emptyList()).append(saved.take(2)).advance(false)
        val all = queue.append(saved.pendingLicenses(null, 1))
        assertEquals(1, all.failed)
        assertEquals(saved.drop(1), all.remaining(saved))
        assertEquals(all, all.append(saved))
    }

    @Test fun restoredQueueSkipsRemovedAndReplacedDirectories() {
        val original = LicenseQueue(2, emptyList()).append(saved).advance(true)
        val restored = Json.decodeFromString<LicenseQueue>(Json.encodeToString(original))
        val changed = listOf(saved.first(), saved[1].copy(dirName = "new"), saved.last())
        assertEquals(listOf(saved.last()), restored.remaining(changed))
        assertTrue(restored.remaining(emptyList()).isEmpty())
    }

    @Test fun rowsDifferentiateWaitingActiveQueuedAndCompletedSongs() {
        val state = LicenseProgress(LicenseRows(saved.drop(1), 1), 3, 1, LicenseStep.WAITING)
        assertNull(state.stepFor(saved.first().track))
        assertEquals(LicenseStep.WAITING, state.stepFor(saved.last().track))
        val checking = state.copy(step = LicenseStep.CHECKING)
        assertEquals(LicenseStep.CHECKING, checking.stepFor(saved[1].track))
        assertEquals(LicenseStep.QUEUED, checking.stepFor(saved.last().track))
        assertNull(checking.stepFor(saved.first().track.copy(id = "99")))
    }

    @Test fun licenseNotificationShowsSongBeingRepaired() {
        val state = LicenseProgress(LicenseRows(saved, 0), 3, 1, LicenseStep.CHECKING, current = "Sail On — Commodores")
        val content = licenseNotificationContent(state, RussianStrings)
        assertEquals("Sail On — Commodores", content.title)
        assertEquals("1/3 · Исправить лицензии", content.text)
        val queued = licenseNotificationContent(state.copy(step = LicenseStep.QUEUED, current = null), RussianStrings)
        assertEquals("Исправить лицензии", queued.title)
        assertEquals("1/3 · В очереди", queued.text)
    }

    private val asset = GitHubReleaseAsset("Sonora-v1.10.2-release.apk", "https://example.com/app.apk", 3,
        "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    private val release = UpdateChecker.toReleaseInfo(GitHubReleaseDto(tagName = "v1.10.2", assets = listOf(asset)))

    @Test fun preferReleaseBuildAndNeverAutoInstallDebugOnlyAsset() {
        val debug = asset.copy(name = "Sonora-debug.apk")
        assertNull(UpdateChecker.selectApkAsset(listOf(debug)))
        assertEquals(asset, UpdateChecker.selectApkAsset(listOf(debug, asset.copy(name = "other.apk"), asset)))
    }

    @Test fun incompleteAndCorruptApksDoNotReachInstaller() {
        val apk = folder.newFile("update.apk")
        apk.writeText("abc")
        verifyUpdateFile(apk, release)
        apk.writeText("ab")
        assertThrows(IOException::class.java) { verifyUpdateFile(apk, release) }
        apk.writeText("abd")
        assertThrows(IOException::class.java) { verifyUpdateFile(apk, release) }
    }

    @Test fun cancellationRestoresTheOfferAndUnexpectedResultsDoNotLoop() {
        val state = UpdateState.Installing(release, 5)
        assertEquals(UpdateState.Available(release), state.afterStatus(PackageInstaller.STATUS_FAILURE_ABORTED, null))
        assertTrue(state.afterStatus(PackageInstaller.STATUS_PENDING_USER_ACTION, null) is UpdateState.Error)
        assertTrue(state.afterStatus(PackageInstaller.STATUS_FAILURE_INVALID, null) is UpdateState.Error)
        assertEquals(UpdateState.Idle, state.afterStatus(PackageInstaller.STATUS_SUCCESS, null))
    }

    @Test fun autoUpdateCheckRunsOnOpenAndReChecksAfterIntervalWithoutInterruptingActiveOffer() {
        val t0 = 1_000_000L
        val interval = UpdateChecker.AUTO_CHECK_MIN_INTERVAL_MS

        assertTrue(UpdateChecker.shouldRunAutoUpdateCheck(UpdateState.Idle, 0L, t0, interval))
        assertFalse(UpdateChecker.shouldRunAutoUpdateCheck(UpdateState.UpToDate("1.12.1"), t0, t0 + 60_000L, interval))
        assertTrue(UpdateChecker.shouldRunAutoUpdateCheck(UpdateState.UpToDate("1.12.1"), t0, t0 + interval, interval))
        assertTrue(UpdateChecker.shouldRunAutoUpdateCheck(UpdateState.Error("offline"), t0, t0 + interval, interval))
        assertFalse(UpdateChecker.shouldRunAutoUpdateCheck(UpdateState.Available(release), t0, t0 + interval * 5, interval))
        assertFalse(UpdateChecker.shouldRunAutoUpdateCheck(UpdateState.Downloading(release, 0.5f), 0L, t0, interval))
        assertFalse(UpdateChecker.shouldRunAutoUpdateCheck(UpdateState.Installing(release, 1), 0L, t0, interval))
    }
}
