package com.matheus.webviewcursor

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.view.PointerIcon
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    private lateinit var web: CursorWebView
    private lateinit var urlBox: EditText
    private lateinit var prefs: SharedPreferences
    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) savePhoto(uri)
    }

    private val chrome = object : WebChromeClient() {
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (customView != null) { callback.onCustomViewHidden(); return }
            customView = view
            customCb = callback
            (window.decorView as FrameLayout).addView(
                view, FrameLayout.LayoutParams(-1, -1)
            )
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }

        override fun onHideCustomView() {
            customView?.let { (window.decorView as FrameLayout).removeView(it) }
            customView = null
            customCb?.onCustomViewHidden()
            customCb = null
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = 0
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences("cursor", Context.MODE_PRIVATE)

        web = findViewById(R.id.web)
        urlBox = findViewById(R.id.urlBox)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }
        web.webChromeClient = chrome
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean = false
            override fun onPageStarted(v: WebView, url: String, f: Bitmap?) { urlBox.setText(url) }
        }

        findViewById<Button>(R.id.btnBack).setOnClickListener { if (web.canGoBack()) web.goBack() }
        findViewById<Button>(R.id.btnGo).setOnClickListener { go() }
        findViewById<Button>(R.id.btnMouse).setOnClickListener { showCursorMenu() }
        urlBox.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO || id == EditorInfo.IME_ACTION_DONE) { go(); true } else false
        }

        onBackPressedDispatcher.addCallback(this) {
            when {
                customView != null -> chrome.onHideCustomView()
                web.canGoBack() -> web.goBack()
                else -> { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
            }
        }

        applyCursor()
        if (savedInstanceState == null) web.loadUrl("https://www.youtube.com")
    }

    // ---------- navegação ----------
    private fun go() {
        var v = urlBox.text.toString().trim()
        if (v.isEmpty()) return
        v = when {
            Regex("^[a-zA-Z]+://").containsMatchIn(v) -> v
            Regex("\\.\\w{2,}").containsMatchIn(v) && !v.contains(" ") -> "https://$v"
            else -> "https://www.google.com/search?q=" + Uri.encode(v)
        }
        web.loadUrl(v)
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(urlBox.windowToken, 0)
    }

    // ---------- menu do mouse ----------
    private fun showCursorMenu() {
        val items = arrayOf("Seta", "Neon", "Mira", "Ponto", "Anel", "📷 Foto da galeria", "↔️ Tamanho")
        AlertDialog.Builder(this).setTitle("Mouse")
            .setItems(items) { _, i ->
                when (i) {
                    in 0..4 -> { prefs.edit().putInt("preset", i).apply(); applyCursor() }
                    5 -> pickPhoto.launch("image/*")
                    6 -> sizeDialog()
                }
            }.show()
    }

    private fun sizeDialog() {
        val sb = SeekBar(this).apply { max = 80; progress = prefs.getInt("size", 40) - 16; setPadding(48, 48, 48, 48) }
        AlertDialog.Builder(this).setTitle("Tamanho do mouse (16–96 px)").setView(sb)
            .setPositiveButton("OK") { _, _ ->
                prefs.edit().putInt("size", sb.progress + 16).apply(); applyCursor()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun savePhoto(uri: Uri) {
        val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        if (bmp == null) { Toast.makeText(this, "Não consegui abrir a foto", Toast.LENGTH_SHORT).show(); return }
        val r = min(1f, 256f / max(bmp.width, bmp.height))
        val sc = Bitmap.createScaledBitmap(
            bmp, max(1, (bmp.width * r).toInt()), max(1, (bmp.height * r).toInt()), true
        )
        File(filesDir, "cursor.png").outputStream().use { sc.compress(Bitmap.CompressFormat.PNG, 100, it) }
        prefs.edit().putInt("preset", -1).apply()
        applyCursor()
    }

    // ---------- cursor real ----------
    private fun applyCursor() {
        val size = prefs.getInt("size", 40)
        var preset = prefs.getInt("preset", 0)
        val photo = File(filesDir, "cursor.png")
        if (preset == -1 && !photo.exists()) preset = 0

        val (bmp, hx, hy) = if (preset == -1) photoBitmap(photo, size) else presetBitmap(preset, size)
        web.cursorIcon = PointerIcon.create(bmp, hx, hy)
        web.setPointerIcon(web.cursorIcon)   // reforço
    }

    private fun photoBitmap(f: File, s: Int): Triple<Bitmap, Float, Float> {
        val src = BitmapFactory.decodeFile(f.path)
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val r = min(s.toFloat() / src.width, s.toFloat() / src.height)
        val w = src.width * r; val h = src.height * r
        Canvas(out).drawBitmap(src, null, RectF((s - w) / 2, (s - h) / 2, (s + w) / 2, (s + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        return Triple(out, s / 2f, s / 2f)
    }

    private fun presetBitmap(i: Int, s: Int): Triple<Bitmap, Float, Float> {
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val f = s.toFloat()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = max(2f, f / 14f); strokeJoin = Paint.Join.ROUND
        }
        fun arrow(): Path = Path().apply {
            moveTo(f * .06f, f * .04f); lineTo(f * .80f, f * .55f); lineTo(f * .50f, f * .60f)
            lineTo(f * .36f, f * .95f); close()
        }
        var hx = f / 2; var hy = f / 2
        when (i) {
            0 -> { fill.color = Color.WHITE; line.color = Color.BLACK; c.drawPath(arrow(), fill); c.drawPath(arrow(), line); hx = 2f; hy = 2f }
            1 -> { fill.color = Color.CYAN; line.color = Color.MAGENTA; c.drawPath(arrow(), fill); c.drawPath(arrow(), line); hx = 2f; hy = 2f }
            2 -> {
                line.color = Color.RED
                c.drawCircle(f / 2, f / 2, f * .28f, line)
                c.drawLine(f / 2, 0f, f / 2, f * .24f, line); c.drawLine(f / 2, f * .76f, f / 2, f, line)
                c.drawLine(0f, f / 2, f * .24f, f / 2, line); c.drawLine(f * .76f, f / 2, f, f / 2, line)
                fill.color = Color.RED; c.drawCircle(f / 2, f / 2, f * .05f, fill)
            }
            3 -> { fill.color = Color.GREEN; line.color = Color.BLACK; c.drawCircle(f / 2, f / 2, f * .2f, fill); c.drawCircle(f / 2, f / 2, f * .2f, line) }
            else -> {
                line.color = Color.WHITE; line.strokeWidth = max(3f, f / 10f)
                c.drawCircle(f / 2, f / 2, f * .34f, line)
                fill.color = Color.WHITE; c.drawCircle(f / 2, f / 2, f * .06f, fill)
            }
        }
        return Triple(b, hx.coerceIn(0f, f - 1), hy.coerceIn(0f, f - 1))
    }
}
