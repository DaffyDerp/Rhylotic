package com.daffyderp.rhylotic.feature.update

import org.junit.Assert.assertEquals
import org.junit.Test

// org.json on the JVM test classpath is a stub, so the real library is added for tests (see build.gradle.kts).
class ReleaseParserTest {
    @Test fun readsCodeFromTagAndPicksApk() {
        val json = """{"tag_name":"v0.1.42","body":"Fixes","assets":[
            {"name":"notes.txt","browser_download_url":"https://x/notes.txt","size":3},
            {"name":"Rhylotic-42.apk","browser_download_url":"https://x/r.apk","size":1234}]}"""
        val info = ReleaseParser.parse(json)!!
        assertEquals(42, info.versionCode)
        assertEquals("0.1.42", info.versionName)
        assertEquals("https://x/r.apk", info.apkUrl)
    }
}
