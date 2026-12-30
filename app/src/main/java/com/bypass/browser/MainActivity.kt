package com.bypass.browser

import android.app.DownloadManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private fun tr(language: String, text: String): String {
    val sw = mapOf("Hello" to "Habari", "Messages" to "Ujumbe", "Browser" to "Kivinjari", "Media" to "Midia", "Your messages" to "Ujumbe wako", "Files & media" to "Faili na midia", "Your name" to "Jina lako", "Get started" to "Anza", "Search or enter website" to "Tafuta au weka tovuti", "Saved" to "Vilivyohifadhiwa", "Bookmarks" to "Alamisho", "History" to "Historia", "Close" to "Funga", "Open file" to "Fungua faili", "Allow folder access" to "Ruhusu ufikiaji wa folda", "Now playing" to "Inacheza sasa")
    val fr = mapOf("Hello" to "Bonjour", "Messages" to "Messages", "Browser" to "Navigateur", "Media" to "Médias", "Your messages" to "Vos messages", "Files & media" to "Fichiers et médias", "Your name" to "Votre nom", "Get started" to "Commencer", "Search or enter website" to "Rechercher ou saisir un site", "Saved" to "Enregistrés", "Bookmarks" to "Favoris", "History" to "Historique", "Close" to "Fermer", "Open file" to "Ouvrir un fichier", "Allow folder access" to "Autoriser l'accès au dossier", "Now playing" to "Lecture en cours")
    return when (language) { "Kiswahili" -> sw[text] ?: text; "Français" -> fr[text] ?: text; else -> text }
}

private val Ink = Color(0xFF100B20)
private val Panel = Color(0xFF211638)
private val Violet = Color(0xFF9B6DFF)
private val SoftText = Color(0xFFEDE7FA)

class MainActivity : ComponentActivity() {
    private val smsRoleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    private var pickedFileCallback: ((Uri?) -> Unit)? = null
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
            var tab by remember { mutableStateOf("Browser") }
            var language by remember { mutableStateOf(prefs.getString("language", "English").orEmpty()) }
            var selectedMedia by remember { mutableStateOf<Uri?>(null) }
            MaterialTheme(colorScheme = darkColorScheme(primary = Violet, background = Ink, surface = Panel, onBackground = SoftText, onSurface = SoftText)) {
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
    Scaffold(
        containerColor = Ink,
        topBar = {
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
        },
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selected = tab == "Messages", onClick = { onTab("Messages") }, icon = { Icon(Icons.Default.Message, null) }, label = { Text(tr(language, "Messages")) })
                NavigationBarItem(selected = tab == "Browser", onClick = { onTab("Browser") }, icon = { Icon(Icons.Default.Language, null) }, label = { Text(tr(language, "Browser")) })
                NavigationBarItem(selected = tab == "Media", onClick = { onTab("Media") }, icon = { Icon(Icons.Default.MusicNote, null) }, label = { Text(tr(language, "Media")) })
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(horizontal = 10.dp, vertical = 6.dp)) {
            when (tab) {
                "Messages" -> MessagesHome(onMakeDefaultSms, language)
                "Browser" -> BrowserHome(language)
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
private fun BrowserHome(language: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? MainActivity
    val tabs = remember { mutableStateListOf(BrowserTab("https://www.google.com", "New tab")) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var address by remember { mutableStateOf(tabs[0].url) }
    var pageTitle by remember { mutableStateOf("New tab") }
    var pageUrl by remember { mutableStateOf(tabs[0].url) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var showLibrary by remember { mutableStateOf(false) }
    var libraryType by remember { mutableStateOf("Bookmarks") }
    val bookmarks = remember { mutableStateListOf<BrowserTab>() }
    val history = remember { mutableStateListOf<BrowserTab>() }
    var webView by remember { mutableStateOf<WebView?>(null) }

    fun navigate(raw: String) {
        val value = raw.trim()
        if (value.isBlank()) return
        val target = if (value.contains(" ") || (!value.contains(".") && !value.startsWith("http"))) {
            "https://www.google.com/search?q=" + Uri.encode(value)
        } else if (value.startsWith("http://") || value.startsWith("https://")) value else "https://$value"
        address = target
        pageUrl = target
        webView?.loadUrl(target)
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = address, onValueChange = { address = it }, singleLine = true,
                placeholder = { Text(tr(language, "Search or enter website")) },
                modifier = Modifier.weight(1f),
                trailingIcon = { TextButton(onClick = { navigate(address) }) { Text("GO") } }
            )
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(enabled = canGoBack, onClick = { webView?.goBack() }) { Text("‹") }
            TextButton(enabled = canGoForward, onClick = { webView?.goForward() }) { Text("›") }
            TextButton(onClick = { webView?.reload() }) { Text("↻") }
            TextButton(onClick = {
                val tab = BrowserTab("https://www.google.com", "New tab")
                tabs.add(tab); selectedTab = tabs.lastIndex; address = tab.url; navigate(tab.url)
            }) { Text("+ Tab") }
            Text("Desktop mode: ON", color = Violet, fontSize = 12.sp)
            TextButton(onClick = { libraryType = "Bookmarks"; showLibrary = true }) { Text(tr(language, "Saved")) }
            TextButton(onClick = {
                val item = BrowserTab(pageUrl, pageTitle.ifBlank { pageUrl })
                if (bookmarks.none { it.url == item.url }) bookmarks.add(0, item)
                Toast.makeText(context, "Bookmark saved", Toast.LENGTH_SHORT).show()
            }) { Text("☆") }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            tabs.forEachIndexed { index, tab ->
                TextButton(
                    onClick = {
                        selectedTab = index; address = tab.url; pageUrl = tab.url
                        webView?.loadUrl(tab.url)
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(if (index == selectedTab) "● ${tab.title.take(10)}" else tab.title.take(10), maxLines = 1) }
            }
            if (tabs.size > 1) TextButton(onClick = {
                tabs.removeAt(selectedTab)
                selectedTab = (selectedTab - 1).coerceAtLeast(0)
                address = tabs[selectedTab].url
                webView?.loadUrl(address)
            }) { Text("×") }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    webView = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.loadsImagesAutomatically = true
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.setSupportMultipleWindows(true)
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.userAgentString = DESKTOP_UA
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                    webChromeClient = object : WebChromeClient() {
                        override fun onReceivedTitle(view: WebView?, title: String?) {
                            pageTitle = title.orEmpty()
                            if (selectedTab in tabs.indices) tabs[selectedTab] = BrowserTab(pageUrl, pageTitle.ifBlank { pageUrl })
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            url?.let { pageUrl = it; address = it }
                            canGoBack = view?.canGoBack() == true
                            canGoForward = view?.canGoForward() == true
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            canGoBack = view?.canGoBack() == true
                            canGoForward = view?.canGoForward() == true
                            url?.let {
                                pageUrl = it; address = it
                                history.add(0, BrowserTab(it, view?.title ?: it))
                                if (history.size > 100) history.removeAt(history.lastIndex)
                                if (selectedTab in tabs.indices) tabs[selectedTab] = BrowserTab(it, view?.title ?: it)
                            }
                        }
                    }
                    setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                        activity?.downloadFile(url, userAgent, contentDisposition, mimeType)
                    })
                    loadUrl(tabs[selectedTab].url)
                }
            },
            update = { view -> webView = view }
        )
    }

