package com.nova.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.*
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val worker = Executors.newSingleThreadExecutor()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.settings.loadsImagesAutomatically = true
        web.webViewClient = WebViewClient()
        web.webChromeClient = object : WebChromeClient() {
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
        web.addJavascriptInterface(NovaBridge(), "NOVA")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
    }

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
            runOnUiThread {
                val value = address.trim()
                val url = if (value.startsWith("http://") || value.startsWith("https://")) {
                    value
                } else {
                    "https://www.google.com/search?q=" +
                        java.net.URLEncoder.encode(value, "UTF-8")
                }
                web.loadUrl(url)
            }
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
                        val connection =
                            URL("https://api.deepseek.com/chat/completions")
                                .openConnection() as HttpURLConnection

                        connection.requestMethod = "POST"
                        connection.connectTimeout = 20000
                        connection.readTimeout = 60000
                        connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json")
                        connection.setRequestProperty("Authorization", "Bearer $key")

                        val systemPrompt =
                            "Твоё имя: $assistantName. Твой характер: $personality. " +
                            "Отвечай на русском языке, естественно и в соответствии с характером."

                        val messages = org.json.JSONArray()
                            .put(JSONObject().put("role", "system").put("content", systemPrompt))
                            .put(JSONObject().put("role", "user").put("content", message))

                        val body = JSONObject()
                            .put("model", "deepseek-chat")
                            .put("messages", messages)
                            .put("stream", false)

                        OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use {
                            it.write(body.toString())
                        }

                        val code = connection.responseCode
                        val stream = if (code in 200..299)
                            connection.inputStream else connection.errorStream
                        val response = stream.bufferedReader().use { it.readText() }
                        val json = JSONObject(response)

                        if (code !in 200..299) {
                            "Ошибка DeepSeek: " +
                                (json.optJSONObject("error")?.optString("message")
                                    ?: code.toString())
                        } else {
                            json.getJSONArray("choices")
                                .getJSONObject(0)
                                .getJSONObject("message")
                                .getString("content")
                        }
                    }
                } catch (e: Exception) {
                    "Ошибка соединения: ${e.message ?: "проверь интернет"}"
                }

                runOnUiThread {
                    web.evaluateJavascript(
                        "window.onAiReply(${JSONObject.quote(answer)})", null
                    )
                }
            }
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}
