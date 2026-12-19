package com.storm.shijuan.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 内置官方书源加密保险箱。
 * 对精心适配逆向挖掘出的源站规则、防屏蔽头与直通路径进行 AES-128-CBC 强力混淆加密，
 * 防止被反编译逆向工具提取明文规则与域名。
 */
object BuiltinSourceVault {

    private val K_PARTS = byteArrayOf(
        0x53, 0x68, 0x69, 0x6a, 0x75, 0x61, 0x6e, 0x53,
        0x65, 0x63, 0x72, 0x65, 0x74, 0x32, 0x30, 0x32,
    )
    private val IV_PARTS = byteArrayOf(
        0x53, 0x74, 0x6f, 0x72, 0x6d, 0x53, 0x6e, 0x6f,
        0x77, 0x49, 0x56, 0x5f, 0x32, 0x30, 0x32, 0x36,
    )

    private const val PAYLOAD = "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"

    fun load(): List<Source> {
        return runCatching {
            val encryptedBytes = runCatching {
                java.util.Base64.getDecoder().decode(PAYLOAD)
            }.getOrElse {
                android.util.Base64.decode(PAYLOAD, android.util.Base64.DEFAULT)
            }
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            val keySpec = SecretKeySpec(K_PARTS, "AES")
            val ivSpec = IvParameterSpec(IV_PARTS)
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
            val compressed = cipher.doFinal(encryptedBytes)

            val jsonStr = GZIPInputStream(ByteArrayInputStream(compressed)).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONArray(jsonStr)
            val list = ArrayList<Source>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(parseSource(o))
            }
            list
        }.getOrElse {
            it.printStackTrace()
            emptyList()
        }
    }

    private fun parseSource(o: JSONObject): Source {
        val searchObj = o.optJSONObject("search")
        val searchRule = if (searchObj != null) {
            val fieldsMap = mutableMapOf<String, String>()
            searchObj.optJSONObject("fields")?.let { fo ->
                fo.keys().forEach { k -> fieldsMap[k] = fo.optString(k) }
            }
            val extraUrlsList = mutableListOf<String>()
            searchObj.optJSONArray("extraUrls")?.let { eu ->
                for (j in 0 until eu.length()) extraUrlsList.add(eu.optString(j))
            }
            SearchRule(
                url = searchObj.optString("url"),
                method = searchObj.optString("method", "GET"),
                body = searchObj.optString("body"),
                list = searchObj.optString("list"),
                fields = fieldsMap,
                auto = searchObj.optBoolean("auto", false),
                extraUrls = extraUrlsList,
                keyCharset = searchObj.optString("keyCharset", "utf-8"),
            )
        } else null

        val detailObj = o.optJSONObject("detail")
        val detailRule = if (detailObj != null) {
            DetailRule(
                name = detailObj.optString("name"),
                author = detailObj.optString("author"),
                cover = detailObj.optString("cover"),
                intro = detailObj.optString("intro"),
            )
        } else null

        val tocObj = o.optJSONObject("toc")
        val tocRule = if (tocObj != null) {
            TocRule(
                list = tocObj.optString("list"),
                name = tocObj.optString("name", "@text"),
                url = tocObj.optString("url", "@href"),
                page = tocObj.optString("page"),
                link = tocObj.optString("link"),
                skip = tocObj.optString("skip"),
                volume = tocObj.optString("volume"),
                skipVolume = tocObj.optString("skipVolume"),
                nextPage = tocObj.optString("nextPage"),
                maxPages = tocObj.optInt("maxPages", 50),
            )
        } else null

        val contentObj = o.optJSONObject("content")
        val contentRule = if (contentObj != null) {
            ContentRule(
                body = contentObj.optString("body"),
                next = contentObj.optString("next"),
            )
        } else null

        val reqObj = o.optJSONObject("requestProfile")
        val reqProfile = if (reqObj != null) {
            val ehMap = mutableMapOf<String, String>()
            reqObj.optJSONObject("extraHeaders")?.let { eho ->
                eho.keys().forEach { k -> ehMap[k] = eho.optString(k) }
            }
            SourceRequestProfile(
                userAgent = reqObj.optString("userAgent"),
                accept = reqObj.optString("accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"),
                referer = reqObj.optString("referer"),
                cookie = reqObj.optString("cookie"),
                deviceType = reqObj.optString("deviceType", "AUTO"),
                extraHeaders = ehMap,
            )
        } else null

        val mirrorsList = mutableListOf<String>()
        o.optJSONArray("mirrors")?.let { ma ->
            for (j in 0 until ma.length()) mirrorsList.add(ma.optString(j))
        }

        return Source(
            id = o.optString("id"),
            name = o.optString("name"),
            group = o.optString("group"),
            base = o.optString("base"),
            mirrors = mirrorsList,
            charset = o.optString("charset", "utf-8"),
            status = o.optString("status", "local"),
            note = o.optString("note"),
            search = searchRule,
            detail = detailRule,
            toc = tocRule,
            content = contentRule,
            apiKind = o.optString("apiKind"),
            enabledByDefault = if (o.optString("id") == "esjzone") false else o.optBoolean("enabledByDefault", false),
            probeKeyword = o.optString("probeKeyword"),
            probeUrl = o.optString("probeUrl"),
            probeMode = o.optString("probeMode", "SEARCH"),
            userAgent = o.optString("userAgent"),
            renderMode = o.optString("renderMode", "HTTP"),
            requestProfile = reqProfile,
        )
    }
}
