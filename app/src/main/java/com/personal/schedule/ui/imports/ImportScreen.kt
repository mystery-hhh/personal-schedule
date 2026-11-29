package com.personal.schedule.ui.imports

import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.personal.schedule.ScheduleApplication
import com.personal.schedule.data.import.CaptureResult
import com.personal.schedule.data.import.ScheduleCaptureScript
import com.personal.schedule.ui.MessageScreen
import com.personal.schedule.ui.navigation.LocalNavController
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class CourseLink(val text: String, val href: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as ScheduleApplication
    val vm: ImportViewModel = viewModel(factory = viewModelFactory { initializer { ImportViewModel(application.container) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageError by remember { mutableStateOf("") }
    var webInfo by remember { mutableStateOf("") }
    var jsMessage by remember { mutableStateOf("") }
    val json = remember { Json { ignoreUnknownKeys = true } }
    val entryUrl = remember(state.settings.schoolUrl) {
        val raw = state.settings.schoolUrl.trim()
        if (raw.isBlank()) {
            ""
        } else {
            val uri = Uri.parse(raw)
            val host = uri.host.orEmpty()
            val origin = if (host.isBlank()) {
                ""
            } else {
                buildString {
                    append(uri.scheme ?: "http").append("://").append(host)
                    if (uri.port != -1) append(":").append(uri.port)
                }
            }
            when {
                origin.isBlank() -> raw
                uri.path?.contains("jsxsd") == true -> "$origin/jsxsd/"
                else -> "$origin/"
            }
        }
    }
    LaunchedEffect(state.imported) { if (state.imported) navController.popBackStack() }

    fun captureCourses() {
        webView?.evaluateJavascript(ScheduleCaptureScript.DRAIN) { encoded ->
            runCatching {
                val raw = json.decodeFromString<String>(encoded)
                val capture = json.decodeFromString<CaptureResult>(raw)
                vm.preview(capture)
            }.onFailure { vm.error("无法解析页面数据：${it.message}") }
        } ?: vm.error("WebView 尚未就绪")
    }

    fun openCoursePage() {
        vm.clearResult()
        val view = webView
        if (view == null) {
            vm.error("WebView 尚未就绪")
            return
        }
        view.evaluateJavascript(ScheduleCaptureScript.FIND_COURSE_LINKS) { encoded ->
            val links = runCatching { json.decodeFromString<List<CourseLink>>(encoded) }.getOrDefault(emptyList())
            val link = links.firstOrNull()
            if (link != null) {
                webInfo = "正在打开：${link.text}"
                jsMessage = ""
                view.loadUrl(link.href)
            } else {
                jsMessage = "未找到课表菜单，请在网页中手动打开“课程表/我的课表”"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("官网导入") },
                navigationIcon = { IconButton(onClick = navController::popBackStack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                actions = {
                    TextButton(onClick = { if (entryUrl.isNotBlank()) webView?.loadUrl(entryUrl) }) { Text("登录页") }
                    TextButton(onClick = ::openCoursePage) { Text("课表") }
                    TextButton(onClick = ::captureCourses) { Text("捕获") }
                },
            )
        },
    ) { padding ->
        if (state.settings.schoolUrl.isBlank()) {
            MessageScreen("请先设置学校教务系统网址", "在设置页填写官网地址后，再回来登录并导入课程")
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "登录后点右上角「课表」自动打开课表页；若未找到菜单，请在网页中进入「课程表/我的课表」，再点「捕获」。登录信息仅保留在 WebView 中。",
                style = MaterialTheme.typography.bodySmall,
            )
            if (pageError.isNotBlank()) Text("页面提示：$pageError", color = MaterialTheme.colorScheme.error)
            if (webInfo.isNotBlank()) Text(webInfo, style = MaterialTheme.typography.bodySmall)
            if (jsMessage.isNotBlank()) Text("脚本提示：$jsMessage", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            if (webInfo.startsWith("页面空白")) {
                OutlinedButton(onClick = { webView?.loadUrl(entryUrl) }) { Text("重新加载登录页") }
            }
            if (state.importing) CircularProgressIndicator()
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            val result = state.result
            if (result == null) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { factoryContext ->
                        WebView(factoryContext).apply {
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            val schoolUri = Uri.parse(state.settings.schoolUrl)
                            val allowedHost = schoolUri.host
                            val allowedOrigin = buildString {
                                append(schoolUri.scheme).append("://").append(allowedHost)
                                if (schoolUri.port != -1) append(":").append(schoolUri.port)
                            }
                            settings.javaScriptEnabled = true
                            settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.textZoom = 85
                            if (allowedHost != null) ScheduleCaptureScript.install(this, allowedHost, allowedOrigin)
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView, newProgress: Int) {
                                    if (newProgress < 100) webInfo = "加载中 $newProgress%"
                                }

                                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                                    val text = message.message()
                                    if (text.isNotBlank()) jsMessage = text.take(160)
                                    return true
                                }

                                override fun onJsAlert(view: WebView, url: String, message: String, result: JsResult): Boolean {
                                    jsMessage = message.take(160)
                                    result.confirm()
                                    return true
                                }

                                override fun onJsConfirm(view: WebView, url: String, message: String, result: JsResult): Boolean {
                                    jsMessage = message.take(160)
                                    result.confirm()
                                    return true
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    return request.url.scheme !in setOf("http", "https")
                                }

                                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                    if (allowedHost != null) ScheduleCaptureScript.installNow(view, allowedHost)
                                    pageError = ""
                                    webInfo = "加载中…"
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    if (allowedHost != null) ScheduleCaptureScript.installNow(view, allowedHost)
                                    view.evaluateJavascript("document.body ? document.body.innerText.slice(0, 4000) : ''") { encoded ->
                                        val body = runCatching { json.decodeFromString<String>(encoded) }.getOrNull()
                                        when {
                                            body.isNullOrBlank() -> webInfo = "页面空白：$url"
                                            body.trimStart().startsWith("{") -> {
                                                val message = runCatching { org.json.JSONObject(body).optString("msgContent") }.getOrNull()
                                                if (!message.isNullOrBlank()) pageError = "登录提示：$message" else webInfo = "已加载：$url"
                                            }
                                            else -> webInfo = "已加载：$url"
                                        }
                                    }
                                    view.evaluateJavascript("(function(){var m=document.getElementById('showMsg');return m?m.innerText:'';})()") { msgEncoded ->
                                        val msg = runCatching { json.decodeFromString<String>(msgEncoded) }.getOrNull()
                                            ?.replace('\u00A0', ' ')?.trim().orEmpty()
                                        if (msg.isNotBlank() && msg != "请先登录系统") pageError = "登录提示：$msg"
                                    }
                                }

                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                                    if (request.isForMainFrame) pageError = "HTTP ${errorResponse.statusCode}：${request.url}"
                                }

                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                    if (request.isForMainFrame) pageError = "加载失败：${error.description}"
                                }
                            }
                            loadUrl(entryUrl)
                            webView = this
                        }
                    },
                )
            } else {
                Text("识别到 ${result.courses.size} 门课程", style = MaterialTheme.typography.titleMedium)
                if (result.courses.isEmpty()) {
                    Text("当前页面不是课表页。请点右上角「课表」，或在官网进入「课程表/我的课表」后再捕获。", color = MaterialTheme.colorScheme.error)
                }
                result.warnings.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(result.courses, key = { it.sourceKey }) { course ->
                        Card {
                            Column(Modifier.padding(12.dp)) {
                                Text(course.name, style = MaterialTheme.typography.titleSmall)
                                Text("周${"一二三四五六日"[course.dayOfWeek - 1]} · ${course.startSection}-${course.endSection}节")
                                Text("${course.teacher.ifBlank { "教师待定" }} · ${course.location.ifBlank { "教室待定" }}")
                                Text("第 ${course.weeks.joinToString(",")} 周")
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            vm.clearResult()
                            webView?.reload()
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("重新捕获") }
                    Button(
                        onClick = vm::commit,
                        enabled = result.courses.isNotEmpty() && result.complete,
                        modifier = Modifier.weight(1f),
                    ) { Text("确认导入") }
                }
            }
        }
    }
}
