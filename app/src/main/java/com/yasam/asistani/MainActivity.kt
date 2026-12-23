package com.yasam.asistani

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private val htmlFileName = "asistan_user.html"
    private val baseOrigin = "https://local.yasamasistani/"
    private val prefsName = "asistan_shell_prefs"
    private val keyMode = "mode" // "html" or "url"
    private val keyUrl = "saved_url"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        val fabMenu: FloatingActionButton = findViewById(R.id.fabMenu)

        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = true

        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = WebViewClient()

        loadCurrentContent()

        fabMenu.setOnClickListener {
            showModeDialog()
        }
    }

    private fun loadCurrentContent() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val mode = prefs.getString(keyMode, "html") ?: "html"
        val savedUrl = prefs.getString(keyUrl, "") ?: ""

        if (mode == "url" && savedUrl.startsWith("http")) {
            webView.loadUrl(savedUrl)
            return
        }

        val file = File(filesDir, htmlFileName)
        if (file.exists()) {
            val htmlContent = file.readText(Charsets.UTF_8)
            webView.loadDataWithBaseURL(baseOrigin, htmlContent, "text/html", "UTF-8", null)
        } else {
            val welcomeHtml = """
                <!DOCTYPE html>
                <html lang="tr">
                <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head>
                <body style="background:#0b0d12;color:#f3f4f6;font-family:sans-serif;text-align:center;padding:48px 20px;">
                  <h2>Yaşam Asistanı APK Hazır</h2>
                  <p style="color:#9ca3af;margin-top:10px;">Sağ üstteki kalem ikonuna dokunarak <b>HTML Kodu Yapıştırabilir</b> veya <b>Link Girebilirsin</b>.</p>
                </body>
                </html>
            """.trimIndent()
            webView.loadDataWithBaseURL(baseOrigin, welcomeHtml, "text/html", "UTF-8", null)
        }
    }

    private fun showModeDialog() {
        val options = arrayOf("📝 Ham HTML Kodunu Güncelle", "🔗 HTML Linki (URL) Gir")
        AlertDialog.Builder(this)
            .setTitle("İçerik Seçimi")
            .setItems(options) { _, which ->
                if (which == 0) showHtmlEditorDialog()
                else showUrlEditorDialog()
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun showHtmlEditorDialog() {
        val editText = EditText(this)
        editText.hint = "Buraya tam HTML kodunu yapıştır..."
        editText.minLines = 8
        editText.maxLines = 14
        editText.setPadding(36, 24, 36, 24)

        val file = File(filesDir, htmlFileName)
        if (file.exists()) {
            editText.setText(file.readText(Charsets.UTF_8))
        }

        AlertDialog.Builder(this)
            .setTitle("HTML Kodunu Güncelle")
            .setMessage("Kaydettiğinde görünüm yenilenir; işaretlediğin veriler (localStorage) silinmez.")
            .setView(editText)
            .setPositiveButton("Kaydet ve Çalıştır") { _, _ ->
                val newHtml = editText.text.toString()
                if (newHtml.isNotBlank()) {
                    file.writeText(newHtml, Charsets.UTF_8)
                    getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                        .edit().putString(keyMode, "html").apply()
                    loadCurrentContent()
                    Toast.makeText(this, "HTML güncellendi", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun showUrlEditorDialog() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val editText = EditText(this)
        editText.hint = "https://ornek.netlify.app"
        editText.setText(prefs.getString(keyUrl, ""))
        editText.setPadding(36, 24, 36, 24)

        AlertDialog.Builder(this)
            .setTitle("HTML Linki (URL) Gir")
            .setMessage("Netlify, GitHub Pages veya başka bir HTTPS adresini yapıştır.")
            .setView(editText)
            .setPositiveButton("Aç ve Kaydet") { _, _ ->
                val url = editText.text.toString().trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    prefs.edit()
                        .putString(keyMode, "url")
                        .putString(keyUrl, url)
                        .apply()
                    loadCurrentContent()
                    Toast.makeText(this, "Link kaydedildi", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Geçerli bir http/https linki girin", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
