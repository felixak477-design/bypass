package com.bypass.browser

import android.app.DownloadManager
import android.app.role.RoleManager
import android.Manifest
import android.content.pm.PackageManager
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.PermissionRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private fun tr(language: String, text: String): String {
    val sw = mapOf("Hello" to "Habari", "Messages" to "Ujumbe", "Browser" to "Kivinjari", "Media" to "Midia", "Your messages" to "Ujumbe wako", "Files & media" to "Faili na midia", "Your name" to "Jina lako", "Get started" to "Anza", "Search or enter website" to "Tafuta au weka tovuti", "Saved" to "Vilivyohifadhiwa", "Bookmarks" to "Alamisho", "History" to "Historia", "Close" to "Funga", "Open file" to "Fungua faili", "Allow folder access" to "Ruhusu ufikiaji wa folda", "Now playing" to "Inacheza sasa")
    val fr = mapOf("Hello" to "Bonjour", "Messages" to "Messages", "Browser" to "Navigateur", "Media" to "Médias", "Your messages" to "Vos messages", "Files & media" to "Fichiers et médias", "Your name" to "Votre nom", "Get started" to "Commencer", "Search or enter website" to "Rechercher ou saisir un site", "Saved" to "Enregistrés", "Bookmarks" to "Favoris", "History" to "Historique", "Close" to "Fermer", "Open file" to "Ouvrir un fichier", "Allow folder access" to "Autoriser l'accès au dossier", "Now playing" to "Lecture en cours")
    return when (language) { "Kiswahili" -> sw[text] ?: text; "Français" -> fr[text] ?: text; else -> text }
}

private val Ink = Color(0xFF080610)
private val Panel = Color(0xFF171126)
private val Violet = Color(0xFFB56CFF)
private val SoftText = Color(0xFFF4EEFF)

class MainActivity : ComponentActivity() {
    private val smsRoleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    private var pickedFileCallback: ((Uri?) -> Unit)? = null
    private var pendingWebPermission: PermissionRequest? = null
    private val webPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val request = pendingWebPermission
        pendingWebPermission = null
        if (request != null) {
            val grantedResources = mutableListOf<String>()
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources &&
                results[Manifest.permission.CAMERA] == true) grantedResources.add(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources &&
                results[Manifest.permission.RECORD_AUDIO] == true) grantedResources.add(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
            if (grantedResources.isNotEmpty()) request.grant(grantedResources.toTypedArray()) else request.deny()
        }
    }
    fun requestWebPermissions(request: PermissionRequest, permissions: Array<String>) {
        pendingWebPermission?.deny()
        pendingWebPermission = request
        webPermissionLauncher.launch(permissions)
    }
    fun cancelWebPermission(request: PermissionRequest) {
        if (pendingWebPermission == request) pendingWebPermission = null
    }
    private val mediaPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        pickedFileCallback?.invoke(uri)
    }
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            Toast.makeText(this, "Folder access granted", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("bypass_local", Context.MODE_PRIVATE)
        setContent {
            var displayName by remember { mutableStateOf(prefs.getString("display_name", "").orEmpty()) }
            var tab by remember { mutableStateOf("Messages") }
            var language by remember { mutableStateOf(prefs.getString("language", "English").orEmpty()) }
            var selectedMedia by remember { mutableStateOf<Uri?>(null) }
            MaterialTheme(colorScheme = darkColorScheme(primary = Violet, secondary = Color(0xFF7C35E8), background = Ink, surface = Panel, onBackground = SoftText, onSurface = SoftText)) {
                if (displayName.isBlank()) {
                    NameSetupScreen { value ->
                        prefs.edit().putString("display_name", value.trim()).apply()
                        displayName = value.trim()
                    }
                } else {
                    MainShell(displayName, tab, { tab = it }, language, { value -> language = value; prefs.edit().putString("language", value).apply() }, { callback -> pickedFileCallback = callback; mediaPicker.launch(arrayOf("*/*")) }, { folderPicker.launch(null) }, selectedMedia, { selectedMedia = it }, ::requestSmsRole)
                }
            }
        }
    }

    private fun requestSmsRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val manager = getSystemService(RoleManager::class.java)
            if (manager.isRoleAvailable(RoleManager.ROLE_SMS) && !manager.isRoleHeld(RoleManager.ROLE_SMS)) {
                smsRoleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_SMS))
            }
        } else {
            @Suppress("DEPRECATION")
            startActivity(Intent("android.provider.Telephony.ACTION_CHANGE_DEFAULT").putExtra("package", packageName))
        }
    }

    fun downloadFile(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {
        try {
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType))
                .setDescription("Downloading with BYPASS")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
            if (!url.startsWith("data:")) {
                CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
            }
            userAgent?.let { request.addRequestHeader("User-Agent", it) }
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType))
            getSystemService(DownloadManager::class.java).enqueue(request)
            Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't start download: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun NameSetupScreen(onContinue: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(Ink).padding(28.dp), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("BYPASS", color = Violet, fontSize = 38.sp)
            Text("Messages, browsing and media in one place", color = SoftText)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Your name") }, singleLine = true)
            Button(onClick = { onContinue(name) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Get started") }
            Text("No account, email or password required.", color = Color.LightGray, fontSize = 12.sp)
        }
    }
}

