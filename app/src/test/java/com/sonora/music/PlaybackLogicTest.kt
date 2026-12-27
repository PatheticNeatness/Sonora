package com.sonora.music

import com.sonora.music.api.AppleArtwork
import com.sonora.music.api.AppleAssetUrls
import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.AppleMusicApi
import com.sonora.music.api.ApplePlayParams
import com.sonora.music.api.ApplePreview
import com.sonora.music.api.AppleResource
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.core.Album
import com.sonora.music.core.AlbumSortOption
import com.sonora.music.core.AudioQuality
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.Playlist
import com.sonora.music.core.PlaylistSortOption
import com.sonora.music.core.SongSortOption
import com.sonora.music.core.Track
import com.sonora.music.core.artworkAt
import com.sonora.music.core.sortedByOption
import com.sonora.music.data.LibraryData
import com.sonora.music.data.MusicDiskCache
import com.sonora.music.data.toTrack
import com.sonora.music.lyrics.LyricsRepository
import com.sonora.music.playback.AppleHlsResolver
import com.sonora.music.playback.AppleWidevineDrmCallback
import com.sonora.music.update.GitHubReleaseAsset
import com.sonora.music.update.GitHubReleaseDto
import com.sonora.music.update.UpdateChecker
import com.sonora.music.ui.extractPaletteFromArgb
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class PlaybackLogicTest {
    private val defaultPssh =
        "data:text/plain;base64,AAAAOHBzc2gAAAAA7e+LqXnWSs6jyCfc1R0h7QAAABgSEAAAAAAAAAAAczEvZTEgICBI88aJmwY="
    private val contentPssh =
        "data:text/plain;base64,AAAAOHBzc2gAAAAA7e+LqXnWSs6jyCfc1R0h7QAAABgSEAAAAABKyuAsYzIyICAgICBI88aJmwY="

    private val master = """
        #EXTM3U
        #EXT-X-VERSION:7
        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio-stereo-256",AUTOSELECT=YES,CHANNELS="2",NAME="songEnhanced"

        #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=263899,_AVG-BANDWIDTH=263899,BANDWIDTH=268099,CODECS="mp4a.40.2",AUDIO="audio-stereo-256"
        P_default_gr256.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=770575,CODECS="ec-3",AUDIO="audio-atmos-2768"
        P_default_atmos.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=1949965,CODECS="alac",AUDIO="audio-alac-stereo-48000-24"
        P_default_alac.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=137835,CODECS="mp4a.40.2",AUDIO="audio-stereo-128"
        P_default_gr128.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=77266,CODECS="mp4a.40.5",AUDIO="audio-HE-stereo-64"
        P_default_gr64.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=272935,CODECS="mp4a.40.2",AUDIO="audio-stereo-256-binaural"
        P_default_gr256_bm.m3u8
    """.trimIndent()

    // Mirrors a real Apple enhancedHls media playlist: three EXT-X-KEY tags per key block
    // (FairPlay streaming key delivery, FairPlay certificate data URI, and Widevine PSSH).
    private val media = """
        #EXTM3U
        #EXT-X-TARGETDURATION:15
        #EXT-X-VERSION:7
        #EXT-X-MEDIA-SEQUENCE:0
        #EXT-X-PLAYLIST-TYPE:VOD
        #EXT-X-INDEPENDENT-SEGMENTS
        #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://itunes.apple.com/P000000000/s1/e1",KEYFORMAT="com.apple.streamingkeydelivery",KEYFORMATVERSIONS="1"
        #EXT-X-KEY:METHOD=SAMPLE-AES,URI="data:text/plain;charset=UTF-16;base64,vgEAAAEAAQ",KEYFORMAT="com.apple.streamingkeydelivery",KEYFORMATVERSIONS="1"
        #EXT-X-KEY:METHOD=SAMPLE-AES,URI="$defaultPssh",KEYFORMAT="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed",KEYFORMATVERSIONS="1"
        #EXT-X-MAP:URI="P_default_m.mp4",BYTERANGE="1124@0"
        #EXTINF:14.99733,
        #EXT-X-BYTERANGE:497419@1124
        P_default_m.mp4
        #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://itunes.apple.com/p1254809644/c22",KEYFORMAT="com.apple.streamingkeydelivery",KEYFORMATVERSIONS="1"
        #EXT-X-KEY:METHOD=SAMPLE-AES,URI="data:text/plain;charset=UTF-16;base64,vgEAAAEAAQ",KEYFORMAT="com.apple.streamingkeydelivery",KEYFORMATVERSIONS="1"
        #EXT-X-KEY:METHOD=SAMPLE-AES,URI="$contentPssh",KEYFORMAT="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed",KEYFORMATVERSIONS="1"
        #EXTINF:14.99733,
        #EXT-X-BYTERANGE:494339@498543
        P_default_m.mp4
        #EXTINF:1.64898,
        #EXT-X-BYTERANGE:27886@7942274
        P_default_m.mp4
        #EXT-X-ENDLIST
    """.trimIndent() + "\n"

    @Test
    fun masterParsingSkipsBlankLinesAndSortsPreferredGroups() {
        val variants = AppleHlsResolver.preferredVariants(master)
        assertEquals(4, variants.size)
        assertEquals("audio-stereo-256", variants.first().group)
        assertEquals("P_default_gr256.m3u8", variants.first().uri)
        assertTrue(variants.all { it.group in AppleHlsResolver.AUDIO_GROUPS })
        assertEquals(listOf("audio-stereo-256", "audio-stereo-128", "audio-HE-stereo-64", "audio-stereo-256-binaural"), variants.map { it.group })
    }

    @Test
    fun widevineKeysAreExtractedFromRealKeyBlockShape() {
        assertEquals(listOf(defaultPssh, contentPssh), AppleHlsResolver.widevineKeyUris(media))
        // First non-default key is the content key for two-key enhancedHls playlists.
        assertEquals(contentPssh, AppleHlsResolver.widevinePssh(media))
        assertArrayEquals(hex("000000000000000073312f6531202020"), AppleHlsResolver.widevineKeyId(defaultPssh))
        assertArrayEquals(hex("000000004acae02c6332322020202020"), AppleHlsResolver.widevineKeyId(contentPssh))
        assertNull(AppleHlsResolver.widevineKeyId("skd://itunes.apple.com/p1254809644/c22"))
    }

    @Test
    fun widevineKeyUrisAcceptsLegacyWebPlaybackDataUri() {
        val legacy = """
            #EXTM3U
            #EXT-X-TARGETDURATION:10
            #EXT-X-KEY:METHOD=SAMPLE-AES-CTR,URI="data:text/plain;base64,AAAA",KEYFORMATVERSIONS="1"
            #EXTINF:10.0,
            seg.m4s
            #EXT-X-ENDLIST
        """.trimIndent()
        assertEquals(
            listOf("data:text/plain;base64,AAAA"),
            AppleHlsResolver.widevineKeyUris(legacy),
        )
    }

    @Test
    fun legacyIso230017KeyIsNormalizedForMedia3AndKeepsRawKidForAppleLicense() {
        val kidB64 = "AAAAAAxa75oAHcBGjoHYPg=="
        val kidHex = "000000000c5aef9a001dc0468e81d83e"
        val legacy = """
            #EXTM3U
            #EXT-X-TARGETDURATION:10
            #EXT-X-VERSION:7
            #EXT-X-KEY:METHOD=ISO-23001-7,URI="data:;base64,$kidB64"
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:9.98,
            main_0000.m4s
            #EXT-X-ENDLIST
        """.trimIndent() + "\n"

        assertEquals("data:;base64,$kidB64", AppleHlsResolver.widevinePssh(legacy))
        assertArrayEquals(
            hex(kidHex),
            AppleHlsResolver.widevineKeyId("data:;base64,$kidB64"),
        )

        val normalized = AppleHlsResolver.normalizeLegacyKeys(legacy)
        assertFalse(normalized.contains("ISO-23001-7"))
        assertTrue(normalized.contains("METHOD=SAMPLE-AES-CTR"))
        assertTrue(normalized.contains("KEYFORMAT=\"${AppleHlsResolver.WIDEVINE_KEY_FORMAT}\""))
        assertTrue(normalized.contains("#EXT-X-MAP:URI=\"init.mp4\""))
        val psshUri = AppleHlsResolver.widevineKeyUris(normalized).single()
        assertTrue(psshUri.startsWith("data:text/plain;base64,"))
        val box = AppleHlsResolver.widevineInitData(psshUri)
        assertNotNull(box)
        assertEquals(50, box!!.size)
        assertEquals("pssh", String(box, 4, 4, Charsets.US_ASCII))
        assertArrayEquals(hex(kidHex), AppleHlsResolver.widevineKeyId(psshUri))
        assertEquals(normalized, AppleHlsResolver.normalizeLegacyKeys(normalized))

        // Legacy KID-only license URI is wrapped into a Widevine PSSH box for MediaDrm.
        val wrapped = AppleHlsResolver.widevineInitData("data:;base64,$kidB64")
        assertNotNull(wrapped)
        assertEquals(50, wrapped!!.size)
        assertArrayEquals(hex(kidHex), AppleHlsResolver.widevineKeyId("data:text/plain;base64," + java.util.Base64.getEncoder().encodeToString(wrapped)))
        assertArrayEquals(
            AppleHlsResolver.decodePsshBytes(contentPssh),
            AppleHlsResolver.widevineInitData(contentPssh),
        )
    }

    @Test
    fun singleKeyPlaylistUsesItsOnlyKey() {
        val single = buildString {
            appendLine("#EXTM3U")
            appendLine("#EXT-X-TARGETDURATION:15")
            appendLine("""#EXT-X-KEY:METHOD=SAMPLE-AES,URI="$contentPssh",KEYFORMAT="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed",KEYFORMATVERSIONS="1" """.trim())
            appendLine("""#EXT-X-MAP:URI="P_single_m.mp4",BYTERANGE="1124@0" """.trim())
            appendLine("#EXTINF:15.0,")
            appendLine("P_single_m.mp4")
            appendLine("#EXT-X-ENDLIST")
        }
        assertEquals(contentPssh, AppleHlsResolver.widevinePssh(single))
        val split = AppleHlsResolver.splitAtSecondKeyBlock(single)
        assertNull(split.intro)
        assertEquals(single, split.main)
    }

    @Test
    fun splitAtSecondKeyBlockProducesOneKeyPerPlaylist() {
        val split = AppleHlsResolver.splitAtSecondKeyBlock(media)
        val intro = split.intro
        assertNotNull(intro)
        assertNotNull(split.main)

        assertEquals(listOf(defaultPssh), AppleHlsResolver.widevineKeyUris(intro!!))
        assertEquals(listOf(contentPssh), AppleHlsResolver.widevineKeyUris(split.main))

        // Intro keeps the prefetch segment and its map; main restores the map before its own key block.
        assertTrue(intro.contains("#EXT-X-MAP"))
        assertTrue(intro.contains("497419@1124"))
        assertTrue(intro.trimEnd().endsWith("#EXT-X-ENDLIST"))
        assertEquals(1, intro.lines().count { it == "P_default_m.mp4" })

        val mainLines = split.main.lines()
        val firstKeyIdx = mainLines.indexOfFirst { it.startsWith("#EXT-X-KEY") }
        val mapIdx = mainLines.indexOfFirst { it.startsWith("#EXT-X-MAP") }
        assertTrue("main needs its EXT-X-MAP before the content key block", mapIdx in 0 until firstKeyIdx)
        assertTrue(split.main.contains("494339@498543"))
        assertTrue(split.main.contains("27886@7942274"))
        assertFalse(split.main.contains("497419@1124"))
        assertEquals(1, split.main.lines().count { it == "#EXT-X-ENDLIST" })
        assertTrue(split.main.trimEnd().endsWith("#EXT-X-ENDLIST"))
    }

    @Test
    fun rewritePlaylistAbsolutizesRelativeUrisAndLeavesDataUrisAlone() {
        val rewritten = AppleHlsResolver.rewritePlaylist(
            media,
            "https://aod.itunes.apple.com/itunes-assets/HLSMusic221/v4/ab/cd/uuid/P_default_gr256.m3u8",
        )
        assertTrue(
            rewritten.contains(
                """#EXT-X-MAP:URI="https://aod.itunes.apple.com/itunes-assets/HLSMusic221/v4/ab/cd/uuid/P_default_m.mp4" """.trim(),
            ),
        )
        assertTrue(rewritten.contains("https://aod.itunes.apple.com/itunes-assets/HLSMusic221/v4/ab/cd/uuid/P_default_m.mp4\n"))
        assertTrue(rewritten.contains("""URI="$defaultPssh"""".trim()))
        assertTrue(rewritten.contains("""URI="skd://itunes.apple.com/P000000000/s1/e1""""))
    }

    @Test
    fun tencKidsArePatchedInOrderIncludingTwoKeyInitSegments() {
        val tenc = "tenc".toByteArray()
        val init = ByteArray(200)
        // Two synthetic tenc boxes: fourcc marker at offsets 40 and 140. Per ISO 23001-7 the
        // 16-byte default_KID follows the fourcc + version/flags + 4 one-byte fields (i + 12).
        tenc.copyInto(init, 40)
        tenc.copyInto(init, 140)
        val kid1 = hex("000000000000000073312f6531202020")
        val kid2 = hex("000000004acae02c6332322020202020")
        val patched = AppleHlsResolver.patchInitSegmentKids(init, listOf(kid1, kid2))
        assertArrayEquals(kid1, patched.copyOfRange(40 + 12, 40 + 28))
        assertArrayEquals(kid2, patched.copyOfRange(140 + 12, 140 + 28))
        assertEquals(200, patched.size)
    }

    @Test
    fun psshDecodeHandlesBase64WithAndWithoutPadding() {
        val bytes = AppleHlsResolver.decodePsshBytes(contentPssh)
        assertNotNull(bytes)
        assertEquals(56, bytes!!.size)
        assertNull(AppleHlsResolver.decodePsshBytes("skd://itunes.apple.com/p1254809644/c22"))
    }

    @Test
    fun licenseUriRoundTripsAwkwardPsshCharacters() {
        val uri = AppleWidevineDrmCallback.licenseUri("585972803", contentPssh, isLibrary = true)
        val (adamId, pssh, library) = AppleWidevineDrmCallback.parseLicenseUri(uri)
        assertEquals("585972803", adamId)
        assertEquals(contentPssh, pssh)
        assertTrue(library)
        // The bare license endpoint (what PlaybackService compares) still parses to empty params.
        assertEquals(Triple("", "", false), AppleWidevineDrmCallback.parseLicenseUri(AppleWidevineDrmCallback.LICENSE_ENDPOINT))
    }

    @Test
    fun artworkTemplatesNormalizeToHttpsPixels() {
        assertEquals(
            "https://is1.example.com/image/thumb/a/b/600x600bb.jpg",
            artworkAt("//is1.example.com/image/thumb/a/b/{w}x{h}{c}.{f}", 600),
        )
        assertEquals(
            "https://is1.example.com/image/thumb/a/b/300x300bb.jpg",
            artworkAt("http://is1.example.com/image/thumb/a/b/{w}x{h}bb.jpg", 300),
        )
        assertNull(artworkAt("   ", 600))
    }

    @Test
    fun cookieParsingExtractsMediaUserToken() {
        assertEquals("abc.123", AppleAuthManager.mediaUserTokenFromCookie("a=1; media-user-token=abc.123; b=2"))
        assertEquals("rawtoken", AppleAuthManager.mediaUserTokenFromCookie("rawtoken"))
        assertNull(AppleAuthManager.mediaUserTokenFromCookie("a=1; b=2"))
        assertNull(AppleAuthManager.mediaUserTokenFromCookie("media-user-token=; a=1"))
    }

    @Test
    fun bundleAndJwtExtractionFindsIndexBundleAndTokens() {
        val html = """<script src="/assets/index~CWT-abc.js"></script><script src="/assets/other-1.js"></script>"""
        assertEquals("assets/index~CWT-abc.js", AppleAuthManager.bundlePaths(html).first())

        val jwt1 = "eyJhbGciOiJFUzI1NiJ9.eyJpc3MiOiJBTVBXZWJQbGF5In0.signaturePart123"
        val jwt2 = "eyJhbGciOiJFUzI1NiJ9.eyJpc3MiOiJvdGhlciJ9.signaturePart456"
        val candidates = AppleAuthManager.jwtCandidates("""const a="$jwt1";const b='$jwt2';const c="$jwt1";""")
        assertEquals(listOf(jwt1, jwt2), candidates)
    }

    @Test
    fun catalogSongMappingUsesPlayParamsIdWhenCatalogIdIsEmpty() {
        val resource = AppleResource(
            id = "585972803",
            type = "songs",
            attributes = AppleAttributes(
                name = "All I Want for Christmas Is You",
                artistName = "Mariah Carey",
                albumName = "Merry Christmas",
                durationInMillis = 241_000,
                artwork = AppleArtwork(url = "https://example.com/{w}x{h}.jpg"),
                previews = listOf(ApplePreview("https://example.com/preview.m4a")),
                playParams = ApplePlayParams(id = "585972803", kind = "song", catalogId = ""),
                extendedAssetUrls = AppleAssetUrls(enhancedHls = "https://example.com/master.m3u8"),
            ),
        )
        val track = resource.toTrack("us")
        assertNotNull(track)
        assertEquals("585972803", track!!.catalogId)
        assertEquals("585972803", track.id)
        assertFalse(track.isLibrary)
        assertEquals("https://example.com/master.m3u8", track.enhancedHls)
        assertEquals("https://example.com/preview.m4a", track.previewUrl)
    }

    @Test
    fun librarySongMappingKeepsCatalogIdSeparateFromLibraryId() {
        val resource = AppleResource(
            id = "i.ABC123",
            type = "library-songs",
            attributes = AppleAttributes(
                name = "Saved Song",
                artistName = "Artist",
                playParams = ApplePlayParams(id = "i.ABC123", kind = "song", catalogId = "999001", isLibrary = true),
            ),
        )
        val track = resource.toTrack("gb")
        assertNotNull(track)
        assertEquals("999001", track!!.catalogId)
        assertEquals("i.ABC123", track.libraryId)
        assertTrue(track.isLibrary)
        assertEquals("gb", track.storefront)
    }

    @Test
    fun qualityPreferencesOrderAacAndAlacVariantsProperly() {
        val multiAlacMaster = """
            #EXTM3U
            #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=263899,BANDWIDTH=268099,CODECS="mp4a.40.2",AUDIO="audio-stereo-256"
            P_256.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=137835,CODECS="mp4a.40.2",AUDIO="audio-stereo-128"
            P_128.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=77266,CODECS="mp4a.40.5",AUDIO="audio-HE-stereo-64"
            P_64.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=980000,CODECS="alac",AUDIO="audio-alac-stereo-44100-16"
            P_alac_44_16.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1950000,CODECS="alac",AUDIO="audio-alac-stereo-48000-24"
            P_alac_48_24.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3800000,CODECS="alac",AUDIO="audio-alac-stereo-96000-24"
            P_alac_96_24.m3u8
        """.trimIndent()

        val low = AppleHlsResolver.preferredVariants(multiAlacMaster, AudioQuality.LOW)
        assertEquals("audio-HE-stereo-64", low.first().group)

        val standard = AppleHlsResolver.preferredVariants(multiAlacMaster, AudioQuality.STANDARD)
        assertEquals("audio-stereo-128", standard.first().group)

        val high = AppleHlsResolver.preferredVariants(multiAlacMaster, AudioQuality.HIGH)
        assertEquals("audio-stereo-256", high.first().group)
        assertTrue(high.none { it.isLossless })

        val lossless = AppleHlsResolver.preferredVariants(multiAlacMaster, AudioQuality.LOSSLESS, allowAlac = true)
        assertEquals("audio-alac-stereo-48000-24", lossless.first().group)
        assertEquals("audio-alac-stereo-44100-16", lossless[1].group)
        assertEquals(48_000, lossless.first().sampleRateHz)
        assertEquals(24, lossless.first().bitDepth)
        assertTrue(lossless.first().isLossless)
        assertFalse(lossless.first().isHiRes)

        val hiRes = AppleHlsResolver.preferredVariants(multiAlacMaster, AudioQuality.HI_RES_LOSSLESS, allowAlac = true)
        assertEquals("audio-alac-stereo-96000-24", hiRes.first().group)
        assertTrue(hiRes.first().isHiRes)

        val fallbackNoAlac = AppleHlsResolver.preferredVariants(multiAlacMaster, AudioQuality.HI_RES_LOSSLESS, allowAlac = false)
        assertEquals("audio-stereo-256", fallbackNoAlac.first().group)
        assertTrue(fallbackNoAlac.none { it.isLossless })
    }

    @Test
    fun audioQualityInfoFormatsLabelsCleanly() {
        val aac = AudioQualityInfo(codec = "AAC", bitrateKbps = 256, sampleRateHz = 44_100)
        assertEquals("AAC · 44.1 kHz · 256 kbps", aac.badgeLabel())
        assertEquals("AAC 256k", aac.shortTag())

        val alac = AudioQualityInfo(
            codec = "ALAC",
            bitrateKbps = 1950,
            sampleRateHz = 48_000,
            bitDepth = 24,
            isLossless = true,
        )
        assertEquals("ALAC Lossless · 24-bit/48 kHz · 1950 kbps", alac.badgeLabel())
        assertEquals("ALAC 24b/48k", alac.shortTag())
    }

    @Test
    fun updateCheckerComparesVersionsAndSelectsReleaseApk() {
        assertTrue(UpdateChecker.isNewerVersion("v1.2.0", "1.1.0"))
        assertTrue(UpdateChecker.isNewerVersion("1.10.0", "1.2.0"))
        assertTrue(UpdateChecker.isNewerVersion("1.1.1", "1.1.0"))
        assertTrue(UpdateChecker.isNewerVersion("1.2.0", "1.2.0-beta.1"))
        assertFalse(UpdateChecker.isNewerVersion("1.1.0", "1.1.0"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0.9", "1.1.0"))
        assertFalse(UpdateChecker.isNewerVersion("1.2.0-rc1", "1.2.0"))

        val dto = GitHubReleaseDto(
            tagName = "v1.2.0",
            name = "Sonora 1.2.0",
            body = "Fixes and improvements",
            htmlUrl = "https://github.com/example/Sonora/releases/tag/v1.2.0",
            assets = listOf(
                GitHubReleaseAsset("Sonora-debug.apk", "https://example.com/debug.apk", 25_000_000),
                GitHubReleaseAsset("Sonora-v1.2.0.apk", "https://example.com/release.apk", 3_000_000),
            ),
        )
        val info = UpdateChecker.toReleaseInfo(dto)
        assertEquals("1.2.0", info.version)
        assertEquals("Sonora-v1.2.0.apk", info.apkName)
        assertEquals("https://example.com/release.apk", info.apkUrl)
    }

    @Test
    fun losslessAvailabilityGatingFallsBackToBestSupportedTier() {
        assertEquals(AudioQuality.HIGH, AudioQuality.LOSSLESS.effectiveForDevice(losslessAvailable = false))
        assertEquals(AudioQuality.HIGH, AudioQuality.HI_RES_LOSSLESS.effectiveForDevice(losslessAvailable = false))
        assertEquals(AudioQuality.STANDARD, AudioQuality.STANDARD.effectiveForDevice(losslessAvailable = false))
        assertEquals(AudioQuality.HI_RES_LOSSLESS, AudioQuality.HI_RES_LOSSLESS.effectiveForDevice(losslessAvailable = true))
        assertEquals(AudioQuality.HIGH, AudioQuality.bestSupported(losslessAvailable = false))
        assertEquals(AudioQuality.HI_RES_LOSSLESS, AudioQuality.bestSupported(losslessAvailable = true))
    }

    @Test
    fun transcodedQualityKeepsOutputAndSourceIndications() {
        val transcoded = AudioQualityInfo(
            codec = "FLAC",
            bitrateKbps = 1200,
            sampleRateHz = 96_000,
            bitDepth = 24,
            channels = 2,
            isLossless = true,
            isHiRes = true,
            transcoded = true,
            sourceCodec = "ALAC",
            sourceBitDepth = 24,
            sourceSampleRateHz = 96_000,
            sourceBitrateKbps = 2600,
        )
        assertEquals("FLAC Hi-Res · 24-bit/96 kHz · 1200 kbps · Transcoded from ALAC", transcoded.badgeLabel())
        assertEquals("FLAC Hi-Res · 24-bit/96 kHz · 1200 kbps", transcoded.badgeLabel(includeTranscode = false))
        assertTrue(transcoded.shortTag().contains("transcoded"))
        assertEquals("Transcoded from ALAC", transcoded.transcodeLabel)
        assertTrue(transcoded.sourceSummary.contains("ALAC"))
        assertTrue(transcoded.sourceSummary.contains("24-bit/96 kHz"))
        assertTrue(transcoded.sourceSummary.contains("2600 kbps"))
        assertTrue(transcoded.copy(transcoded = false, sourceCodec = "").badgeLabel().contains("FLAC Hi-Res"))
    }

    @Test
    fun artworkPaletteExtractorHandlesColorfulAndMonochromeCovers() {
        val redBlue = IntArray(100) { i ->
            if (i < 60) 0xFFE53935.toInt() else 0xFF1E88E5.toInt()
        }
        val colorful = extractPaletteFromArgb(redBlue)
        assertTrue(colorful.primary.red > colorful.primary.blue)
        assertTrue(colorful.secondary.blue > colorful.secondary.red)
        assertTrue(colorful.base.red < 0.25f && colorful.base.green < 0.25f && colorful.base.blue < 0.25f)

        val mono = IntArray(100) { 0xFF888888.toInt() }
        val monochrome = extractPaletteFromArgb(mono)
        assertTrue(monochrome.base.red < 0.2f)
        assertTrue(monochrome.primary.red > monochrome.base.red)
    }

    @Test
    fun ttmlAndLrcLyricsParsingAndActiveLineLookup() {
        val sampleTtml = """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body>
                <div>
                  <p begin="00:01.200" end="00:04.500"><span>Walking</span> <span>in</span> <span>the</span> <span>rain &amp; sun</span></p>
                  <p begin="00:05.000" end="00:08.000">Second line</p>
                </div>
              </body>
            </tt>
        """.trimIndent()
        val (ttmlLines, synced) = LyricsRepository.parseTtml(sampleTtml)
        assertTrue(synced)
        assertEquals(2, ttmlLines.size)
        assertEquals(1200L, ttmlLines[0].startMs)
        assertEquals("Walking in the rain & sun", ttmlLines[0].text)
        assertEquals(0, LyricsRepository.activeLineIndex(ttmlLines, 2500L))
        assertEquals(1, LyricsRepository.activeLineIndex(ttmlLines, 5200L))

        val sampleLrc = """
            [00:10.50]First synced line
            [01:02.25]Second synced line
        """.trimIndent()
        val lrcLines = LyricsRepository.parseLrc(sampleLrc)
        assertEquals(2, lrcLines.size)
        assertEquals(10_500L, lrcLines[0].startMs)
        assertEquals(62_250L, lrcLines[1].startMs)
        assertEquals("First synced line", lrcLines[0].text)
        assertEquals(1, LyricsRepository.activeLineIndex(lrcLines, 65_000L))
    }

    @Test
    fun musicDiskCachePersistsAndPrunesEntries() {
        val dir = java.nio.file.Files.createTempDirectory("sonora_disk_cache_test").toFile()
        try {
            val cache = MusicDiskCache(dir, maxFiles = 2)
            val lib = LibraryData(
                playlists = listOf(com.sonora.music.core.Playlist(id = "p.1", title = "Chill", isLibrary = true)),
                songs = listOf(Track(id = "123", title = "Song", artist = "Artist")),
            )
            cache.write("library_us:42", lib, LibraryData.serializer(), savedAt = 1000L)
            val restored = cache.read("library_us:42", LibraryData.serializer())
            assertNotNull(restored)
            assertEquals(1000L, restored!!.savedAt)
            assertEquals("Chill", restored.value.playlists.first().title)
            assertEquals("Song", restored.value.songs.first().title)

            cache.deleteByPrefix("library_")
            assertNull(cache.read("library_us:42", LibraryData.serializer()))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun appleMusicSortOptionsOrderSongsPlaylistsAndAlbums() {
        val tracks = listOf(
            Track(id = "1", title = "Zebra", artist = "Beta", album = "Second", durationMs = 240_000),
            Track(id = "2", title = "Alpha", artist = "Gamma", album = "First", durationMs = 120_000),
            Track(id = "3", title = "Middle", artist = "Alpha", album = "Third", durationMs = 180_000),
        )
        assertEquals(listOf("2", "3", "1"), tracks.sortedByOption(SongSortOption.TITLE_ASC).map { it.id })
        assertEquals(listOf("1", "3", "2"), tracks.sortedByOption(SongSortOption.TITLE_DESC).map { it.id })
        assertEquals(listOf("3", "1", "2"), tracks.sortedByOption(SongSortOption.ARTIST_ASC).map { it.id })
        assertEquals(listOf("2", "1", "3"), tracks.sortedByOption(SongSortOption.ALBUM_ASC).map { it.id })
        assertEquals(listOf("2", "3", "1"), tracks.sortedByOption(SongSortOption.DURATION_ASC).map { it.id })
        assertEquals(listOf("1", "3", "2"), tracks.sortedByOption(SongSortOption.DURATION_DESC).map { it.id })

        val playlists = listOf(
            Playlist(id = "a", title = "Workout", trackCount = 10),
            Playlist(id = "b", title = "Chill", trackCount = 45),
        )
        assertEquals(listOf("b", "a"), playlists.sortedByOption(PlaylistSortOption.TITLE_ASC).map { it.id })
        assertEquals(listOf("b", "a"), playlists.sortedByOption(PlaylistSortOption.TRACK_COUNT_DESC).map { it.id })

        val albums = listOf(
            Album(id = "x", title = "Old", artist = "B", releaseDate = "2018-05-01", dateAdded = "2024-01-10T10:00:00Z"),
            Album(id = "y", title = "New", artist = "A", releaseDate = "2025-11-12", dateAdded = "2025-08-22T15:30:00Z"),
        )
        assertEquals(listOf("y", "x"), albums.sortedByOption(AlbumSortOption.RELEASE_DATE_DESC).map { it.id })
        assertEquals(listOf("y", "x"), albums.sortedByOption(AlbumSortOption.ARTIST_ASC).map { it.id })
        assertEquals(listOf("y", "x"), albums.sortedByOption(AlbumSortOption.DATE_ADDED_DESC).map { it.id })
        assertEquals(listOf("x", "y"), albums.sortedByOption(AlbumSortOption.DATE_ADDED_ASC).map { it.id })

        val datedTracks = listOf(
            Track(id = "t1", title = "Oldest", artist = "A", dateAdded = "2023-02-01T00:00:00Z"),
            Track(id = "t2", title = "Newest", artist = "B", dateAdded = "2026-03-14T12:00:00Z"),
            Track(id = "t3", title = "Middle", artist = "C", dateAdded = "2024-09-05T08:00:00Z"),
        )
        assertEquals(listOf("t2", "t3", "t1"), datedTracks.sortedByOption(SongSortOption.DATE_ADDED_DESC).map { it.id })
        assertEquals(listOf("t1", "t3", "t2"), datedTracks.sortedByOption(SongSortOption.DATE_ADDED_ASC).map { it.id })
        // Fallback when dateAdded metadata is absent uses list order / reversed order.
        assertEquals(listOf("3", "2", "1"), tracks.sortedByOption(SongSortOption.DATE_ADDED_DESC).map { it.id })
        assertEquals(listOf("1", "2", "3"), tracks.sortedByOption(SongSortOption.DATE_ADDED_ASC).map { it.id })

        val datedPlaylists = listOf(
            Playlist(id = "p1", title = "First", dateAdded = "2024-01-01T00:00:00Z", lastModifiedDate = "2026-06-15T10:00:00Z"),
            Playlist(id = "p2", title = "Latest", dateAdded = "2025-12-01T00:00:00Z", lastModifiedDate = "2025-12-02T08:00:00Z"),
        )
        assertEquals(listOf("p2", "p1"), datedPlaylists.sortedByOption(PlaylistSortOption.DATE_ADDED_DESC).map { it.id })
        assertEquals(listOf("p1", "p2"), datedPlaylists.sortedByOption(PlaylistSortOption.DATE_ADDED_ASC).map { it.id })
        assertEquals(listOf("p1", "p2"), datedPlaylists.sortedByOption(PlaylistSortOption.LAST_MODIFIED_DESC).map { it.id })
        assertEquals(listOf("p2", "p1"), datedPlaylists.sortedByOption(PlaylistSortOption.LAST_MODIFIED_ASC).map { it.id })

        // Server-ordered Recently Added tracks (addedOrder 0 = newest) stay synchronized even without dateAdded strings.
        val serverOrderedTracks = listOf(
            Track(id = "s1", title = "Newest", artist = "A", addedOrder = 0),
            Track(id = "s2", title = "Middle", artist = "B", addedOrder = 1),
            Track(id = "s3", title = "Oldest", artist = "C", addedOrder = 2),
        )
        assertEquals(listOf("s1", "s2", "s3"), serverOrderedTracks.sortedByOption(SongSortOption.DATE_ADDED_DESC).map { it.id })
        assertEquals(listOf("s3", "s2", "s1"), serverOrderedTracks.sortedByOption(SongSortOption.DATE_ADDED_ASC).map { it.id })
    }

    @Test
    fun parseByteRangeSpecPreservesMissingOffsetForContinuation() {
        assertEquals(497419L to 1124L, AppleHlsResolver.parseByteRangeSpec("497419@1124"))
        assertEquals(494339L to null, AppleHlsResolver.parseByteRangeSpec("494339"))
        assertEquals(494339L to 0L, AppleHlsResolver.parseByteRange("494339"))
    }

    @Test
    fun masterParsingExtractsAlacFromExtXMediaAudioRenditions() {
        val mediaOnlyMaster = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio-alac-stereo-48000-24",NAME="Lossless",URI="P_alac_media.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=268099,CODECS="mp4a.40.2",AUDIO="audio-stereo-256"
            P_256.m3u8
        """.trimIndent()
        val variants = AppleHlsResolver.preferredVariants(mediaOnlyMaster, AudioQuality.LOSSLESS, allowAlac = true)
        assertEquals(2, variants.size)
        assertTrue(variants.first().isLossless)
        assertEquals("P_alac_media.m3u8", variants.first().uri)
        assertEquals(48_000, variants.first().sampleRateHz)
        assertEquals(24, variants.first().bitDepth)
    }

    @Test
    fun parseSongCreditsJsonExtractsCategoriesAndRoles() {
        val sample = """
            {
              "data": [
                {
                  "id": "performing-artists",
                  "type": "credits",
                  "attributes": { "category": "Performing Artists" },
                  "relationships": {
                    "credit-artists": {
                      "data": [
                        { "id": "1", "attributes": { "name": "Alice Duport-Percier", "roleNames": ["Vocals"] } }
                      ]
                    }
                  }
                },
                {
                  "id": "composition",
                  "type": "credits",
                  "attributes": { "category": "Composition & Lyrics" },
                  "relationships": {
                    "credit-artists": {
                      "data": [
                        { "id": "2", "attributes": { "name": "Lorien Testard", "roleNames": ["Composer", "Producer"] } }
                      ]
                    }
                  }
                }
              ]
            }
        """.trimIndent()
        val groups = AppleMusicApi.parseSongCreditsJson(sample)
        assertEquals(2, groups.size)
        assertEquals("Performing Artists", groups[0].category)
        assertEquals("Alice Duport-Percier", groups[0].contributors.first().name)
        assertEquals(listOf("Vocals"), groups[0].contributors.first().roles)
        assertEquals("Composition & Lyrics", groups[1].category)
        assertEquals(listOf("Composer", "Producer"), groups[1].contributors.first().roles)
    }

    @Test
    fun losslessQualityRequiresNativeFairPlaySignIn() {
        assertEquals(AudioQuality.LOSSLESS, AudioQuality.LOSSLESS.effectiveForDevice(true, true))
        assertEquals(
            AudioQuality.HI_RES_LOSSLESS,
            AudioQuality.HI_RES_LOSSLESS.effectiveForDevice(true, true),
        )
        assertEquals(AudioQuality.HIGH, AudioQuality.LOSSLESS.effectiveForDevice(true, false))
        assertEquals(AudioQuality.HIGH, AudioQuality.HI_RES_LOSSLESS.effectiveForDevice(true, false))
        assertEquals(AudioQuality.HIGH, AudioQuality.LOSSLESS.effectiveForDevice(false, true))
        assertEquals(AudioQuality.HIGH, AudioQuality.LOSSLESS.effectiveForDevice(false, false))
        assertEquals(AudioQuality.HIGH, AudioQuality.HIGH.effectiveForDevice(false, false))
        assertEquals(AudioQuality.HI_RES_LOSSLESS, AudioQuality.bestSupported(true, true))
        assertEquals(AudioQuality.HIGH, AudioQuality.bestSupported(true, false))
        assertEquals(AudioQuality.HIGH, AudioQuality.bestSupported(false, true))
    }

    @Test
    fun inferredBitrateFromAudioGroupPopulatesAacLabels() {
        val missingBitrate = AudioQualityInfo(codec = "AAC", group = "audio-stereo-256")
        assertEquals(256, missingBitrate.effectiveBitrateKbps)
        assertEquals("AAC 256k", missingBitrate.shortTag())
        assertTrue(missingBitrate.badgeLabel().contains("256 kbps"))

        val explicit = AudioQualityInfo(codec = "AAC", bitrateKbps = 128, group = "audio-stereo-256")
        assertEquals(128, explicit.effectiveBitrateKbps)
        assertEquals("AAC 128k", explicit.shortTag())

        val unknown = AudioQualityInfo(codec = "AAC")
        assertEquals(0, unknown.effectiveBitrateKbps)
        assertEquals("AAC", unknown.shortTag())
    }

    private fun hex(value: String): ByteArray =
        ByteArray(value.length / 2) { i -> value.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}
