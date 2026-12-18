package com.daffyderp.rhylotic.feature.update

import org.json.JSONObject

data class ReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
)

object ReleaseParser {
    /** Tags look like `v0.1.42`; the last number is the version code CI gave that build. */
    private val tagCode = Regex("""(\d+)\s*$""")

    fun parse(json: String): ReleaseInfo? {
        val o = JSONObject(json)
        val tag = o.optString("tag_name")
        val code = tagCode.find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val assets = o.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name").endsWith(".apk")) {
                return ReleaseInfo(
                    versionCode = code,
                    versionName = tag.removePrefix("v"),
                    notes = o.optString("body").trim(),
                    apkUrl = a.getString("browser_download_url"),
                    apkSize = a.optLong("size"),
                )
            }
        }
        return null
    }
}
