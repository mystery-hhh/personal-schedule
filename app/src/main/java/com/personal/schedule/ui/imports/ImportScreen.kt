package com.personal.schedule.ui.imports

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.personal.schedule.ScheduleApplication
import com.personal.schedule.data.import.ScheduleCaptureScript
import com.personal.schedule.ui.MessageScreen
import com.personal.schedule.ui.navigation.LocalNavController
import com.personal.schedule.ui.navigation.Routes
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONObject

@Serializable
internal data class CourseLink(val text: String, val href: String)

internal fun decodeCourseLinks(
    encoded: String?,
    json: Json = Json { ignoreUnknownKeys = true },
): List<CourseLink> {
    val trimmed = encoded?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed == "null") return emptyList()
    val payload = if (trimmed.startsWith("\"")) {
        runCatching { json.decodeFromString<String>(trimmed) }.getOrNull() ?: return emptyList()
    } else {
        trimmed
    }
    return runCatching { json.decodeFromString<List<CourseLink>>(payload) }
        .getOrDefault(emptyList())
        .filter { it.href.isNotBlank() }
}

private data class PendingJsConfirm(
    val message: String,
    val result: JsResult,
)

internal fun isAllowedImportNavigation(
    targetScheme: String?,
    targetHost: String?,
    schoolScheme: String?,
    schoolHost: String?,
): Boolean = when (targetScheme?.lowercase()) {
    "https" -> !targetHost.isNullOrBlank()
    "http" -> schoolScheme.equals("http", ignoreCase = true) &&
        !schoolHost.isNullOrBlank() &&
        targetHost.equals(schoolHost, ignoreCase = true)
    else -> false
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as ScheduleApplication
    val vm: ImportViewModel = viewModel(factory = viewModelFactory { initializer { ImportViewModel(application.container) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var pendingConfirm by remember { mutableStateOf<PendingJsConfirm?>(null) }
    var permissionGuideMessage by remember { mutableStateOf<String?>(null) }
    var pageError by remember { mutableStateOf("") }
    var webInfo by remember { mutableStateOf("") }
    var jsMessage by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf("") }
    val json = remember { Json { ignoreUnknownKeys = true } }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.commit()
    }
    val adapter = state.adapter
    val entryUrl = remember(state.settings.schoolUrl, adapter) {
        adapter.resolveEntryUrl(state.settings.schoolUrl)
    }
    val isCleartextHttp = remember(entryUrl, currentUrl) {
        entryUrl.startsWith("http://", ignoreCase = true) ||
            currentUrl.startsWith("http://", ignoreCase = true)
    }
    LaunchedEffect(state.imported) {
        if (!state.imported) return@LaunchedEffect
        val missingNotification = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val missingExactAlarm = Build.VERSION.SDK_INT >= 31 &&
            !(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
        val missingFullScreenIntent = Build.VERSION.SDK_INT >= 34 &&
            context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() != true
        if (missingNotification || missingExactAlarm || missingFullScreenIntent) {
            permissionGuideMessage = buildList {
                if (missingNotification) add("通知权限未开启，无法显示课前提醒")
                if (missingExactAlarm) add("精确闹钟权限未开启，提醒可能会延迟")
                if (missingFullScreenIntent) add("锁屏弹窗权限未开启，锁屏时将仅显示通知")
            }.joinToString("；") + "。建议前往「设置」页一键开启。"
        } else {
            navController.popBackStack()
        }
    }

    fun requestCommit() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.commit()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingConfirm?.result?.cancel()
            pendingConfirm = null
            webView?.let { view ->
                view.stopLoading()
                view.webChromeClient = WebChromeClient()
                view.webViewClient = WebViewClient()
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
            webView = null
        }
    }

    BackHandler(enabled = state.result != null || canGoBack) {
        when {
            state.result != null -> vm.clearResult()
            webView?.canGoBack() == true -> webView?.goBack()
        }
    }

    fun captureCourses() {
        val view = webView
        if (view == null) {
            vm.error("WebView 尚未就绪")
            return
        }
        view.evaluateJavascript(ScheduleCaptureScript.DRAIN) { encoded ->
            if (encoded.isNullOrBlank() || encoded == "null") {
                vm.error("无法读取页面数据，请确认页面已加载完成")
            } else {
                vm.parseEncodedCapture(encoded, adapter)
            }
        }
    }

    fun openCoursePage() {
        vm.clearResult()
        val view = webView
        if (view == null) {
            vm.error("WebView 尚未就绪")
            return
        }
        val schoolUri = Uri.parse(state.settings.schoolUrl)
        view.evaluateJavascript(ScheduleCaptureScript.FIND_COURSE_LINKS) { encoded ->
            val links = decodeCourseLinks(encoded, json)
            val link = links.firstOrNull { candidate ->
                val targetUri = runCatching { Uri.parse(candidate.href) }.getOrNull()
                isAllowedImportNavigation(
                    targetScheme = targetUri?.scheme,
                    targetHost = targetUri?.host,
                    schoolScheme = schoolUri.scheme,
                    schoolHost = schoolUri.host,
                )
            }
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
                    TextButton(onClick = {
                        vm.clearResult()
                        if (entryUrl.isNotBlank()) webView?.loadUrl(entryUrl)
                    }) { Text("登录页") }
                    TextButton(onClick = ::openCoursePage) { Text("课表") }
                    TextButton(onClick = ::captureCourses, enabled = !state.parsing && !state.importing) { Text("捕获") }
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
            if (isCleartextHttp) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        "安全提示：当前教务系统使用明文 HTTP 连接，账号和密码在传输中未加密。请确认学校是否提供 HTTPS 地址，并避免在不可信的公共 Wi-Fi 下登录。",
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            if (pageError.isNotBlank()) Text("页面提示：$pageError", color = MaterialTheme.colorScheme.error)
            if (webInfo.isNotBlank()) Text(webInfo, style = MaterialTheme.typography.bodySmall)
            if (jsMessage.isNotBlank()) Text("脚本提示：$jsMessage", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            if (webInfo.startsWith("页面空白")) {
                OutlinedButton(onClick = { webView?.loadUrl(entryUrl) }) { Text("重新加载登录页") }
            }
            if (state.importing || state.parsing) CircularProgressIndicator()
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            val result = state.result
            Box(Modifier.fillMaxWidth().weight(1f)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { factoryContext ->
                        WebView(factoryContext).apply {
                            CookieManager.getInstance().setAcceptCookie(true)
                            // Campus CAS/SSO logins frequently redirect across subdomains/hosts using session cookies.
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            val schoolUri = Uri.parse(state.settings.schoolUrl)
                            val schoolScheme = schoolUri.scheme
                            val allowedHost = schoolUri.host
                            val allowedOrigin = buildString {
                                append(schoolScheme).append("://").append(allowedHost)
                                if (schoolUri.port != -1) append(":").append(schoolUri.port)
                            }
                            val compatScript = allowedHost?.let { adapter.compatScript(it) }
                            settings.javaScriptEnabled = true
                            // Legacy university portals often block mobile UAs or hide the weekly timetable menu on mobile.
                            settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.textZoom = 85
                            if (allowedHost != null) ScheduleCaptureScript.install(this, allowedHost, allowedOrigin, compatScript)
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
                                    pendingConfirm?.result?.cancel()
                                    val display = message.take(300).ifBlank { "网页请求确认此操作，是否继续？" }
                                    jsMessage = display.take(160)
                                    pendingConfirm = PendingJsConfirm(message = display, result = result)
                                    return true
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val allowed = isAllowedImportNavigation(
                                        targetScheme = request.url.scheme,
                                        targetHost = request.url.host,
                                        schoolScheme = schoolScheme,
                                        schoolHost = allowedHost,
                                    )
                                    if (!allowed && request.url.scheme.equals("http", ignoreCase = true)) {
                                        pageError = "已拦截非本校域名的明文 HTTP 跳转：${request.url.host.orEmpty()}"
                                    }
                                    return !allowed
                                }

                                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                    canGoBack = view.canGoBack()
                                }

                                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                    if (allowedHost != null) ScheduleCaptureScript.installNow(view, allowedHost, compatScript)
                                    currentUrl = url
                                    canGoBack = view.canGoBack()
                                    pageError = ""
                                    webInfo = "加载中…"
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    if (allowedHost != null) ScheduleCaptureScript.installNow(view, allowedHost, compatScript)
                                    currentUrl = url
                                    canGoBack = view.canGoBack()
                                    view.evaluateJavascript("document.body ? document.body.innerText.slice(0, 4000) : ''") { encoded ->
                                        val body = runCatching { json.decodeFromString<String>(encoded) }.getOrNull()
                                        when {
                                            body.isNullOrBlank() -> webInfo = "页面空白：$url"
                                            body.trimStart().startsWith("{") -> {
                                                val message = runCatching { JSONObject(body).optString("msgContent") }.getOrNull()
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
                    update = { view ->
                        view.visibility = if (result == null) View.VISIBLE else View.GONE
                        canGoBack = view.canGoBack()
                    },
                )

                if (result != null) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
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
                                    onClick = vm::clearResult,
                                    modifier = Modifier.weight(1f),
                                ) { Text("重新捕获") }
                                Button(
                                    onClick = ::requestCommit,
                                    enabled = result.courses.isNotEmpty() && result.complete && !state.importing,
                                    modifier = Modifier.weight(1f),
                                ) { Text("确认导入") }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingConfirm?.let { dialog ->
        AlertDialog(
            onDismissRequest = {
                dialog.result.cancel()
                pendingConfirm = null
            },
            title = { Text("网页确认") },
            text = { Text(dialog.message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialog.result.confirm()
                        pendingConfirm = null
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        dialog.result.cancel()
                        pendingConfirm = null
                    },
                ) { Text("取消") }
            },
        )
    }

    permissionGuideMessage?.let { guide ->
        AlertDialog(
            onDismissRequest = {
                permissionGuideMessage = null
                navController.popBackStack()
            },
            title = { Text("导入成功，建议开启提醒权限") },
            text = { Text(guide) },
            confirmButton = {
                TextButton(
                    onClick = {
                        permissionGuideMessage = null
                        navController.navigate(Routes.SETTINGS) {
                            popUpTo(Routes.IMPORT) { inclusive = true }
                        }
                    },
                ) { Text("去设置") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        permissionGuideMessage = null
                        navController.popBackStack()
                    },
                ) { Text("暂不开启") }
            },
        )
    }
}
