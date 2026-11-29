package com.personal.schedule.data.import

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

object ScheduleCaptureScript {
    private val script = """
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
          if (window.__personalScheduleCaptureInstalled) return;
          window.__personalScheduleCaptureInstalled = true;
          var entries = [];
          var maxEntries = 20;
          var maxBodyLength = 1000000;
          var ttl = 300000;
          Object.defineProperty(window, '__personalScheduleCaptureEntries', {
            get: function () { return entries; },
            configurable: false
          });
          window.__personalScheduleDrainCapture = function () {
            var result = entries.slice();
            entries = [];
            return result;
          };

          function remember(url, type, status, body) {
            if (!type || type.toLowerCase().indexOf('json') < 0 || typeof body !== 'string') return;
            if (body.length > maxBodyLength) body = body.slice(0, maxBodyLength);
            entries.push({url: String(url), contentType: String(type), status: status, body: body, sequence: Date.now()});
            entries = entries.filter(function (entry) { return Date.now() - entry.sequence < ttl; }).slice(-maxEntries);
          }

          if (!window.fetch || !window.fetch.__personalScheduleWrapped) {
            var originalFetch = window.fetch;
            var wrappedFetch = function () {
              var args = arguments;
              return originalFetch.apply(this, args).then(function (response) {
                try {
                  var copy = response.clone();
                  var type = response.headers.get('content-type') || '';
                  if (type.toLowerCase().indexOf('json') >= 0) {
                    copy.text().then(function (body) {
                      var request = args[0];
                      var url = typeof request === 'string' ? request : (request && request.url) || '';
                      if (new URL(url, location.href).origin === location.origin) remember(url, type, response.status, body);
                    }).catch(function () {});
                  }
                } catch (error) {}
                return response;
              });
            };
            wrappedFetch.__personalScheduleWrapped = true;
            window.fetch = wrappedFetch;
          }

          var originalOpen = XMLHttpRequest.prototype.open;
          var originalSend = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.open = function () {
            this.__personalScheduleUrl = arguments[1];
            return originalOpen.apply(this, arguments);
          };
          XMLHttpRequest.prototype.send = function () {
            var xhr = this;
            xhr.addEventListener('loadend', function () {
              try {
                var type = xhr.getResponseHeader('content-type') || '';
                var url = new URL(xhr.__personalScheduleUrl || '', location.href);
                if (url.origin === location.origin && type.toLowerCase().indexOf('json') >= 0) {
                  remember(url.href, type, xhr.status, xhr.responseText);
                }
              } catch (error) {}
            });
            return originalSend.apply(this, arguments);
          };
        })();
    """.trimIndent()

    fun install(webView: WebView, schoolHost: String, allowedOrigin: String) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(webView, scriptForHost(schoolHost), setOf(allowedOrigin))
        }
    }

    fun installNow(webView: WebView, schoolHost: String) {
        webView.evaluateJavascript(scriptForHost(schoolHost), null)
    }

    private fun scriptForHost(schoolHost: String): String =
        script.replace("__SCHOOL_HOST__", schoolHost.replace("'", "").replace("\\", ""))

    const val CAPTURE = """
        (function () {
          return JSON.stringify({
            responses: window.__personalScheduleCaptureInstalled ? window.__personalScheduleCaptureEntries || [] : [],
            html: document.documentElement ? document.documentElement.outerHTML : '',
            url: location.href
          });
        })()
    """

    const val DRAIN = """
        (function () {
          var result = JSON.stringify({
            responses: window.__personalScheduleDrainCapture ? window.__personalScheduleDrainCapture() : [],
            html: document.documentElement ? document.documentElement.outerHTML : '',
            url: location.href
          });
          return result;
        })()
    """
}
