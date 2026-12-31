package com.magdytawfik.ghiras

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * غِراس الجنة: the whole site is bundled under assets/www and served from a virtual
 * https origin so that localStorage, geolocation and the site's own scripts behave
 * exactly as they do on the web, with no network needed for any screen.
 */
class MainActivity : ComponentActivity() {

    companion object {
        const val HOST = "appassets.androidplatform.net"
        const val START_URL = "https://$HOST/assets/www/index.html"

        /** Network/asset failures seen by the WebView (read by the instrumentation test). */
        @JvmStatic
        val requestErrors = mutableListOf<String>()

        /** Console errors / uncaught JS errors reported by the page. */
        @JvmStatic
        val jsErrors = mutableListOf<String>()

        /** True once the bundled app has finished loading its data. */
        @JvmStatic
        var appReady = false
    }

    private lateinit var web: WebView
    private lateinit var splash: FrameLayout
    private lateinit var bar: ProgressBar
    private val main = Handler(Looper.getMainLooper())
    private val startedAt = System.currentTimeMillis()

    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingGeoOrigin: String? = null

    private val geoPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val cb = pendingGeoCallback
            val origin = pendingGeoOrigin
            pendingGeoCallback = null
            pendingGeoOrigin = null
            if (cb != null && origin != null) cb.invoke(origin, granted, false)
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestErrors.clear()
        jsErrors.clear()
        appReady = false

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.parseColor("#173F32")
        window.navigationBarColor = Color.parseColor("#F6F1E7")
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = true
        }

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.parseColor("#F6F1E7"))

        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#F6F1E7"))
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        root.addView(web, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            visibility = ProgressBar.VISIBLE
            val lp = FrameLayout.LayoutParams(MATCH_PARENT, dp(3))
            lp.gravity = Gravity.TOP
            layoutParams = lp
        }
        root.addView(bar, bar.layoutParams)

        splash = buildSplash()
        root.addView(splash, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        configureWebView()
        web.loadUrl(START_URL)

        onBackPressedDispatcher.addCallback(this) { goBack() }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun buildSplash(): FrameLayout {
        val frame = FrameLayout(this)
        frame.setBackgroundColor(Color.parseColor("#F6F1E7"))
        val logo = ImageView(this)
        logo.setImageResource(R.mipmap.ic_launcher)
        logo.alpha = 0.95f
        val size = dp(112)
        val lp = FrameLayout.LayoutParams(size, size)
        lp.gravity = Gravity.CENTER
        frame.addView(logo, lp)
        return frame
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        val assetLoader = WebViewAssetLoader.Builder()
            .setDomain(HOST)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            textZoom = 100
            useWideViewPort = true
            loadWithOverviewMode = false
            builtInZoomControls = false
            displayZoomControls = false
            setGeolocationEnabled(true)
            userAgentString = "$userAgentString GhirasApp/1.0"
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(
                web,
                """
                (function(){
                  // The bundled app needs no service worker: every asset is already on disk.
                  // A no-op stub keeps the site's own registration call harmless.
                  try{
                    var swStub={
                      register:function(){return Promise.resolve({scope:'/'})},
                      getRegistration:function(){return Promise.resolve(undefined)},
                      getRegistrations:function(){return Promise.resolve([])},
                      ready:new Promise(function(){}),
                      controller:null,
                      addEventListener:function(){},
                      removeEventListener:function(){}
                    };
                    Object.defineProperty(Navigator.prototype,'serviceWorker',{configurable:true,get:function(){return swStub}});
                  }catch(e){}
                  window.__ghirasErrors=[];
                  window.addEventListener('error',function(ev){
                    try{ window.__ghirasErrors.push('error: '+(ev.message||'')+' @'+(ev.filename||'')+':'+(ev.lineno||0)); }catch(e){}
                  });
                  window.addEventListener('unhandledrejection',function(ev){
                    try{ window.__ghirasErrors.push('rejection: '+String(ev.reason)); }catch(e){}
                  });
                  var ce=console.error;
                  console.error=function(){
                    try{ window.__ghirasErrors.push('console.error: '+Array.prototype.join.call(arguments,' ')); }catch(e){}
                    return ce.apply(console,arguments);
                  };
                })();
                """.trimIndent(),
                setOf("*")
            )
        }

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                // The bundled app has nothing to cache: hand back an inert service worker
                // so the site's own registration succeeds instead of failing.
                if (request.url.path?.endsWith("/sw.js") == true) {
                    val body = "self.addEventListener('install',function(e){self.skipWaiting()});" +
                        "self.addEventListener('activate',function(e){e.waitUntil(self.clients.claim())});"
                    return WebResourceResponse(
                        "application/javascript",
                        "UTF-8",
                        java.io.ByteArrayInputStream(body.toByteArray(Charsets.UTF_8))
                    )
                }
                return assetLoader.shouldInterceptRequest(request.url)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val url = request.url
                if (url.host == HOST) return false
                if (url.scheme == "http" || url.scheme == "https") {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, url))
                    } catch (_: Exception) {
                    }
                    return true
                }
                return false
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    requestErrors.add("${request.url} :: ${error.errorCode} ${error.description}")
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript(BACK_SHIM, null)
                watchForReady()
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (newProgress >= 100) bar.visibility = ProgressBar.GONE
            }

            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    jsErrors.add("${message.message()} @${message.sourceId()}:${message.lineNumber()}")
                }
                return true
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                val granted = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    callback.invoke(origin, true, true)
                } else {
                    pendingGeoCallback = callback
                    pendingGeoOrigin = origin
                    geoPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                }
            }
        }
    }

    private fun watchForReady() {
        var tries = 0
        val poll = object : Runnable {
            override fun run() {
                web.evaluateJavascript(
                    "(function(){try{return (typeof window.QD!=='undefined' && typeof window.switchView==='function') ? 'ready':'waiting'}catch(e){return 'waiting'}})()"
                ) { result ->
                    tries++
                    if (result != null && result.contains("ready")) {
                        appReady = true
                        android.util.Log.i(
                            "GhirasApp",
                            "app ready in ${System.currentTimeMillis() - startedAt} ms"
                        )
                        reveal()
                    } else if (tries < 60) {
                        main.postDelayed(this, 250)
                    } else {
                        reveal()
                    }
                }
            }
        }
        main.postDelayed(poll, 200)
    }

    private fun reveal() {
        bar.visibility = ProgressBar.GONE
        splash.animate().alpha(0f).setDuration(220).withEndAction {
            splash.visibility = FrameLayout.GONE
        }.start()
    }

    private fun goBack() {
        if (web.canGoBack()) {
            web.goBack()
            return
        }
        web.evaluateJavascript(
            "(function(){try{return (window.__ghirasBack && window.__ghirasBack())?'back':'exit'}catch(e){return 'exit'}})()"
        ) { result ->
            if (result == null || !result.contains("back")) finish()
        }
    }

    /** Runs JS and returns the JSON-encoded result; used by the instrumentation test. */
    fun evalJs(script: String, onResult: ((String?) -> Unit)? = null) {
        web.evaluateJavascript(script) { value -> onResult?.invoke(value) }
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onPause() {
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    private val BACK_SHIM = """
        (function(){
          if (window.__ghirasShim) return 'ok';
          window.__ghirasShim = true;
          var stack = [];
          var inner = window.switchView;
          if (typeof inner === 'function') {
            window.switchView = function(v){
              if (!stack.length || stack[stack.length-1] !== v) stack.push(v);
              return inner.apply(this, arguments);
            };
          }
          window.__ghirasBack = function(){
            var cur = document.querySelector('.view.active');
            var curId = cur ? cur.id : 'home';
            if (stack.length) stack.pop();
            var target = stack.length ? stack[stack.length-1] : 'home';
            if (curId === 'home' && !stack.length) return false;
            if (typeof inner === 'function') inner(target);
            return true;
          };
          return 'ok';
        })();
    """.trimIndent()
}
