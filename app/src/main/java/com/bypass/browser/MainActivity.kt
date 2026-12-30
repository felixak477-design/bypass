package com.bypass.browser

import android.app.DownloadManager
import android.app.role.RoleManager
import android.content.Context
import android.content.ComponentName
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
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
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
            var tab by remember { mutableStateOf("Messages") }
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
    var browsing by remember { mutableStateOf(false) }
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
                "Messages" -> MessagesHome(onMakeDefaultSms, language)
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
    var activeUrl by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val categories = listOf("For you", "Videos", "Pictures", "Music", "African", "News")
    fun open(url: String) { activeUrl = url; onBrowsingChange(true); webView?.loadUrl(url) }
    LaunchedEffect(activeUrl) { onBrowsingChange(activeUrl != null) }
    fun search(raw: String) {
        val q = raw.trim()
        if (q.isNotEmpty()) open(if (q.startsWith("http://") || q.startsWith("https://")) q else if (q.contains(".") && !q.contains(" ")) "https://$q" else "https://www.google.com/search?q=" + Uri.encode(q))
    }
    Column(Modifier.fillMaxSize().background(Color(0xFFF5F4F7))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = address, onValueChange = { address = it }, singleLine = true,
                placeholder = { Text("Search or enter URL", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Language, null) },
                trailingIcon = { IconButton(onClick = { search(address) }) { Text("Go", color = Color(0xFF6D35D4)) } },
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White, focusedContainerColor = Color.White))
            IconButton(onClick = { open("https://www.google.com") }) { Text("⌂", fontSize = 22.sp) }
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
                        Text(item.second, color = Color(0xFF292333), fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
            Text(when(category) { "Videos" -> "Videos to explore"; "Pictures" -> "Discover pictures"; "Music" -> "Music for you"; "African" -> "African trends"; "News" -> "Latest stories"; else -> "Explore the web" },
                color = Color(0xFF211638), fontSize = 19.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF211638), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(when(category) { "Videos" -> "Watch videos"; "Pictures" -> "Find images"; "Music" -> "Listen to music"; else -> "Your internet, all in one place" }, color = Color.White, fontSize = 21.sp)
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
            Row(Modifier.fillMaxWidth().background(Color.White), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { webView?.goBack() }) { Text("‹ Back") }
                TextButton(onClick = { webView?.reload() }) { Text("Reload") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { activeUrl = null; onBrowsingChange(false) }) { Text("Home") }
            }
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                WebView(ctx).apply {
                    webView = this
                    settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.databaseEnabled = true
                    settings.loadsImagesAutomatically = true; settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.setSupportMultipleWindows(false); settings.mediaPlaybackRequiresUserGesture = false
                    settings.allowContentAccess = true; settings.allowFileAccess = false
                    android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                    android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.userAgentString = DESKTOP_UA; settings.useWideViewPort = true; settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true; settings.displayZoomControls = false
                    webChromeClient = WebChromeClient()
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
}

private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

@Composable
private fun MediaHome(mediaUri: Uri?, onMediaSelected: (Uri?) -> Unit, onChooseFile: ((Uri?) -> Unit) -> Unit, onGrantFolder: () -> Unit, language: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mime = remember(mediaUri) { mediaUri?.let { context.contentResolver.getType(it).orEmpty() }.orEmpty() }
    val playable = mime.startsWith("audio/") || mime.startsWith("video/")
    val image = mime.startsWith("image/")
    var player by remember { mutableStateOf<MediaController?>(null) }
    val controllerFuture = remember {
        MediaController.Builder(context, SessionToken(context, ComponentName(context, MediaPlaybackService::class.java))).buildAsync()
    }
    DisposableEffect(controllerFuture) {
        controllerFuture.addListener({ try { player = controllerFuture.get() } catch (_: Exception) { } }, MoreExecutors.directExecutor())
        onDispose { MediaController.releaseFuture(controllerFuture) }
    }
    Column(Modifier.fillMaxSize().background(Ink).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("My files", color = SoftText, fontSize = 23.sp)
        Text("Photos, videos, music, documents and other files.", color = Color.LightGray, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onChooseFile { onMediaSelected(it) } }, modifier = Modifier.weight(1f)) { Text("Browse all files") }
            OutlinedButton(onClick = onGrantFolder) { Text("Choose folder") }
        }
        if (mediaUri == null) {
            Surface(shape = RoundedCornerShape(20.dp), color = Panel, modifier = Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxSize().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("♫", color = Violet, fontSize = 48.sp); Text("Your media library", color = SoftText, fontSize = 18.sp)
                    Text("Choose any file type. Images open here and supported audio/video play inside BYPASS.", color = Color.LightGray, fontSize = 13.sp)
                }
            }
        } else if (image) {
            Text(mediaUri.lastPathSegment ?: "Image", color = Violet)
            AndroidView(modifier = Modifier.fillMaxWidth().weight(1f), factory = { ctx ->
                android.widget.ImageView(ctx).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER; setBackgroundColor(android.graphics.Color.BLACK); setImageURI(mediaUri) }
            }, update = { it.setImageURI(mediaUri) })
            TextButton(onClick = { onMediaSelected(null) }) { Text("Close image") }
        } else if (playable) {
            Text(if (mime.startsWith("video/")) "Video player" else "Music player", color = Violet, fontSize = 18.sp)
            if (player != null) {
                AndroidView(modifier = Modifier.fillMaxWidth().height(if (mime.startsWith("video/")) 280.dp else 100.dp), factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } }, update = { it.player = player })
                LaunchedEffect(mediaUri, player) {
                    mediaUri?.let { player?.setMediaItem(MediaItem.fromUri(it)); player?.prepare(); player?.playWhenReady = true }
                }
            } else {
                Text("Preparing background player…", color = Color.LightGray)
            }
            Text(mediaUri.lastPathSegment ?: "Selected media", color = SoftText, maxLines = 2)
            TextButton(onClick = { onMediaSelected(null); player?.stop() }) { Text("Close player") }
        } else {
            Text("Selected file", color = Violet, fontSize = 18.sp)
            Text(mediaUri.lastPathSegment ?: "File", color = SoftText)
            Text("File type: \${mime.ifBlank { "Unknown" }}", color = Color.LightGray)
            Text("This format can be selected here; if BYPASS has no built-in viewer for it, choose a compatible app.", color = Color.LightGray, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply { setDataAndType(mediaUri, mime.ifBlank { "*/*" }); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    try { context.startActivity(Intent.createChooser(intent, "Open with")) } catch (_: Exception) { Toast.makeText(context, "No compatible app found", Toast.LENGTH_SHORT).show() }
                }) { Text("Open with app") }
                TextButton(onClick = { onMediaSelected(null) }) { Text("Close") }
            }
        }
    }
}
