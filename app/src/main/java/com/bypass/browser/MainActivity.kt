package com.bypass.browser

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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

private val Ink = Color(0xFF100B20)
private val Panel = Color(0xFF211638)
private val Violet = Color(0xFF9B6DFF)
private val SoftText = Color(0xFFEDE7FA)

class MainActivity : ComponentActivity() {
    private val smsRoleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    private val mediaPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("bypass_local", Context.MODE_PRIVATE)
        setContent {
            var displayName by remember { mutableStateOf(prefs.getString("display_name", "").orEmpty()) }
            var tab by remember { mutableStateOf("Messages") }
            MaterialTheme(colorScheme = darkColorScheme(primary = Violet, background = Ink, surface = Panel, onBackground = SoftText, onSurface = SoftText)) {
                if (displayName.isBlank()) {
                    NameSetupScreen { value ->
                        prefs.edit().putString("display_name", value.trim()).apply()
                        displayName = value.trim()
                    }
                } else {
                    MainShell(displayName, tab, { tab = it }, { mediaPicker.launch(arrayOf("audio/*", "video/*")) }, ::requestSmsRole)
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
private fun MainShell(name: String, tab: String, onTab: (String) -> Unit, onChooseMedia: () -> Unit, onMakeDefaultSms: () -> Unit) {
    Scaffold(
        containerColor = Ink,
        topBar = {
            Column(Modifier.fillMaxWidth().background(Ink).padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("BYPASS", color = Violet, fontSize = 25.sp)
                Text("Hello, $name", color = SoftText, fontSize = 13.sp)
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selected = tab == "Messages", onClick = { onTab("Messages") }, icon = { Icon(Icons.Default.Message, null) }, label = { Text("Messages") })
                NavigationBarItem(selected = tab == "Browser", onClick = { onTab("Browser") }, icon = { Icon(Icons.Default.Language, null) }, label = { Text("Browser") })
                NavigationBarItem(selected = tab == "Media", onClick = { onTab("Media") }, icon = { Icon(Icons.Default.MusicNote, null) }, label = { Text("Media") })
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            when (tab) {
                "Messages" -> MessagesHome(onMakeDefaultSms)
                "Browser" -> BrowserHome()
                else -> MediaHome(onChooseMedia)
            }
        }
    }
}

@Composable
private fun MessagesHome(onMakeDefaultSms: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Your messages", color = SoftText, fontSize = 22.sp)
        Text("Choose BYPASS as your default SMS app to manage your phone's text messages.", color = Color.LightGray)
        Button(onClick = onMakeDefaultSms, shape = RoundedCornerShape(14.dp)) { Text("Set as default SMS app") }
        Text("Inbox, conversations and sending are the next implementation milestone.", color = Color.LightGray, fontSize = 12.sp)
    }
}

@Composable
private fun BrowserHome() {
    var address by remember { mutableStateOf("https://www.google.com") }
    var currentUrl by remember { mutableStateOf("https://www.google.com") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = address, onValueChange = { address = it }, singleLine = true,
            label = { Text("Search or enter website") }, modifier = Modifier.fillMaxWidth(),
            trailingIcon = { TextButton(onClick = {
                currentUrl = if (address.startsWith("http://") || address.startsWith("https://")) address
                    else "https://www.google.com/search?q=" + Uri.encode(address)
            }) { Text("GO") } }
        )
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                webChromeClient = WebChromeClient()
                loadUrl(currentUrl)
            }
        }, update = { view -> if (view.url != currentUrl) view.loadUrl(currentUrl) })
    }
}

@Composable
private fun MediaHome(onChooseMedia: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Your media", color = SoftText, fontSize = 22.sp)
        Button(onClick = onChooseMedia) { Text("Choose music or video") }
        Text("Select a local audio or video file. Playback controls are the next milestone.", color = Color.LightGray, fontSize = 13.sp)
    }
}