@Composable
private fun MainShell(name: String, tab: String, onTab: (String) -> Unit, language: String, onLanguage: (String) -> Unit, onChooseFile: ((Uri?) -> Unit) -> Unit, onGrantFolder: () -> Unit, mediaUri: Uri?, onMediaSelected: (Uri?) -> Unit, onMakeDefaultSms: () -> Unit) {
    var browsing by remember { mutableStateOf(false) }
    BackHandler(enabled = tab != "Messages" || mediaUri != null) {
        if (tab == "Browser") onTab("Messages")
        else if (mediaUri != null) onMediaSelected(null)
        else onTab("Messages")
    }
    val immersiveBrowser = tab == "Browser" && browsing
    Scaffold(
        containerColor = Ink,
        topBar = { if (!immersiveBrowser) {
            Row(Modifier.fillMaxWidth().background(Ink).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("BYPASS", color = Violet, fontSize = 25.sp)
                    Text(tr(language, "Hello") + ", $name", color = SoftText, fontSize = 13.sp)
                }
                var languageMenu by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { languageMenu = true }) { Text("🌐 $language", color = SoftText) }
                    DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                        listOf("English", "Kiswahili", "Français").forEach { option ->
                            DropdownMenuItem(text = { Text(option) }, onClick = { onLanguage(option); languageMenu = false })
                        }
                    }
                }
            }
        } },
        bottomBar = { if (!immersiveBrowser) {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selected = tab == "Messages", onClick = { onTab("Messages") }, icon = { Icon(Icons.Default.Message, null) }, label = { Text(tr(language, "Messages")) })
                NavigationBarItem(selected = tab == "Browser", onClick = { onTab("Browser") }, icon = { Icon(Icons.Default.Language, null) }, label = { Text(tr(language, "Browser")) })
                NavigationBarItem(selected = tab == "Media", onClick = { onTab("Media") }, icon = { Icon(Icons.Default.MusicNote, null) }, label = { Text(tr(language, "Media")) })
            }
        } }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(if (immersiveBrowser) PaddingValues(0.dp) else padding).then(if (immersiveBrowser) Modifier else Modifier.padding(horizontal = 10.dp, vertical = 6.dp))) {
            when (tab) {
                "Messages" -> SmsInbox(onMakeDefaultSms)
                "Browser" -> BrowserHome(language, { browsing = it })
                else -> MediaHome(mediaUri, onMediaSelected, onChooseFile, onGrantFolder, language)
            }
        }
    }
}

@Composable
private fun MessagesHome(onMakeDefaultSms: () -> Unit, language: String) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(tr(language, "Your messages"), color = SoftText, fontSize = 22.sp)
        Text("Choose BYPASS as your default SMS app to manage your phone's text messages.", color = Color.LightGray)
        Button(onClick = onMakeDefaultSms, shape = RoundedCornerShape(14.dp)) { Text("Set as default SMS app") }
        Text("Inbox, conversations and sending are the next implementation milestone.", color = Color.LightGray, fontSize = 12.sp)
    }
}

private data class BrowserTab(val url: String, val title: String)

