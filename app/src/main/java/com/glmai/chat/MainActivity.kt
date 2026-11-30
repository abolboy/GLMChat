package com.glmai.chat

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var header: LinearLayout
    private lateinit var btnBack: ImageButton
    private lateinit var btnRefresh: ImageButton
    private lateinit var btnFullscreen: ImageButton
    private lateinit var rootLayout: ViewGroup

    private var isFullscreen = false
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var loginWebView: WebView? = null
    private var loginContainer: FrameLayout? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (filePathCallback == null) return@registerForActivityResult

        val results: Array<Uri>? = if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val data = result.data
            when {
                data?.clipData != null -> {
                    val count = data.clipData!!.itemCount
                    Array(count) { i -> data.clipData!!.getItemAt(i).uri }
                }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
        } else null

        filePathCallback?.onReceiveValue(results)
        filePathCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = 0xFF121218.toInt()
        window.navigationBarColor = 0xFF0B0B0F.toInt()

        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false

        setContentView(R.layout.activity_main)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        rootLayout = findViewById(android.R.id.content)
        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        header = findViewById(R.id.header)
        btnBack = findViewById(R.id.btnBack)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnFullscreen = findViewById(R.id.btnFullscreen)

        setupMainWebView()
        setupButtons()

        webView.loadUrl("https://chat.z.ai")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupMainWebView() {
        configureWebView(webView, isLogin = false)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                view?.loadUrl(request?.url?.toString() ?: return false)
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                progressBar.visibility = View.VISIBLE
                updateBackButton()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progressBar.visibility = View.GONE
                updateBackButton()
                CookieManager.getInstance().flush()
                injectAntiDetection(view)
            }
        }

        webView.webChromeClient = createChromeClient()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(wv: WebView, isLogin: Boolean) {
        val s = wv.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.allowFileAccess = true
        s.allowContentAccess = true
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = true
        s.loadsImagesAutomatically = true
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.setSupportZoom(true)
        s.builtInZoomControls = false

        // User-Agent متفاوت برای صفحه لاگین
        s.userAgentString = if (isLogin) {
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        } else {
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
    }

    private fun createChromeClient() = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            progressBar.progress = newProgress
            progressBar.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
        }

        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?
        ): Boolean {
            this@MainActivity.filePathCallback?.onReceiveValue(null)
            this@MainActivity.filePathCallback = filePathCallback

            val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }

            try {
                fileChooserLauncher.launch(intent)
            } catch (e: Exception) {
                this@MainActivity.filePathCallback = null
                return false
            }
            return true
        }
    }

    private fun injectAntiDetection(view: WebView?) {
        val js = """
            (function() {
                try {
                    Object.defineProperty(navigator, 'webdriver', {get: () => undefined});
                    window.chrome = window.chrome || { runtime: {} };
                    Object.defineProperty(navigator, 'plugins', {get: () => [1,2,3,4,5]});
                    Object.defineProperty(navigator, 'languages', {get: () => ['en-US','en','fa']});
                } catch(e) {}
            })();
        """.trimIndent()
        view?.evaluateJavascript(js, null)
    }

    private fun openLoginWebView() {
        if (loginContainer != null) return

        val container = FrameLayout(this)
        container.setBackgroundColor(Color.BLACK)

        val loginHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF121218.toInt())
            setPadding(16, 24, 16, 16)
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(this).apply {
            text = "ورود به حساب"
            setTextColor(Color.WHITE)
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = Button(this).apply {
            text = "بستن"
            setOnClickListener { closeLoginWebView() }
        }

        loginHeader.addView(title)
        loginHeader.addView(closeBtn)

        val loginWv = WebView(this)
        loginWebView = loginWv
        configureWebView(loginWv, isLogin = true)

        loginWv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                // اگر لاگین موفق شد و به صفحه اصلی برگشت
                if (url.contains("chat.z.ai") && !url.contains("login") && !url.contains("signin") && !url.contains("auth")) {
                    closeLoginWebView()
                    webView.reload()
                    Toast.makeText(this@MainActivity, "ورود موفق", Toast.LENGTH_SHORT).show()
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                injectAntiDetection(view)
                CookieManager.getInstance().flush()
            }
        }

        loginWv.webChromeClient = createChromeClient()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(loginHeader, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            addView(loginWv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0, 1f
            ))
        }

        container.addView(layout)
        (rootLayout as ViewGroup).addView(container, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        loginContainer = container
        loginWv.loadUrl("https://chat.z.ai")  // یا صفحه لاگین مستقیم اگر آدرس مشخصی دارد
        updateBackButton()
    }

    private fun closeLoginWebView() {
        loginWebView?.destroy()
        loginWebView = null
        loginContainer?.let {
            (it.parent as? ViewGroup)?.removeView(it)
        }
        loginContainer = null
        CookieManager.getInstance().flush()
        webView.reload()
        updateBackButton()
    }

    private fun setupButtons() {
        btnRefresh.setOnClickListener { webView.reload() }

        btnRefresh.setOnLongClickListener {
            AlertDialog.Builder(this)
                .setTitle("پاک کردن کش")
                .setMessage("کش و کوکی پاک شود؟")
                .setPositiveButton("بله") { _, _ ->
                    webView.clearCache(true)
                    webView.clearHistory()
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    webView.loadUrl("https://chat.z.ai")
                    Toast.makeText(this, "کش پاک شد", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("خیر", null)
                .show()
            true
        }

        btnBack.setOnClickListener {
            when {
                loginContainer != null -> closeLoginWebView()
                webView.canGoBack() -> webView.goBack()
            }
        }

        btnFullscreen.setOnClickListener {
            // دکمه تمام‌صفحه + گزینه باز کردن لاگین جدا
            AlertDialog.Builder(this)
                .setTitle("گزینه‌ها")
                .setItems(arrayOf("حالت تمام‌صفحه", "باز کردن صفحه ورود (جدا)")) { _, which ->
                    when (which) {
                        0 -> toggleFullscreen()
                        1 -> openLoginWebView()
                    }
                }
                .show()
        }
    }

    private fun toggleFullscreen() {
        isFullscreen = !isFullscreen
        header.visibility = if (isFullscreen) View.GONE else View.VISIBLE
        if (isFullscreen) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }

    private fun updateBackButton() {
        btnBack.visibility = if (webView.canGoBack() || loginContainer != null) View.VISIBLE else View.GONE
    }

    override fun onBackPressed() {
        when {
            loginContainer != null -> closeLoginWebView()
            isFullscreen -> toggleFullscreen()
            webView.canGoBack() -> webView.goBack()
            else -> super.onBackPressed()
        }
    }

    override fun onDestroy() {
        closeLoginWebView()
        webView.destroy()
        super.onDestroy()
    }
}
