package gr.corolla.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun parseVersionCodeAndSemVerWork() {
        assertEquals(9, AppUpdater.parseVersionCodeFromBody("<!-- versionCode: 9 -->\nNotes"))
        assertEquals(12, AppUpdater.parseVersionCodeFromBody("Build versionCode:12 ready"))
        assertNull(AppUpdater.parseVersionCodeFromBody("No build code here"))

        val stable = AppUpdater.parseSemVer("v1.5.0")
        val debug1 = AppUpdater.parseSemVer("v1.5.0-debug.1")
        val debug2 = AppUpdater.parseSemVer("v1.5.0-debug.2")
        val next = AppUpdater.parseSemVer("1.5.1-debug")
        assertNotNull(stable)
        assertNotNull(debug1)
        assertNotNull(debug2)
        assertNotNull(next)
        assertTrue(stable!! > debug2!!)
        assertTrue(debug2 > debug1!!)
        assertTrue(next!! > stable)
    }

    @Test
    fun isRemoteNewerRespectsVersionCodeAndSemVer() {
        assertTrue(
            AppUpdater.isRemoteNewer(
                currentVersionName = "1.5.0-debug",
                currentVersionCode = 8,
                remoteTag = "v1.5.0-debug",
                remoteBody = "<!-- versionCode: 9 -->"
            )
        )
        assertFalse(
            AppUpdater.isRemoteNewer(
                currentVersionName = "1.5.0-debug",
                currentVersionCode = 8,
                remoteTag = "v1.6.0-debug",
                remoteBody = "<!-- versionCode: 8 -->"
            )
        )
        assertTrue(
            AppUpdater.isRemoteNewer(
                currentVersionName = "1.5.0-debug",
                currentVersionCode = 8,
                remoteTag = "v1.5.1-debug",
                remoteBody = "Bug fixes"
            )
        )
        assertFalse(
            AppUpdater.isRemoteNewer(
                currentVersionName = "1.5.0",
                currentVersionCode = 8,
                remoteTag = "v1.5.0-debug",
                remoteBody = "Debug build"
            )
        )
    }

    @Test
    fun selectLatestReleaseFiltersByChannelAndSecurity() {
        val json = """
            [
              {
                "tag_name": "v1.6.0-draft",
                "name": "Draft",
                "draft": true,
                "prerelease": true,
                "body": "<!-- versionCode: 99 -->",
                "html_url": "https://github.com/Xilolos/CarMonitor/releases/tag/v1.6.0-draft",
                "published_at": "2026-12-26T10:00:00Z",
                "assets": [
                  {
                    "name": "CarMonitor-v1.6.0-debug.apk",
                    "browser_download_url": "https://github.com/Xilolos/CarMonitor/releases/download/v1.6.0-draft/CarMonitor-v1.6.0-debug.apk",
                    "size": 2500000
                  }
                ]
              },
              {
                "tag_name": "v1.5.1-debug",
                "name": "Debug 1.5.1",
                "draft": false,
                "prerelease": true,
                "body": "<!-- versionCode: 9 -->",
                "html_url": "https://github.com/Xilolos/CarMonitor/releases/tag/v1.5.1-debug",
                "published_at": "2026-12-25T12:00:00Z",
                "assets": [
                  {
                    "name": "CarMonitor-v1.5.1-debug.apk",
                    "browser_download_url": "http://insecure.example.com/bad.apk",
                    "size": 2500000
                  },
                  {
                    "name": "CarMonitor-v1.5.1-debug.apk",
                    "browser_download_url": "https://github.com/Xilolos/CarMonitor/releases/download/v1.5.1-debug/CarMonitor-v1.5.1-debug.apk",
                    "size": 2800000
                  }
                ]
              },
              {
                "tag_name": "v1.5.0",
                "name": "Release 1.5.0",
                "draft": false,
                "prerelease": false,
                "body": "<!-- versionCode: 8 -->",
                "html_url": "https://github.com/Xilolos/CarMonitor/releases/tag/v1.5.0",
                "published_at": "2026-12-25T10:00:00Z",
                "assets": [
                  {
                    "name": "CarMonitor-v1.5.0-release.apk",
                    "browser_download_url": "https://github.com/Xilolos/CarMonitor/releases/download/v1.5.0/CarMonitor-v1.5.0-release.apk",
                    "size": 1200000
                  },
                  {
                    "name": "CarMonitor-v1.5.0-debug.apk",
                    "browser_download_url": "https://github.com/Xilolos/CarMonitor/releases/download/v1.5.0/CarMonitor-v1.5.0-debug.apk",
                    "size": 2700000
                  }
                ]
              }
            ]
        """.trimIndent()

        val debugLatest = AppUpdater.selectLatestReleaseForChannel(json, UpdateChannel.DEBUG)
        assertNotNull(debugLatest)
        assertEquals("v1.5.1-debug", debugLatest!!.tagName)
        assertTrue(debugLatest.apkDownloadUrl.startsWith("https://"))
        assertEquals(2800000L, debugLatest.apkSizeBytes)

        val releaseLatest = AppUpdater.selectLatestReleaseForChannel(json, UpdateChannel.RELEASE)
        assertNotNull(releaseLatest)
        assertEquals("v1.5.0", releaseLatest!!.tagName)
        assertEquals("CarMonitor-v1.5.0-release.apk", releaseLatest.apkName)
        assertFalse(releaseLatest.isPrerelease)
    }

    @Test
    fun notificationIdBucketsNeverOverlap() {
        val mId = NotificationHelper.maintenanceNotifId("engine_oil")
        val cId = NotificationHelper.carAlertNotifId("engine_oil")
        assertTrue(mId in 100_000 until 200_000)
        assertTrue(cId in 200_000 until 300_000)

        val mDefault = NotificationHelper.maintenanceNotifId("engine_oil", DEFAULT_VEHICLE_ID)
        val mSecond = NotificationHelper.maintenanceNotifId("engine_oil", "veh_2")
        assertEquals(mId, mDefault)
        assertTrue(mSecond in 100_000 until 200_000)
        assertTrue(mDefault != mSecond)

        val cDefault = NotificationHelper.carAlertNotifId("tires_rotation", DEFAULT_VEHICLE_ID)
        val cSecond = NotificationHelper.carAlertNotifId("tires_rotation", "veh_2")
        assertTrue(cDefault in 200_000 until 300_000)
        assertTrue(cSecond in 200_000 until 300_000)
        assertTrue(cDefault != cSecond)
    }
}