@Composable
private fun BrowserHome(language: String, onBrowsingChange: (Boolean) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? MainActivity
    var address by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("For you") }
    val browserPrefs = remember { context.getSharedPreferences("bypass_browser", Context.MODE_PRIVATE) }
    var desktopMode by remember { mutableStateOf(browserPrefs.getBoolean("desktop_mode", true)) }
    var activeUrl by remember { mutableStateOf(browserPrefs.getString("last_url", null)) }
    var bookmarks by remember { mutableStateOf(browserPrefs.getStringSet("bookmarks", emptySet())?.toList().orEmpty()) }
    var history by remember { mutableStateOf(browserPrefs.getString("history", "")?.split("\\n")?.filter { it.isNotBlank() }?.distinct().orEmpty()) }
    var savedOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    BackHandler(enabled = activeUrl != null) {
        val currentWebView = webView
        if (currentWebView?.canGoBack() == true) {
            currentWebView.goBack()
        } else {
            activeUrl = null
            address = ""
            onBrowsingChange(false)
        }
    }
    val categories = listOf("For you", "Videos", "Pictures", "Music", "African", "News")
    fun open(url: String) { activeUrl = url; address = url; browserPrefs.edit().putString("last_url", url).apply(); history = (listOf(url) + history).distinct().take(100); browserPrefs.edit().putString("history", history.joinToString("\\n")).apply(); onBrowsingChange(true); webView?.loadUrl(url) }
    LaunchedEffect(activeUrl) { onBrowsingChange(activeUrl != null) }
    LaunchedEffect(desktopMode) {
        webView?.let { view ->
            val ua = view.settings.userAgentString
            view.settings.userAgentString = if (desktopMode) desktopUserAgent(ua) else normalUserAgent(ua)
            view.reload()
        }
        browserPrefs.edit().putBoolean("desktop_mode", desktopMode).apply()
    }
    fun search(raw: String) {
        val q = raw.trim()
        if (q.isNotEmpty()) open(if (q.startsWith("http://") || q.startsWith("https://")) q else if (q.contains(".") && !q.contains(" ")) "https://$q" else "https://www.google.com/search?q=" + Uri.encode(q))
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF05040A))) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF080610)).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = address, onValueChange = { address = it }, singleLine = true,
                placeholder = { Text("Search or enter URL", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Language, null) },
                trailingIcon = { IconButton(onClick = { search(address) }) { Text("Go", color = Color(0xFF6D35D4)) } },
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Panel, focusedContainerColor = Panel, unfocusedTextColor = SoftText, focusedTextColor = SoftText))
            IconButton(onClick = { savedOpen = true }) { Text("★", color = Violet, fontSize = 22.sp) }; IconButton(onClick = { historyOpen = true }) { Text("◷", color = Violet, fontSize = 22.sp) }
        }
        if (activeUrl == null) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                categories.forEach { item -> FilterChip(selected = category == item, onClick = { category = item }, label = { Text(item) }) }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                listOf(Triple("▶","YouTube","https://m.youtube.com"),Triple("◉","WhatsApp","https://web.whatsapp.com"),Triple("f","Facebook","https://www.facebook.com"),Triple("✉","Messenger","https://www.messenger.com"),Triple("◎","Instagram","https://www.instagram.com"),Triple("G","Google","https://www.google.com")).forEach { item ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(58.dp)) {
                        Surface(onClick = { open(item.third) }, shape = RoundedCornerShape(17.dp), color = Color.White, modifier = Modifier.size(52.dp)) {
                            Box(contentAlignment = Alignment.Center) { Text(item.first, color = Color(0xFF6D35D4), fontSize = 25.sp) }
                        }
                        Text(item.second, color = SoftText, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
            Text(when(category) { "Videos" -> "Videos to explore"; "Pictures" -> "Discover pictures"; "Music" -> "Music for you"; "African" -> "African trends"; "News" -> "Latest stories"; else -> "Explore the web" },
                color = SoftText, fontSize = 19.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF211638), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(when(category) { "Videos" -> "Watch videos"; "Pictures" -> "Find images"; "Music" -> "Listen to music"; else -> "Your internet, all in one place" }, color = SoftText, fontSize = 21.sp)
                            Text("Search, discover and enjoy content without leaving BYPASS.", color = Color(0xFFD8C9F4), fontSize = 13.sp)
                            Button(onClick = { open(when(category) { "Videos" -> "https://m.youtube.com"; "Pictures" -> "https://images.google.com"; "Music" -> "https://music.youtube.com"; "News" -> "https://news.google.com"; else -> "https://www.google.com" }) }) { Text("Explore now") }
                        }
                    }
                }
                item {
                    Surface(shape = RoundedCornerShape(18.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Quick search", color = Color(0xFF211638), fontSize = 16.sp)
                            Text("Google Search · YouTube · Images · Music", color = Color.Gray, fontSize = 12.sp)
                            Button(onClick = { open(when(category) { "Videos" -> "https://www.youtube.com"; "Pictures" -> "https://images.google.com"; "Music" -> "https://music.youtube.com"; else -> "https://www.google.com" }) }, modifier = Modifier.fillMaxWidth()) { Text("Explore $category") }
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().background(Panel.copy(alpha = 0.94f)), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { webView?.goBack() }) { Text("‹ Back") }
                TextButton(onClick = { webView?.reload() }) { Text("Reload") }
                TextButton(onClick = { webView?.zoomOut() }) { Text("A−", color = Violet) }
                TextButton(onClick = { webView?.zoomIn() }) { Text("A+", color = Violet) }
                var modeMenu by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { modeMenu = true }) { Text(if (desktopMode) "Desktop ▾" else "Normal ▾", color = Violet) }
                    DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                        DropdownMenuItem(text = { Text("Desktop site") }, onClick = { desktopMode = true; modeMenu = false })
                        DropdownMenuItem(text = { Text("Normal mobile site") }, onClick = { desktopMode = false; modeMenu = false })
                    }
                }
                TextButton(onClick = { activeUrl?.let { bookmarks = (bookmarks + it).distinct(); browserPrefs.edit().putStringSet("bookmarks", bookmarks.toSet()).apply(); Toast.makeText(context, "Bookmark saved", Toast.LENGTH_SHORT).show() } }) { Text("☆ Save", color = Violet) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { activeUrl = null; onBrowsingChange(false) }) { Text("Home") }
            }
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                WebView(ctx).apply {
                    webView = this
                    settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.databaseEnabled = true
                    settings.loadsImagesAutomatically = true; settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.setSupportMultipleWindows(true); settings.setSupportZoom(true); settings.builtInZoomControls = true; settings.displayZoomControls = false; settings.mediaPlaybackRequiresUserGesture = false
                    settings.allowContentAccess = true; settings.allowFileAccess = false
                    android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                    android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.userAgentString = if (desktopMode) desktopUserAgent(settings.userAgentString) else settings.userAgentString
                    settings.useWideViewPort = true; settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true; settings.displayZoomControls = false
                    webChromeClient = object : WebChromeClient() {
                        override fun onPermissionRequest(request: PermissionRequest) {
                            val hostActivity = activity ?: run { request.deny(); return }
                            val wantsCamera = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                            val wantsMic = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                            val needed = mutableListOf<String>()
                            if (wantsCamera && ContextCompat.checkSelfPermission(hostActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.CAMERA)
                            if (wantsMic && ContextCompat.checkSelfPermission(hostActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.RECORD_AUDIO)
                            if (needed.isEmpty()) {
                                request.grant(request.resources.filter { it == PermissionRequest.RESOURCE_VIDEO_CAPTURE || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }.toTypedArray())
                            } else {
                                val mainActivity = hostActivity as? MainActivity
                                if (mainActivity == null) request.deny()
                                else mainActivity.requestWebPermissions(request, needed.toTypedArray())
                            }
                        }
                        override fun onPermissionRequestCanceled(request: PermissionRequest) {
                            (activity as? MainActivity)?.cancelWebPermission(request)
                        }
                        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message): Boolean {
                            val popup = WebView(ctx)
                            popup.settings.javaScriptEnabled = true
                            popup.settings.domStorageEnabled = true
                            popup.settings.javaScriptCanOpenWindowsAutomatically = true
                            popup.settings.setSupportMultipleWindows(true)
                            popup.settings.userAgentString = desktopUserAgent(popup.settings.userAgentString)
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(popup, true)
                            popup.webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(popupView: WebView, request: android.webkit.WebResourceRequest): Boolean {
                                    val target = request.url.toString()
                                    if (target.startsWith("http://") || target.startsWith("https://")) {
                                        webView?.loadUrl(target)
                                        return true
                                    }
                                    return false
                                }
                                override fun onPageStarted(popupView: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                    if (url.startsWith("http://") || url.startsWith("https://")) webView?.loadUrl(url)
                                    popupView.stopLoading()
                                    popupView.destroy()
                                }
                            }
                            val transport = resultMsg.obj as WebView.WebViewTransport
                            transport.webView = popup
                            resultMsg.sendToTarget()
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean = false
                        override fun onReceivedError(view: WebView, request: android.webkit.WebResourceRequest, error: android.webkit.WebResourceError) {
                            if (request.isForMainFrame) android.util.Log.e("BYPASS-Web", "Page load error: " + error.description)
                        }
                    }
                    setDownloadListener(DownloadListener { url, userAgent, disposition, mime, _ -> activity?.downloadFile(url,userAgent,disposition,mime) })
                    loadUrl(activeUrl!!)
                }
            }, update = { if (it.url != activeUrl) it.loadUrl(activeUrl!!) })
        }
    }
    if (savedOpen) AlertDialog(onDismissRequest = { savedOpen = false }, title = { Text("Bookmarks", color = SoftText) }, containerColor = Panel, text = { LazyColumn { items(bookmarks) { url -> Text(url, color = SoftText, modifier = Modifier.fillMaxWidth().clickable { savedOpen = false; open(url) }.padding(10.dp)) } } }, confirmButton = { TextButton(onClick = { savedOpen = false }) { Text("Close") } })
    if (historyOpen) AlertDialog(onDismissRequest = { historyOpen = false }, title = { Text("Recent pages", color = SoftText) }, containerColor = Panel, text = { LazyColumn { items(history) { url -> Text(url, color = SoftText, modifier = Modifier.fillMaxWidth().clickable { historyOpen = false; open(url) }.padding(10.dp)) } } }, confirmButton = { TextButton(onClick = { history = emptyList(); browserPrefs.edit().remove("history").apply() }) { Text("Clear history") } })

}

