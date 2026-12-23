package com.yasam.asistani

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.SeekBar
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.floatingactionbutton.FloatingActionButton
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private val prefsName = "asistan_shell_prefs"
    private val keyTabsJson = "tabs_json"
    private val keyActiveTabId = "active_tab_id"
    private val keyTextZoom = "text_zoom"
    private val keyPageZoom = "page_zoom"

    // Her sekmenin localStorage verisi ayrı/kalıcı kalsın diye sekme ID'siyle sabit kök
    private fun originForTab(tabId: String) = "https://$tabId.yasamasistani.local/"
    private fun fileForTab(tabId: String) = File(filesDir, "tab_$tabId.html")

    // Telefondan .html dosyası seçme başlatıcısı
    private val pickHtmlFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val inputStream = contentResolver.openInputStream(uri)
                val htmlContent = inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (!htmlContent.isNullOrBlank()) {
                    val active = getActiveTab()
                    val tabId = active.getString("id")
                    fileForTab(tabId).writeText(htmlContent, Charsets.UTF_8)
                    updateTabField(tabId, "mode", "html")
                    loadCurrentContent()
                    Toast.makeText(this, "HTML dosyası bu sekmeye yüklendi", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Seçilen dosya boş görünüyor", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Dosya okunamadı: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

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
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true

        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = WebViewClient()

        ensureDefaultTab()
        applyDisplaySettings()
        loadCurrentContent()

        fabMenu.setOnClickListener {
            showMainMenuDialog()
        }
    }

    private fun getPrefs() = getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    private fun getTabs(): JSONArray {
        val raw = getPrefs().getString(keyTabsJson, null)
        return if (raw.isNullOrBlank()) JSONArray() else JSONArray(raw)
    }

    private fun saveTabs(arr: JSONArray) {
        getPrefs().edit().putString(keyTabsJson, arr.toString()).apply()
    }

    private fun ensureDefaultTab() {
        val tabs = getTabs()
        if (tabs.length() == 0) {
            val first = JSONObject()
                .put("id", "ana")
                .put("name", "Ana Sekme")
                .put("mode", "html")
                .put("url", "")
            tabs.put(first)
            saveTabs(tabs)
            getPrefs().edit().putString(keyActiveTabId, "ana").apply()

            // Eski sürümde kayıtlı HTML dosyası varsa yeni sisteme taşı
            val legacyFile = File(filesDir, "asistan_user.html")
            if (legacyFile.exists() && !fileForTab("ana").exists()) {
                legacyFile.copyTo(fileForTab("ana"), overwrite = true)
            }
        }
    }

    private fun getActiveTab(): JSONObject {
        val tabs = getTabs()
        val activeId = getPrefs().getString(keyActiveTabId, null)
        for (i in 0 until tabs.length()) {
            val t = tabs.getJSONObject(i)
            if (t.getString("id") == activeId) return t
        }
        return tabs.getJSONObject(0)
    }

    private fun updateTabField(tabId: String, key: String, value: String) {
        val tabs = getTabs()
        for (i in 0 until tabs.length()) {
            val t = tabs.getJSONObject(i)
            if (t.getString("id") == tabId) {
                t.put(key, value)
                break
            }
        }
        saveTabs(tabs)
    }

    private fun applyDisplaySettings() {
        val textZoom = getPrefs().getInt(keyTextZoom, 100)
        val pageZoom = getPrefs().getInt(keyPageZoom, 100)
        webView.settings.textZoom = textZoom
        webView.setInitialScale(if (pageZoom == 100) 0 else pageZoom)
    }

    private fun loadCurrentContent() {
        val tab = getActiveTab()
        val tabId = tab.getString("id")
        val mode = tab.optString("mode", "html")
        val savedUrl = tab.optString("url", "")
        val name = tab.optString("name", "Sekme")

        applyDisplaySettings()

        if (mode == "url" && savedUrl.startsWith("http")) {
            webView.loadUrl(savedUrl)
            return
        }

        val file = fileForTab(tabId)
        if (file.exists()) {
            val htmlContent = file.readText(Charsets.UTF_8)
            webView.loadDataWithBaseURL(originForTab(tabId), htmlContent, "text/html", "UTF-8", null)
        } else {
            val welcomeHtml = """
                <!DOCTYPE html>
                <html lang="tr">
                <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head>
                <body style="background:#0b0d12;color:#f3f4f6;font-family:sans-serif;text-align:center;padding:48px 20px;">
                  <h2>$name</h2>
                  <p style="color:#9ca3af;margin-top:10px;">Sağ üstteki kalem ikonuna dokunarak <b>HTML Dosyası Seç</b>, <b>Kod Yapıştır</b> veya <b>Link Gir</b>.</p>
                </body>
                </html>
            """.trimIndent()
            webView.loadDataWithBaseURL(originForTab(tabId), welcomeHtml, "text/html", "UTF-8", null)
        }
    }

    private fun showMainMenuDialog() {
        val activeName = getActiveTab().optString("name", "Sekme")
        val textZoom = getPrefs().getInt(keyTextZoom, 100)
        val pageZoom = getPrefs().getInt(keyPageZoom, 100)

        val options = arrayOf(
            "🗂️ Sekmeler (Aktif: $activeName)",
            "➕ Yeni Sekme Ekle",
            "📁 Bu Sekmeye HTML Dosyası Seç",
            "📝 Bu Sekmenin HTML Kodunu Güncelle",
            "🔗 Bu Sekmeye Link (URL) Gir",
            "🔠 Yazı Boyutu (%$textZoom)",
            "🔍 Sayfa Yakınlaştırma (%$pageZoom)"
        )

        AlertDialog.Builder(this)
            .setTitle("Asistan Menü")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showTabsDialog()
                    1 -> showNewTabDialog()
                    2 -> pickHtmlFile.launch(arrayOf("text/html", "application/xhtml+xml", "*/*"))
                    3 -> showHtmlEditorDialog()
                    4 -> showUrlEditorDialog()
                    5 -> showZoomDialog(isTextZoom = true)
                    6 -> showZoomDialog(isTextZoom = false)
                }
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun showTabsDialog() {
        val tabs = getTabs()
        val activeId = getActiveTab().getString("id")
        val names = Array(tabs.length()) { i ->
            val t = tabs.getJSONObject(i)
            val prefix = if (t.getString("id") == activeId) "✓ " else "   "
            prefix + t.optString("name", "Sekme ${i + 1}")
        }

        AlertDialog.Builder(this)
            .setTitle("Sekme Seç")
            .setItems(names) { _, which ->
                val chosen = tabs.getJSONObject(which)
                getPrefs().edit().putString(keyActiveTabId, chosen.getString("id")).apply()
                loadCurrentContent()
            }
            .setNeutralButton("Aktif Sekmeyi Sil") { _, _ ->
                if (tabs.length() <= 1) {
                    Toast.makeText(this, "En az 1 sekme kalmalı", Toast.LENGTH_SHORT).show()
                } else {
                    deleteActiveTab()
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun showNewTabDialog() {
        val editText = EditText(this)
        editText.hint = "Örn: Kitaplar, Spor, Notlar"
        editText.setPadding(36, 24, 36, 24)

        AlertDialog.Builder(this)
            .setTitle("Yeni Sekme Ekle")
            .setView(editText)
            .setPositiveButton("Oluştur") { _, _ ->
                val title = editText.text.toString().trim().ifEmpty { "Yeni Sekme" }
                val newId = "tab" + System.currentTimeMillis()
                val tabs = getTabs()
                tabs.put(
                    JSONObject()
                        .put("id", newId)
                        .put("name", title)
                        .put("mode", "html")
                        .put("url", "")
                )
                saveTabs(tabs)
                getPrefs().edit().putString(keyActiveTabId, newId).apply()
                loadCurrentContent()
                Toast.makeText(this, "'$title' sekmesi açıldı", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun deleteActiveTab() {
        val tabs = getTabs()
        val activeId = getActiveTab().getString("id")
        val updated = JSONArray()
        for (i in 0 until tabs.length()) {
            val t = tabs.getJSONObject(i)
            if (t.getString("id") != activeId) updated.put(t)
        }
        fileForTab(activeId).delete()
        saveTabs(updated)
        getPrefs().edit().putString(keyActiveTabId, updated.getJSONObject(0).getString("id")).apply()
        loadCurrentContent()
        Toast.makeText(this, "Sekme silindi", Toast.LENGTH_SHORT).show()
    }

    private fun showHtmlEditorDialog() {
        val tabId = getActiveTab().getString("id")
        val file = fileForTab(tabId)
        val editText = EditText(this)
        editText.hint = "Buraya tam HTML kodunu yapıştır..."
        editText.minLines = 8
        editText.maxLines = 14
        editText.setPadding(36, 24, 36, 24)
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
                    updateTabField(tabId, "mode", "html")
                    loadCurrentContent()
                    Toast.makeText(this, "HTML güncellendi", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun showUrlEditorDialog() {
        val tab = getActiveTab()
        val tabId = tab.getString("id")
        val editText = EditText(this)
        editText.hint = "https://ornek.netlify.app"
        editText.setText(tab.optString("url", ""))
        editText.setPadding(36, 24, 36, 24)

        AlertDialog.Builder(this)
            .setTitle("HTML Linki (URL) Gir")
            .setMessage("Netlify, GitHub Pages veya başka bir HTTPS adresini yapıştır.")
            .setView(editText)
            .setPositiveButton("Aç ve Kaydet") { _, _ ->
                val url = editText.text.toString().trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    updateTabField(tabId, "mode", "url")
                    updateTabField(tabId, "url", url)
                    loadCurrentContent()
                    Toast.makeText(this, "Link kaydedildi", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Geçerli bir http/https linki girin", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun showZoomDialog(isTextZoom: Boolean) {
        val key = if (isTextZoom) keyTextZoom else keyPageZoom
        val current = getPrefs().getInt(key, 100)

        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(48, 32, 48, 16)

        val label = TextView(this)
        label.text = "%$current"
        label.textSize = 18f

        val seekBar = SeekBar(this)
        seekBar.max = 150 // 50..200 arası
        seekBar.progress = (current - 50).coerceIn(0, 150)
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                label.text = "%${progress + 50}"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        container.addView(label)
        container.addView(seekBar)

        AlertDialog.Builder(this)
            .setTitle(if (isTextZoom) "Yazı Boyutu (%)" else "Sayfa Yakınlaştırma (%)")
            .setView(container)
            .setPositiveButton("Uygula") { _, _ ->
                val value = seekBar.progress + 50
                getPrefs().edit().putInt(key, value).apply()
                applyDisplaySettings()
                loadCurrentContent()
                Toast.makeText(this, "Ayarlandı: %$value", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Sıfırla (%100)") { _, _ ->
                getPrefs().edit().putInt(key, 100).apply()
                applyDisplaySettings()
                loadCurrentContent()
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
