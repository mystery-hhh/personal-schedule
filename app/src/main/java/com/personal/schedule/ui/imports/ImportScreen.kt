package com.personal.schedule.ui.imports

import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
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
import kotlinx.serialization.json.Json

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
    val json = remember { Json { ignoreUnknownKeys = true } }
    val entryUrl = remember(state.settings.schoolUrl) {
        if (state.settings.schoolUrl.isBlank()) {
            ""
        } else {
            Uri.parse(state.settings.schoolUrl).buildUpon()
                .path("/")
                .clearQuery()
                .fragment(null)
                .build()
                .toString()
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("官网导入") },
                navigationIcon = { IconButton(onClick = navController::popBackStack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                actions = {
                    TextButton(onClick = { if (entryUrl.isNotBlank()) webView?.loadUrl(entryUrl) }) { Text("登录页") }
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
                "请先登录，再打开课程表页面。登录信息仅保留在 WebView 中。",
                style = MaterialTheme.typography.bodySmall,
            )
            if (pageError.isNotBlank()) Text("页面提示：$pageError", color = MaterialTheme.colorScheme.error)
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
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    return request.url.scheme !in setOf("http", "https") ||
                                        (allowedHost != null && !request.url.host.equals(allowedHost, ignoreCase = true))
                                }

                                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                    if (allowedHost != null) ScheduleCaptureScript.installNow(view, allowedHost)
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    if (allowedHost != null) ScheduleCaptureScript.installNow(view, allowedHost)
                                    view.evaluateJavascript("document.body ? document.body.innerText : ''") { encoded ->
                                        val body = runCatching { json.decodeFromString<String>(encoded) }.getOrNull()
                                        if (!body.isNullOrBlank() && body.trimStart().startsWith("{")) {
                                            val message = runCatching { org.json.JSONObject(body).optString("msgContent") }.getOrNull()
                                            if (!message.isNullOrBlank()) pageError = "登录提示：$message"
                                        }
                                    }
                                }

                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                    if (request.isForMainFrame) pageError = error.description.toString()
                                }
                            }
                            loadUrl(entryUrl)
                            webView = this
                        }
                    },
                )
            } else {
                Text("识别到 ${result.courses.size} 门课程", style = MaterialTheme.typography.titleMedium)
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
                            webView?.loadUrl(entryUrl)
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