private fun desktopUserAgent(defaultUa: String): String = defaultUa
    .replace(Regex("\\(Linux; Android[^)]*\\)"), "(Windows NT 10.0; Win64; x64)")
    .replace("; wv", "")
    .replace(" Version/4.0", "")
    .replace(" Mobile", "")

private fun normalUserAgent(currentUa: String): String {
    val marker = " (Windows NT 10.0; Win64; x64)"
    return currentUa.replace(marker, " (Linux; Android 10; Mobile)")
}


private data class SongPlaylist(val name: String, val songs: List<String>)

private fun readSongPlaylists(context: Context): List<SongPlaylist> {
    val raw = context.getSharedPreferences("bypass_playlists", Context.MODE_PRIVATE).getString("playlists", "[]") ?: "[]"
    return try {
        val array = org.json.JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val name = item.optString("name").trim()
            if (name.isBlank()) null else {
                val songs = item.optJSONArray("songs") ?: org.json.JSONArray()
                SongPlaylist(name, (0 until songs.length()).map { songs.optString(it) }.filter { it.isNotBlank() })
            }
        }
    } catch (_: Exception) { emptyList() }
}

private fun saveSongPlaylists(context: Context, playlists: List<SongPlaylist>) {
    val array = org.json.JSONArray()
    playlists.forEach { playlist ->
        val item = org.json.JSONObject()
        item.put("name", playlist.name)
        val songs = org.json.JSONArray()
        playlist.songs.forEach { songs.put(it) }
        item.put("songs", songs)
        array.put(item)
    }
    context.getSharedPreferences("bypass_playlists", Context.MODE_PRIVATE).edit().putString("playlists", array.toString()).apply()
}

private data class MediaLibraryItem(val uri: Uri, val name: String, val dateLabel: String, val size: Long)