    if (showLibrary) {
        AlertDialog(
            onDismissRequest = { showLibrary = false },
            title = { Text(libraryType) },
            text = {
                val items = if (libraryType == "Bookmarks") bookmarks else history
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { libraryType = "Bookmarks" }) { Text(tr(language, "Bookmarks")) }
                        TextButton(onClick = { libraryType = "History" }) { Text(tr(language, "History")) }
                    }
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(items) { item ->
                            TextButton(onClick = { showLibrary = false; navigate(item.url) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(item.title, maxLines = 1)
                                    Text(item.url, color = Color.LightGray, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLibrary = false }) { Text(tr(language, "Close")) } }
        )
    }
}

private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

@Composable
private fun MediaHome(
    mediaUri: Uri?,
    onMediaSelected: (Uri?) -> Unit,
    onChooseFile: ((Uri?) -> Unit) -> Unit,
    onGrantFolder: () -> Unit,
    language: String
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mime = remember(mediaUri) { mediaUri?.let { context.contentResolver.getType(it).orEmpty() }.orEmpty() }
    val isPlayable = mime.startsWith("audio/") || mime.startsWith("video/")
    val exoPlayer = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(exoPlayer) { onDispose { exoPlayer.release() } }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr(language, "Files & media"), color = SoftText, fontSize = 23.sp)
        Text("Choose any file to open it, or play supported audio and video formats here.", color = Color.LightGray, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                onChooseFile { uri ->
                    onMediaSelected(uri)
                    if (uri != null) {
                        val type = context.contentResolver.getType(uri).orEmpty()
                        if (!type.startsWith("audio/") && !type.startsWith("video/")) {
                            val view = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, type.ifBlank { "*/*" })
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            try { context.startActivity(Intent.createChooser(view, "Open file with")) }
                            catch (_: Exception) { Toast.makeText(context, "No app can open this file type", Toast.LENGTH_SHORT).show() }
                        }
                    }
                }
            }) { Text(tr(language, "Open file")) }
            OutlinedButton(onClick = onGrantFolder) { Text(tr(language, "Allow folder access")) }
        }
        if (mediaUri != null && isPlayable) {
            Text(tr(language, "Now playing"), color = Violet)
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(if (mime.startsWith("video/")) 230.dp else 76.dp),
                factory = { ctx -> PlayerView(ctx).apply { setPlayer(exoPlayer); useController = true } },
                update = { it.setPlayer(exoPlayer) }
            )
            LaunchedEffect(mediaUri) {
                exoPlayer.setMediaItem(MediaItem.fromUri(mediaUri))
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
            }
            Text(mediaUri.lastPathSegment ?: "Selected media", color = SoftText, maxLines = 2)
        } else {
            Text("No audio or video selected yet.", color = Color.LightGray, fontSize = 13.sp)
        }
        Text("Android's system picker grants access to selected files or folders. Other file types open in a compatible app.", color = Color.LightGray, fontSize = 12.sp)
    }
}
