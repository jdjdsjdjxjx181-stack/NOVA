package com.nova.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.*
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var homeWeb: WebView
    private lateinit var browserWeb: WebView
    private lateinit var browserLayout: LinearLayout
    private lateinit var addressBar: EditText
    private lateinit var root: FrameLayout
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val worker = Executors.newSingleThreadExecutor()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        root = FrameLayout(this)
        homeWeb = createWebView()
        browserWeb = createWebView()

        homeWeb.addJavascriptInterface(NovaBridge(), "NOVA")
        homeWeb.webViewClient = WebViewClient()

        homeWeb.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                startActivityForResult(intent, 1001)
                return true
            }
        }

        browserWeb.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                addressBar.setText(url ?: "")
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                addressBar.setText(url ?: "")
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                return false
            }
        }

        browserLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(16, 13, 28))
            visibility = View.GONE
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(6, 8, 6, 8)
            setBackgroundColor(Color.rgb(27, 23, 43))
        }

        fun toolButton(label: String, action: () -> Unit): Button {
            return Button(this).apply {
                text = label
                textSize = 14f
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.rgb(52, 43, 76))
                setOnClickListener { action() }
            }
        }

        toolbar.addView(toolButton("‹") {
            if (browserWeb.canGoBack()) browserWeb.goBack()
        })

        toolbar.addView(toolButton("⌂") { showHome() })

        addressBar = EditText(this).apply {
            singleLine = true
            textSize = 13f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            hint = "Адрес или поисковый запрос"
            setPadding(10, 4, 10, 4)
            setBackgroundColor(Color.rgb(48, 41, 65))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, _, _ ->
                navigate(addressBar.text.toString())
                true
            }
        }

        toolbar.addView(addressBar, LinearLayout.LayoutParams(0, 48, 1f))
        toolbar.addView(toolButton("↻") { browserWeb.reload() })
        browserLayout.addView(toolbar)
        browserLayout.addView(
            browserWeb,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        root.addView(homeWeb)
        root.addView(browserLayout)
        setContentView(root)

        homeWeb.loadUrl("file:///android_asset/index.html")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        return WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
    }

    private fun showHome() {
        browserLayout.visibility = View.GONE
        homeWeb.visibility = View.VISIBLE
    }

    private fun openBrowser(url: String) {
        homeWeb.visibility = View.GONE
        browserLayout.visibility = View.VISIBLE
        browserWeb.loadUrl(url)
    }

    private fun navigate(address: String) {
        val value = address.trim()
        if (value.isBlank()) return

        val url = when {
            value.startsWith("https://") || value.startsWith("http://") -> value
            value.contains(".") && !value.contains(" ") -> "https://$value"
            else -> "https://www.google.com/search?q=" + URLEncoder.encode(value, "UTF-8")
        }
        openBrowser(url)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001) {
            val uri = if (resultCode == RESULT_OK) data?.data else null
            fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
            fileCallback = null
        }
    }

    inner class NovaBridge {
        @JavascriptInterface
        fun openUrl(address: String) {
            runOnUiThread { navigate(address) }
        }

        @JavascriptInterface
        fun saveApiKey(key: String) {
            getSharedPreferences("nova_settings", MODE_PRIVATE)
                .edit().putString("deepseek_key", key.trim()).apply()
        }

        @JavascriptInterface
        fun askDeepSeek(message: String, assistantName: String, personality: String) {
            worker.execute {
                val key = getSharedPreferences("nova_settings", MODE_PRIVATE)
                    .getString("deepseek_key", "") ?: ""

                val answer = try {
                    if (key.isBlank()) {
                        "Сначала добавь API-ключ DeepSeek в настройках."
                    } else {
                        val connection = URL("https://api.deepseek.com/chat/completions")
                            .openConnection() as HttpURLConnection

                        connection.requestMethod = "POST"
                        connection.connectTimeout = 20000
                        connection.readTimeout = 60000
                        connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json")
                        connection.setRequestProperty("Authorization", "Bearer $key")

                        val prompt = "Твоё имя: $assistantName. Твой характер: $personality. Отвечай на русском языке."
                        val messages = org.json.JSONArray()
                            .put(JSONObject().put("role", "system").put("content", prompt))
                            .put(JSONObject().put("role", "user").put("content", message))

                        val body = JSONObject()
                            .put("model", "deepseek-chat")
                            .put("messages", messages)
                            .put("temperature", 0.7)

                        connection.outputStream.bufferedWriter(Charsets.UTF_8).use {
                            it.write(body.toString())
                        }

                        val response = if (connection.responseCode in 200..299) {
                            connection.inputStream.bufferedReader().use { it.readText() }
                        } else {
                            connection.errorStream?.bufferedReader()?.use { it.readText() }
                                ?: "HTTP ${connection.responseCode}"
                        }
                        connection.disconnect()

                        val json = JSONObject(response)
                        if (json.has("error")) {
                            json.getJSONObject("error").optString("message", "Ошибка API")
                        } else {
                            json.getJSONArray("choices").getJSONObject(0)
                                .getJSONObject("message").getString("content")
                        }
                    }
                } catch (e: Exception) {
                    "Ошибка соединения: ${e.message ?: "проверь интернет"}"
                }

                runOnUiThread {
                    homeWeb.evaluateJavascript(
                        "window.onAiReply(${JSONObject.quote(answer)})", null
                    )
                }
            }
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (browserLayout.visibility == View.VISIBLE) {
            if (browserWeb.canGoBack()) browserWeb.goBack() else showHome()
        } else if (homeWeb.canGoBack()) {
            homeWeb.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}