private fun loadMediaLibrary(context: Context, section: String): List<MediaLibraryItem> {
    val resolver = context.contentResolver
    val collection: Uri
    val selection: String?
    val selectionArgs: Array<String>?
    when (section) {
        "Songs" -> { collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI; selection = null; selectionArgs = null }
        "Images" -> { collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI; selection = null; selectionArgs = null }
        "Videos" -> { collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI; selection = null; selectionArgs = null }
        else -> {
            collection = MediaStore.Files.getContentUri("external")
            selection = MediaStore.Files.FileColumns.MEDIA_TYPE + " = ?"
            selectionArgs = arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_NONE.toString())
        }
    }
    val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.SIZE)
    val sort = MediaStore.MediaColumns.DATE_ADDED + " DESC"
    val result = mutableListOf<MediaLibraryItem>()
    try {
        resolver.query(collection, projection, selection, selectionArgs, sort)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = Uri.withAppendedPath(collection, id.toString())
                val name = cursor.getString(nameCol) ?: "Untitled"
                val date = cursor.getLong(dateCol)
                val dateLabel = if (date > 0) java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(date * 1000L)) else "Date unknown"
                result.add(MediaLibraryItem(uri, name, dateLabel, cursor.getLong(sizeCol)))
            }
        }
    } catch (_: SecurityException) { }
    return result
}

