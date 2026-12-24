package com.personal.schedule.data.import

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

object ScheduleCaptureScript {
    private val script = """
        (function () {
          if (location.hostname !== '__SCHOOL_HOST__') return;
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

    fun install(webView: WebView, schoolHost: String, allowedOrigin: String, extraScript: String? = null) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(webView, buildScript(schoolHost, extraScript), setOf(allowedOrigin))
        }
    }

    fun installNow(webView: WebView, schoolHost: String, extraScript: String? = null) {
        webView.evaluateJavascript(buildScript(schoolHost, extraScript), null)
    }

    internal fun buildScript(schoolHost: String, extraScript: String? = null): String {
        val core = script.replace("__SCHOOL_HOST__", schoolHost.replace("'", "").replace("\\", ""))
        return if (extraScript.isNullOrBlank()) core else "$extraScript\n$core"
    }

    const val DRAIN = """
        (function () {
          var pages = [];
          var responses = [];
          var seen = [];
          function collect(win, depth) {
            if (!win || depth > 5) return;
            var doc = win.document;
            var url = '';
            var html = '';
            try { url = doc.location.href; } catch (error) {}
            try { html = doc.documentElement ? doc.documentElement.outerHTML : ''; } catch (error) {}
            pages.push({url: url, html: html});
            try {
              if (typeof win.__personalScheduleDrainCapture === 'function') responses = responses.concat(win.__personalScheduleDrainCapture());
            } catch (error) {}
            try {
              var frames = win.frames || [];
              for (var i = 0; i < frames.length; i++) {
                var frame = frames[i];
                var frameUrl = '';
                try { frameUrl = frame.location.href; } catch (error) {}
                if (frameUrl && seen.indexOf(frameUrl) >= 0) continue;
                if (frameUrl) seen.push(frameUrl);
                collect(frame, depth + 1);
              }
            } catch (error) {}
          }
          collect(window, 0);
          var htmlParts = [];
          for (var j = 0; j < pages.length; j++) {
            htmlParts.push('<!-- frame ' + (j + 1) + ': ' + pages[j].url + ' -->\n' + pages[j].html);
          }
          return JSON.stringify({responses: responses, html: htmlParts.join('\n'), url: location.href});
        })()
    """

    const val FIND_COURSE_LINKS = """
        (function () {
          var links = [];
          var seen = {};
          function scan(doc, depth) {
            if (!doc || depth > 5) return;
            var base = '';
            try { base = doc.baseURI || doc.URL || location.href; } catch (error) {}
            try {
              var nodes = doc.querySelectorAll('a[href], area[href]');
              for (var i = 0; i < nodes.length; i++) {
                var node = nodes[i];
                var text = (node.innerText || node.textContent || node.getAttribute('title') || node.getAttribute('alt') || '').replace(/\s+/g, '');
                var href = node.getAttribute('href') || '';
                if (!href || href.charAt(0) === '#' || /^javascript:/i.test(href)) continue;
                if (!/课表|我的课程|课程查询|课程安排/.test(text)) continue;
                try {
                  var absolute = new URL(href, base).href;
                  if (!/^https?:/i.test(absolute) || seen[absolute]) continue;
                  seen[absolute] = true;
                  links.push({text: text.slice(0, 60), href: absolute});
                } catch (error) {}
              }
            } catch (error) {}
            try {
              var frames = doc.defaultView ? doc.defaultView.frames : null;
              for (var j = 0; j < frames.length; j++) scan(frames[j].document, depth + 1);
            } catch (error) {}
          }
          scan(document, 0);
          links.sort(function (a, b) {
            function score(item) {
              if (item.text.indexOf('我的课表') >= 0) return 0;
              if (item.text.indexOf('课表查询') >= 0 || item.text.indexOf('课程表') >= 0) return 1;
              return 2;
            }
            return score(a) - score(b);
          });
          return JSON.stringify(links.slice(0, 20));
        })()
    """
}
