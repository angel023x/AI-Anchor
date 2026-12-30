package com.omnideck.app

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URLEncoder

data class AiService(
    val id: String,
    val name: String,
    val url: String,
    val inputSelector: String = "textarea, [contenteditable='true']",
    val isSearch: Boolean = false
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable persistent cookies across app restarts so you only sign in once
        CookieManager.getInstance().setAcceptCookie(true)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                OmniDeckAndroidApp()
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OmniDeckAndroidApp() {
    val context = LocalContext.current

    // Core AI roster (plus you can add your own custom Grok Bot URLs)
    val services = remember {
        mutableStateListOf(
            AiService(
                id = "gemini",
                name = "Gemini",
                url = "https://gemini.google.com/",
                inputSelector = "rich-textarea [contenteditable='true'], textarea"
            ),
            AiService(
                id = "grok",
                name = "Grok",
                url = "https://grok.com/"
            ),
            AiService(
                id = "meta",
                name = "Meta AI",
                url = "https://www.meta.ai/"
            ),
            AiService(
                id = "search",
                name = "Google Search",
                url = "https://www.google.com/",
                isSearch = true
            )
        )
    }

    // Keep live WebView instances in memory so switching tabs keeps your session & chats instant
    val webViews = remember { mutableStateMapOf<String, WebView>() }
    var activeTabId by remember { mutableStateOf("gemini") }
    val selectedForBroadcast = remember {
        mutableStateMapOf("gemini" to true, "grok" to true, "meta" to true, "search" to true)
    }

    var promptText by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("") }
    var showAddBotDialog by remember { mutableStateOf(false) }

    // Helper: create a persistent WebView for each AI service
    fun getOrCreateWebView(service: AiService): WebView {
        return webViews.getOrPut(service.id) {
            WebView(context).apply {
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = settings.userAgentString.replace("; wv", "")
                }
                webViewClient = WebViewClient()
                webChromeClient = WebChromeClient()
                loadUrl(service.url)
            }
        }
    }

    // Helper: broadcast a single prompt to every checked AI WebView simultaneously
    fun broadcastPrompt(prompt: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return

        var count = 0
        services.forEach { service ->
            if (selectedForBroadcast[service.id] == true) {
                val wv = getOrCreateWebView(service)
                if (service.isSearch) {
                    val encoded = URLEncoder.encode(cleanPrompt, "UTF-8")
                    wv.loadUrl("https://www.google.com/search?q=$encoded")
                } else {
                    val escapedPrompt = cleanPrompt
                        .replace("\\", "\\\\")
                        .replace("`", "\\`")
                        .replace("$", "\\$")
                    val js = """
                        (function() {
                            const el = document.querySelector("${service.inputSelector}");
                            if (!el) return false;
                            el.focus();
                            if (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT') {
                                el.value = `$escapedPrompt`;
                                el.dispatchEvent(new Event('input', { bubbles: true }));
                            } else {
                                document.execCommand('selectAll', false, null);
                                document.execCommand('insertText', false, `$escapedPrompt`);
                            }
                            el.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true }));
                            return true;
                        })();
                    """.trimIndent()
                    wv.evaluateJavascript(js, null)
                }
                count++
            }
        }
        statusMessage = "Sent to $count AI(s)"
        promptText = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
            .systemBarsPadding()
    ) {
        // Top Header + AI Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF121215))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "AI Anchor",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = { showAddBotDialog = true }) {
                Text("+ Add Bot", color = Color(0xFF10B981), fontSize = 12.sp)
            }
        }

        // Scrollable AI Tabs (Switch active full-screen WebView)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF121215))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            services.forEach { service ->
                val isActive = service.id == activeTabId
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isActive) Color(0xFF10B981).copy(alpha = 0.2f) else Color(0xFF18181C),
                    modifier = Modifier.clickable { activeTabId = service.id }
                ) {
                    Text(
                        text = service.name,
                        color = if (isActive) Color(0xFF6EE7B7) else Color(0xFFA1A1AA),
                        fontSize = 12.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Main Active WebView Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val activeService = services.find { it.id == activeTabId } ?: services.first()
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { getOrCreateWebView(activeService) },
                update = { /* WebView stays cached per service */ }
            )
        }

        // Bottom Unified Broadcast Dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF121215))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Checkboxes to pick which AIs receive the broadcast
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                services.forEach { service ->
                    val checked = selectedForBroadcast[service.id] == true
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(Color(0xFF18181C), RoundedCornerShape(999.dp))
                            .clickable { selectedForBroadcast[service.id] = !checked }
                            .padding(end = 10.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { selectedForBroadcast[service.id] = it },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF10B981))
                        )
                        Text(service.name, color = Color(0xFFE4E4E7), fontSize = 11.sp)
                    }
                }
            }

            if (statusMessage.isNotEmpty()) {
                Text(statusMessage, color = Color(0xFF10B981), fontSize = 11.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = { Text("Ask all checked AIs...", fontSize = 13.sp) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = { broadcastPrompt(promptText) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Text("Send", color = Color(0xFF052E16), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Add Custom Grok Bot Dialog
    if (showAddBotDialog) {
        var botName by remember { mutableStateOf("") }
        var botUrl by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddBotDialog = false },
            title = { Text("Add Custom AI or Grok Bot") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = botName,
                        onValueChange = { botName = it },
                        label = { Text("Bot Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = botUrl,
                        onValueChange = { botUrl = it },
                        label = { Text("Bot URL (https://grok.com/...)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (botName.isNotBlank() && botUrl.isNotBlank()) {
                        val cleanUrl = if (botUrl.startsWith("http")) botUrl else "https://$botUrl"
                        val id = "bot-${System.currentTimeMillis()}"
                        services.add(AiService(id = id, name = botName.trim(), url = cleanUrl.trim()))
                        selectedForBroadcast[id] = true
                        activeTabId = id
                        showAddBotDialog = false
                    }
                }) {
                    Text("Pin Bot")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddBotDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
```