@Composable
private fun MediaHome(mediaUri: Uri?, onMediaSelected: (Uri?) -> Unit, onChooseFile: ((Uri?) -> Unit) -> Unit, onGrantFolder: () -> Unit, language: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? ComponentActivity
    val mime = remember(mediaUri) { mediaUri?.let { context.contentResolver.getType(it).orEmpty() }.orEmpty() }
    val playable = mime.startsWith("audio/") || mime.startsWith("video/")
    val video = mime.startsWith("video/")
    var section by remember { mutableStateOf("Videos") }
    var mediaSearch by remember { mutableStateOf("") }
    var libraryItems by remember { mutableStateOf<List<MediaLibraryItem>>(emptyList()) }
    var sideVideoItems by remember { mutableStateOf<List<MediaLibraryItem>>(emptyList()) }
    var libraryLoading by remember { mutableStateOf(false) }
    val playlistPrefs = remember { context.getSharedPreferences("bypass_playlists", Context.MODE_PRIVATE) }
    var playlists by remember { mutableStateOf(readSongPlaylists(context)) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var songToAdd by remember { mutableStateOf<MediaLibraryItem?>(null) }
    var activePlaylist by remember { mutableStateOf<String?>(null) }
    var permissionReady by remember { mutableStateOf(false) }
    val mediaPermissions = remember {
        if (Build.VERSION.SDK_INT >= 34) arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
        else if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    val mediaPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        permissionReady = results.values.any { it } || mediaPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }
    LaunchedEffect(Unit) {
        permissionReady = mediaPermissions.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (!permissionReady) mediaPermissionLauncher.launch(mediaPermissions)
    }
    LaunchedEffect(section, permissionReady) {
        if (permissionReady) {
            libraryLoading = true
            libraryItems = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadMediaLibrary(context, section) }
            if (section == "Images") sideVideoItems = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadMediaLibrary(context, "Videos") }
            libraryLoading = false
        }
    }
    var player by remember { mutableStateOf<MediaController?>(null) }
    var musicQueue by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(androidx.media3.common.Player.REPEAT_MODE_OFF) }
    var cameraOpen by remember { mutableStateOf(false) }
    val cameraPermission = androidx.activity.compose.rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cameraOpen = true else Toast.makeText(context, "Camera permission is needed to take photos inside BYPASS.", Toast.LENGTH_LONG).show()
    }
    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var captions by remember { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var landscape by remember { mutableStateOf(false) }
    val controllerFuture = remember {
        MediaController.Builder(context, SessionToken(context, ComponentName(context, MediaPlaybackService::class.java))).buildAsync()
    }
    DisposableEffect(controllerFuture) {
        controllerFuture.addListener({ try { player = controllerFuture.get() } catch (_: Exception) { } }, MoreExecutors.directExecutor())
        onDispose { MediaController.releaseFuture(controllerFuture) }
    }
    LaunchedEffect(player, mediaUri, musicQueue) {
        if (player != null && mediaUri != null && playable) {
            val queue = musicQueue
            if (mime.startsWith("audio/") && queue.isNotEmpty() && mediaUri in queue) {
                val startIndex = queue.indexOf(mediaUri).coerceAtLeast(0)
                player?.setMediaItems(queue.map { MediaItem.fromUri(it) }, startIndex, 0L)
            } else player?.setMediaItem(MediaItem.fromUri(mediaUri))
            player?.shuffleModeEnabled = shuffleEnabled
            player?.repeatMode = repeatMode
            player?.prepare()
            player?.playWhenReady = true
        }
    }
    LaunchedEffect(player) {
        while (true) {
            player?.let {
                position = it.currentPosition.coerceAtLeast(0L)
                duration = it.duration.takeIf { d -> d > 0 } ?: 0L
                playing = it.isPlaying
            }
            kotlinx.coroutines.delay(500)
        }
    }
    DisposableEffect(Unit) {
        onDispose { activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    if (cameraOpen) {
        InternalCamera(onClose = { cameraOpen = false }, onOpenImage = { uri -> cameraOpen = false; onMediaSelected(uri) })
        return
    }
    Column(Modifier.fillMaxSize().background(Ink), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (mediaUri == null) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf("All", "Songs", "Files", "Videos").forEach { item ->
                    val target = if (item == "All") "Videos" else item
                    val selected = (item == "All" && section == "Videos") || item == section
                    Surface(onClick = { section = target; activePlaylist = null }, color = if (selected) Color(0xFF5420A5) else Color(0xFF171126), shape = RoundedCornerShape(24.dp), border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, Violet.copy(alpha = 0.65f)) else null) {
                        Row(Modifier.padding(horizontal = 17.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(when(item) { "All" -> "▦"; "Songs" -> "♫"; "Files" -> "▱"; else -> "▣" }, color = if (selected) Color.White else Color.LightGray, fontSize = 16.sp)
                            Spacer(Modifier.width(7.dp))
                            Text(item, color = if (selected) Color.White else Color.LightGray, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
            OutlinedTextField(
                value = mediaSearch,
                onValueChange = { mediaSearch = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                singleLine = true,
                placeholder = { Text("Search file name…", color = Color.LightGray, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Language, contentDescription = "Search files", tint = Violet) },
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Panel, focusedContainerColor = Panel, unfocusedTextColor = SoftText, focusedTextColor = SoftText)
            )
            if (section == "Videos" && libraryItems.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 18.dp, top = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Shorts", color = SoftText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic)
                    Text("›", color = Color.LightGray, fontSize = 27.sp)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 22.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    libraryItems.take(8).forEach { item ->
                        Surface(onClick = { onMediaSelected(item.uri) }, color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.width(112.dp).height(150.dp)) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                                Text("▶", color = Color.White, fontSize = 26.sp, modifier = Modifier.align(Alignment.Center))
                                Text(item.dateLabel, color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(9.dp))
                            }
                        }
                    }
                }
                Text("Videos", color = SoftText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, modifier = Modifier.padding(start = 22.dp, top = 2.dp))
            } else {
                Text(when(section) { "Songs" -> "Music"; "Images" -> "Pictures"; "Files" -> "Files"; else -> "Videos" }, color = SoftText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 22.dp, top = 5.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (section == "Songs") (activePlaylist ?: "All songs") else "All ${section.lowercase()}", color = SoftText, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 10.dp))
                if (section == "Songs") {
                    TextButton(onClick = { newPlaylistName = ""; showCreatePlaylist = true }) { Text("+ Playlist", color = Violet) }
                }
                Text("Newest first", color = Color.LightGray, fontSize = 11.sp)
                TextButton(onClick = { if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) cameraOpen = true else cameraPermission.launch(Manifest.permission.CAMERA) }) { Text("📷 Camera", color = Violet) }
            }
            if (section == "Songs" && activePlaylist == null && playlists.isNotEmpty()) {
                Text("Your playlists", color = Violet, fontSize = 14.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    playlists.forEach { playlist ->
                        Surface(onClick = { activePlaylist = playlist.name }, color = Panel, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                                Text("♫  ${playlist.name}", color = SoftText, maxLines = 1)
                                Text("${playlist.songs.size} songs", color = Color.LightGray, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
            if (section == "Songs" && activePlaylist != null) {
                TextButton(onClick = { activePlaylist = null }) { Text("← All songs", color = Violet) }
            }
            when {
                !permissionReady -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Allow BYPASS to access your media library.", color = Color.LightGray)
                        Button(onClick = { mediaPermissionLauncher.launch(mediaPermissions) }) { Text("Grant media access") }
                    }
                }
                libraryLoading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Violet) }
                libraryItems.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (section == "Files") "No other files found" else "No ${section.lowercase()} found", color = SoftText, fontSize = 17.sp)
                        Text("Items saved on your phone will appear here automatically.", color = Color.LightGray, fontSize = 12.sp)
                        if (section == "Files") TextButton(onClick = { onChooseFile { onMediaSelected(it) } }) { Text("Open a file from another location", color = Violet) }
                    }
                }
                else -> {
                    val playlistItems = if (section == "Songs" && activePlaylist != null) {
                        val selected = playlists.firstOrNull { it.name == activePlaylist }?.songs.orEmpty().toSet()
                        libraryItems.filter { it.uri.toString() in selected }
                    } else libraryItems
                    val query = mediaSearch.trim()
                    val visibleItems = if (query.isBlank()) playlistItems else playlistItems.filter { item ->
                        item.name.contains(query, ignoreCase = true) || item.name.split(Regex("[^A-Za-z0-9]+")).any { it.startsWith(query, ignoreCase = true) }
                    }
                    LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                        items(visibleItems, key = { it.uri.toString() }) { item ->
                            Surface(onClick = {
                                if (section == "Songs") { musicQueue = visibleItems.map { it.uri }; onMediaSelected(item.uri) }
                                else onMediaSelected(item.uri)
                            }, color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(horizontal = 9.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (section == "Images") {
                                        AndroidView(modifier = Modifier.size(68.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF211638)), factory = { ctx ->
                                            android.widget.ImageView(ctx).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; setImageURI(item.uri) }
                                        }, update = { view -> view.setImageURI(item.uri) })
                                    } else {
                                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF211638)), contentAlignment = Alignment.Center) {
                                            Text(when(section) { "Songs" -> "♫"; "Videos" -> "▶"; else -> "▤" }, color = Violet, fontSize = 23.sp)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(item.name, color = SoftText, maxLines = 1, fontSize = 14.sp)
                                        Text(item.dateLabel + if (item.size > 0) " · " + android.text.format.Formatter.formatShortFileSize(context, item.size) else "", color = Color.LightGray, fontSize = 11.sp)
                                    }
                                    if (section == "Images") {
                                        val sideVideo = sideVideoItems.getOrNull(visibleItems.indexOf(item))
                                        if (sideVideo != null) {
                                            Box(Modifier.size(width = 58.dp, height = 68.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF211638)).clickable { onMediaSelected(sideVideo.uri) }) {
                                                AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                                                    android.widget.ImageView(ctx).apply {
                                                        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                                                        if (android.os.Build.VERSION.SDK_INT >= 29) {
                                                            try { setImageBitmap(ctx.contentResolver.loadThumbnail(sideVideo.uri, android.util.Size(180, 220), null)) }
                                                            catch (_: Exception) { setImageURI(sideVideo.uri) }
                                                        } else setImageURI(sideVideo.uri)
                                                    }
                                                })
                                                Text("▶", color = Color.White, fontSize = 21.sp, modifier = Modifier.align(Alignment.Center))
                                            }
                                        }
                                    }
                                    if (section == "Songs" && activePlaylist == null) {
                                        TextButton(onClick = { songToAdd = item }) { Text("+", color = Violet, fontSize = 22.sp) }
                                    } else if (section != "Images") {
                                        Text("›", color = Violet, fontSize = 24.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().background(Color(0xFF100B1B)).padding(horizontal = 8.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
                listOf("Videos", "Music", "Play", "Pictures", "More").forEach { item ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable {
                        section = when(item) { "Music" -> "Songs"; "Pictures" -> "Images"; "More" -> "Files"; else -> "Videos" }
                        activePlaylist = null
                    }.padding(horizontal = 7.dp, vertical = 2.dp)) {
                        Text(when(item) { "Videos" -> "▶"; "Music" -> "♫"; "Play" -> "▶"; "Pictures" -> "▣"; else -> "⊞" }, color = if ((item == "Videos" && section == "Videos") || (item == "Music" && section == "Songs") || (item == "Pictures" && section == "Images") || (item == "More" && section == "Files")) Color(0xFFE63B08) else Color.LightGray, fontSize = 24.sp)
                        Text(item, color = if ((item == "Videos" && section == "Videos") || (item == "Music" && section == "Songs") || (item == "Pictures" && section == "Images") || (item == "More" && section == "Files")) Color(0xFFE63B08) else SoftText, fontSize = 12.sp, fontStyle = FontStyle.Italic)
                    }
                }
            }
        } else if (video && playable) {

            Box(Modifier.fillMaxSize().background(Color.Black)) {
                if (player != null) {
                    AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = false
                            resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                        }
                    }, update = { it.player = player })
                } else {
                    CircularProgressIndicator(Modifier.align(Alignment.Center), color = Violet)
                }
                if (!locked && controlsVisible) {
                    Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { onMediaSelected(null); player?.stop() }) { Text("⌄", color = Color.White, fontSize = 26.sp) }
                            Text(mediaUri.lastPathSegment ?: "Video", color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                            TextButton(onClick = { captions = !captions; player?.let { p -> p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, !captions).build() } }) { Text(if (captions) "CC ON" else "CC", color = Color.White) }
                            Box {
                                TextButton(onClick = { speedMenu = true }) { Text("⋮", color = Color.White, fontSize = 22.sp) }
                                DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                                        DropdownMenuItem(text = { Text("${value}x") }, onClick = { speed = value; player?.setPlaybackSpeed(value); speedMenu = false })
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 28.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { player?.seekTo((position - 10000).coerceAtLeast(0)) }) { Text("↶ 10", color = Color.White, fontSize = 17.sp) }
                        Button(onClick = { if (playing) player?.pause() else player?.play() }, shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = Color(0x88000000))) { Text(if (playing) "Ⅱ" else "▶", color = Color.White, fontSize = 30.sp) }
                        TextButton(onClick = { player?.seekTo((position + 10000).coerceAtMost(duration)) }) { Text("10 ↷", color = Color.White, fontSize = 17.sp) }
                    }
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xAA000000)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { locked = true }) { Text("♙ Lock", color = Color.White) }
                            TextButton(onClick = { muted = !muted; player?.volume = if (muted) 0f else 1f }) { Text(if (muted) "🔇" else "🔊", color = Color.White) }
                            TextButton(onClick = { player?.seekTo(0) }) { Text("↺", color = Color.White, fontSize = 20.sp) }
                            TextButton(onClick = { speedMenu = true }) { Text("${speed}x", color = Color.White) }
                            TextButton(onClick = { landscape = !landscape; activity?.requestedOrientation = if (landscape) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }) { Text("⛶", color = Color.White, fontSize = 23.sp) }
                        }
                        Slider(value = if (duration > 0) position.toFloat().coerceIn(0f, duration.toFloat()) else 0f, onValueChange = { position = it.toLong() }, onValueChangeFinished = { player?.seekTo(position) }, valueRange = 0f..(duration.coerceAtLeast(1L).toFloat()), colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Violet, inactiveTrackColor = Color.Gray))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("%02d:%02d".format(position / 60000, (position / 1000) % 60), color = Color.White, fontSize = 11.sp)
                            Text("%02d:%02d".format(duration / 60000, (duration / 1000) % 60), color = Color.White, fontSize = 11.sp)
                        }
                    }
                } else if (locked) {
                    TextButton(onClick = { locked = false; controlsVisible = true }) { Text("🔒  Tap to unlock controls", color = Color.White) }
                } else {
                    TextButton(onClick = { controlsVisible = true }) { Text("Show controls", color = Color.White) }
                }
                Box(Modifier.fillMaxSize().padding(bottom = 70.dp), contentAlignment = Alignment.Center) {
                    // Player surface remains touch-friendly; controls are provided by the overlay.
                }
            }
        } else if (mime.startsWith("image/")) {
            Text(mediaUri.lastPathSegment ?: "Image", color = Violet)
            AndroidView(modifier = Modifier.fillMaxWidth().weight(1f), factory = { ctx ->
                android.widget.ImageView(ctx).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER; setBackgroundColor(android.graphics.Color.BLACK); setImageURI(mediaUri) }
            }, update = { it.setImageURI(mediaUri) })
            TextButton(onClick = { onMediaSelected(null) }) { Text("Close image") }
        } else if (playable) {
            Text("Music player", color = Violet, fontSize = 18.sp)
            if (player != null) {
                AndroidView(modifier = Modifier.fillMaxWidth().height(100.dp), factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } }, update = { it.player = player })
            } else Text("Preparing background player…", color = Color.LightGray)
            Text(mediaUri.lastPathSegment ?: "Selected media", color = SoftText, maxLines = 2)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { shuffleEnabled = !shuffleEnabled; player?.shuffleModeEnabled = shuffleEnabled }) { Text(if (shuffleEnabled) "Shuffle ON" else "Shuffle", color = if (shuffleEnabled) Violet else SoftText) }
                TextButton(onClick = {
                    repeatMode = when (repeatMode) {
                        androidx.media3.common.Player.REPEAT_MODE_OFF -> androidx.media3.common.Player.REPEAT_MODE_ALL
                        androidx.media3.common.Player.REPEAT_MODE_ALL -> androidx.media3.common.Player.REPEAT_MODE_ONE
                        else -> androidx.media3.common.Player.REPEAT_MODE_OFF
                    }
                    player?.repeatMode = repeatMode
                }) { Text(when (repeatMode) {
                    androidx.media3.common.Player.REPEAT_MODE_ALL -> "Repeat all"
                    androidx.media3.common.Player.REPEAT_MODE_ONE -> "Repeat one"
                    else -> "Repeat off"
                }, color = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_OFF) SoftText else Violet) }
            }
            Text(if (musicQueue.isNotEmpty()) "Playing from " + musicQueue.size + "-song queue" else "Single track", color = Color.LightGray, fontSize = 11.sp)
            TextButton(onClick = { onMediaSelected(null); player?.stop(); musicQueue = emptyList() }) { Text("Close player") }
        } else {
            Text("Selected file", color = Violet, fontSize = 18.sp)
            Text(mediaUri.lastPathSegment ?: "File", color = SoftText)
            Text("File type: ${mime.ifBlank { "Unknown" }}", color = Color.LightGray)
            Text("If BYPASS has no built-in viewer for this format, choose a compatible app.", color = Color.LightGray, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply { setDataAndType(mediaUri, mime.ifBlank { "*/*" }); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    try { context.startActivity(Intent.createChooser(intent, "Open with")) } catch (_: Exception) { Toast.makeText(context, "No compatible app found", Toast.LENGTH_SHORT).show() }
                }) { Text("Open with app") }
                TextButton(onClick = { onMediaSelected(null) }) { Text("Close") }
            }
        }
    }
    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("Create playlist", color = SoftText) },
            text = { OutlinedTextField(value = newPlaylistName, onValueChange = { newPlaylistName = it }, label = { Text("Playlist name") }, singleLine = true) },
            containerColor = Panel,
            confirmButton = {
                TextButton(onClick = {
                    val cleanName = newPlaylistName.trim()
                    if (cleanName.isNotBlank() && playlists.none { it.name.equals(cleanName, ignoreCase = true) }) {
                        playlists = playlists + SongPlaylist(cleanName, emptyList())
                        saveSongPlaylists(context, playlists)
                        activePlaylist = cleanName
                        showCreatePlaylist = false
                    } else if (cleanName.isNotBlank()) {
                        Toast.makeText(context, "A playlist with that name already exists.", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Create", color = Violet) }
            },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel", color = SoftText) } }
        )
    }
    songToAdd?.let { song ->
        AlertDialog(
            onDismissRequest = { songToAdd = null },
            title = { Text("Add to playlist", color = SoftText) },
            text = {
                if (playlists.isEmpty()) Text("Create a playlist first.", color = SoftText)
                else Column {
                    playlists.forEach { playlist ->
                        TextButton(onClick = {
                            playlists = playlists.map { current ->
                                if (current.name == playlist.name && song.uri.toString() !in current.songs) current.copy(songs = current.songs + song.uri.toString()) else current
                            }
                            saveSongPlaylists(context, playlists)
                            songToAdd = null
                            Toast.makeText(context, "Added to ${playlist.name}", Toast.LENGTH_SHORT).show()
                        }, modifier = Modifier.fillMaxWidth()) { Text(playlist.name, color = SoftText) }
                    }
                }
            },
            containerColor = Panel,
            confirmButton = { TextButton(onClick = { songToAdd = null }) { Text("Close", color = Violet) } }
        )
    }
}
