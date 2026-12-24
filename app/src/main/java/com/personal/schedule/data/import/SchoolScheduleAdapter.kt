package com.personal.schedule.data.import

import com.personal.schedule.data.settings.TermSettings
import java.net.URI

interface SchoolScheduleAdapter {
    fun resolveEntryUrl(schoolUrl: String): String = schoolUrl.trim()
    fun compatScript(schoolHost: String): String? = null
    fun parse(capture: CaptureResult, settings: TermSettings): ParseResult
}

object GenericSchoolScheduleAdapter : SchoolScheduleAdapter {
    override fun parse(
        capture: CaptureResult,
        settings: TermSettings,
    ): ParseResult = ScheduleParser.parse(capture, settings)
}

object QiangzhiJsxsdAdapter : SchoolScheduleAdapter {
    private val legacyLoginCompatScript = """
        (function () {
          if (location.hostname !== '__SCHOOL_HOST__') return;
          window.login = window.login || function () {};
          if (typeof window.encodeInp !== 'function') {
            window.encodeInp = function (input) {
              var keyStr = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=';
              var output = '';
              var chr1, chr2, chr3, enc1, enc2, enc3, enc4;
              var i = 0;
              do {
                chr1 = input.charCodeAt(i++);
                chr2 = input.charCodeAt(i++);
                chr3 = input.charCodeAt(i++);
                enc1 = chr1 >> 2;
                enc2 = ((chr1 & 3) << 4) | (chr2 >> 4);
                enc3 = ((chr2 & 15) << 2) | (chr3 >> 6);
                enc4 = chr3 & 63;
                if (isNaN(chr2)) { enc3 = enc4 = ''; }
                else if (isNaN(chr3)) { enc4 = ''; }
                output += keyStr.charAt(enc1) + keyStr.charAt(enc2) + keyStr.charAt(enc3) + keyStr.charAt(enc4);
              } while (i < input.length);
              return output;
            };
          }
        })();
    """.trimIndent()

    fun matches(schoolUrl: String): Boolean =
        schoolUrl.contains("/jsxsd", ignoreCase = true)

    override fun resolveEntryUrl(schoolUrl: String): String {
        val raw = schoolUrl.trim()
        if (raw.isBlank()) return ""
        val uri = runCatching { URI(raw) }.getOrNull() ?: return raw
        val host = uri.host ?: return raw
        val scheme = uri.scheme ?: "http"
        val portSuffix = if (uri.port != -1) ":${uri.port}" else ""
        return "$scheme://$host$portSuffix/jsxsd/"
    }

    override fun compatScript(schoolHost: String): String =
        legacyLoginCompatScript.replace("__SCHOOL_HOST__", schoolHost.replace("'", "").replace("\\", ""))

    override fun parse(
        capture: CaptureResult,
        settings: TermSettings,
    ): ParseResult = ScheduleParser.parse(capture, settings)
}

object SchoolAdapterRegistry {
    fun forUrl(schoolUrl: String): SchoolScheduleAdapter =
        if (QiangzhiJsxsdAdapter.matches(schoolUrl)) QiangzhiJsxsdAdapter else GenericSchoolScheduleAdapter
}
