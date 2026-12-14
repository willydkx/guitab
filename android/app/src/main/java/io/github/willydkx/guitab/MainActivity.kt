package io.github.willydkx.guitab

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.security.SecureRandom

/**
 * guitab para Android: la misma página que el programa de escritorio dentro de un WebView.
 * Las peticiones a /api/ que hace la página las contesta [Api] aquí mismo, sin servidor.
 */
class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var api: Api
    private lateinit var partituras: Partituras
    private val token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private var elegirArchivo: ValueCallback<Array<Uri>>? = null
    private var pedirMicro: PermissionRequest? = null
    private var paginaLista = false
    private var pendiente: String? = null // JS que hay que ejecutar cuando la página termine de cargar

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!iniciado) {
            NewPipe.init(Descargador, Localization("es", "ES"), ContentCountry("ES"))
            iniciado = true
        }
        api = Api(filesDir)
        partituras = Partituras(filesDir)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) // con la guitarra en las manos no se toca la pantalla
        window.statusBarColor = Color.parseColor(FONDO)
        window.navigationBarColor = Color.parseColor(FONDO)

        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) WebView.setWebContentsDebuggingEnabled(true)
        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor(FONDO))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            overScrollMode = View.OVER_SCROLL_NEVER
            webViewClient = Cliente()
            webChromeClient = object : WebChromeClient() {
                // el afinador pide el micrófono: solo a nuestra página, y con el permiso de Android pedido la primera vez
                override fun onPermissionRequest(r: PermissionRequest) {
                    if (r.origin.host != HOST || PermissionRequest.RESOURCE_AUDIO_CAPTURE !in r.resources) { r.deny(); return }
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        r.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)); return
                    }
                    pedirMicro?.deny()
                    pedirMicro = r
                    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PEDIR_MICRO)
                }
                override fun onPermissionRequestCanceled(r: PermissionRequest) { if (pedirMicro === r) pedirMicro = null }
                override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                    elegirArchivo?.onReceiveValue(null)
                    elegirArchivo = cb
                    val i = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
                        .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*"))
                    return try {
                        startActivityForResult(Intent.createChooser(i, "Elige una canción"), PEDIR_ARCHIVO); true
                    } catch (_: Exception) {
                        elegirArchivo = null; false
                    }
                }
            }
        }
        // Android 15 dibuja la app por debajo de las barras del sistema. La página va dentro de un marco negro (el color de la
        // cabecera) y el marco deja el hueco de la cámara, la barra de navegación y el teclado: así esos huecos se ven negros, no crema.
        val marco = FrameLayout(this).apply { setBackgroundColor(Color.parseColor(FONDO)) }
        marco.addView(web, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        if (Build.VERSION.SDK_INT >= 30) {
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            marco.setOnApplyWindowInsetsListener { v, ins ->
                // la barra de estado está oculta (sus insets son 0); queda el hueco de la cámara
                val b = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                v.setPadding(b.left, b.top, b.right, b.bottom)
                WindowInsets.CONSUMED
            }
        }
        setContentView(marco)
        ocultarBarraDeEstado()
        if (savedInstanceState != null) web.restoreState(savedInstanceState)
        else web.loadUrl("$ORIGEN/index.html?t=$token&app=android")
        recibir(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        recibir(intent)
    }

    /** "Compartir con guitab" desde YouTube o Spotify, o "Abrir con guitab" un archivo de audio. */
    private fun recibir(i: Intent?) {
        i ?: return
        val js = when (i.action) {
            Intent.ACTION_SEND -> {
                val texto = i.getStringExtra(Intent.EXTRA_TEXT)
                val url = texto?.let { Regex("https?://\\S+").find(it)?.value }
                @Suppress("DEPRECATION")
                val flujo = i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                when {
                    url != null -> "window.guitabShare&&guitabShare(${JSONObject.quote(url)})"
                    flujo != null -> archivoLocal(flujo)
                    else -> null
                }
            }
            Intent.ACTION_VIEW -> i.data?.let { archivoLocal(it) }
            else -> null
        } ?: return
        i.action = null // que al girar la pantalla no se vuelva a abrir
        if (paginaLista) web.evaluateJavascript(js, null) else pendiente = js
    }

    /** Copia el archivo compartido a la caché y le dice a la página que lo pida por /api/local. */
    private fun archivoLocal(uri: Uri): String? = try {
        var nombre = "Canción"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { nombre = it }
        }
        val dir = File(cacheDir, "local").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        contentResolver.openInputStream(uri)?.use { inp -> File(dir, "compartida").outputStream().use { inp.copyTo(it) } }
        "window.guitabFile&&guitabFile(${JSONObject.quote(nombre)})"
    } catch (_: Exception) {
        null
    }

    @Deprecated("Activity sin androidx")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == PEDIR_MICRO) {
            val r = pedirMicro; pedirMicro = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) r?.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) else r?.deny()
        } else super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == PEDIR_ARCHIVO) {
            val uri = if (resultCode == RESULT_OK) data?.data else null
            elegirArchivo?.onReceiveValue(uri?.let { arrayOf(it) })
            elegirArchivo = null
        } else super.onActivityResult(requestCode, resultCode, data)
    }

    @Deprecated("Activity sin androidx")
    override fun onBackPressed() {
        // si la página está en una canción, "atrás" vuelve a la portada; si no, se sale
        web.evaluateJavascript("window.guitabBack?guitabBack():false") { r ->
            @Suppress("DEPRECATION")
            if (r != "true") super.onBackPressed()
        }
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    /** Sin la hora ni los avisos arriba mientras se toca; deslizando desde arriba salen un momento (iconos claros sobre negro). */
    private fun ocultarBarraDeEstado() {
        if (Build.VERSION.SDK_INT < 30) return
        window.insetsController?.apply {
            hide(WindowInsets.Type.statusBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        }
    }

    // al volver a la app (después de otra app o de bajar la cortinilla) se vuelve a ocultar
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) ocultarBarraDeEstado()
    }

    private inner class Cliente : WebViewClient() {
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            if (r.url.host == HOST) return false
            try { startActivity(Intent(Intent.ACTION_VIEW, r.url)) } catch (_: Exception) {}
            return true
        }

        override fun onPageFinished(v: WebView, url: String) {
            paginaLista = true
            pendiente?.let { v.evaluateJavascript(it, null) }
            pendiente = null
        }

        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
            if (r.url.host != HOST) return null
            val path = r.url.path ?: "/"
            return when {
                path == "/" || path == "/index.html" -> WebResourceResponse("text/html", "utf-8", assets.open("index.html"))
                path.startsWith("/api/") -> responder(path, r)
                // el modelo de IA de acordes (onnxruntime-web), como en el escritorio
                path.startsWith("/nn/") && Regex("/nn/[\\w.-]+").matches(path) -> try {
                    val f = path.removePrefix("/")
                    val mime = when (f.substringAfterLast('.')) { "js", "mjs" -> "text/javascript"; "wasm" -> "application/wasm"; else -> "application/octet-stream" }
                    WebResourceResponse(mime, null, 200, "OK", mapOf("Access-Control-Allow-Origin" to ORIGEN), assets.open(f))
                } catch (_: IOException) { error(404, "No existe.") }
                else -> error(404, "No existe.")
            }
        }
    }

    private fun responder(path: String, r: WebResourceRequest): WebResourceResponse {
        if (path != "/api/ping" && r.requestHeaders.entries.firstOrNull { it.key.equals("X-Token", true) }?.value != token)
            return error(403, "Abre la canción desde guitab.")
        val q = Api.query(r.url.encodedQuery)
        return try {
            when (path) {
                "/api/ping" -> json(200, JSONObject().put("ok", true))
                "/api/search" -> {
                    val texto = (q["q"] ?: "").trim().take(200)
                    val items = when {
                        texto.isEmpty() -> org.json.JSONArray()
                        q["src"] == "yt" -> api.buscarYt(texto)
                        else -> api.buscarApple(texto)
                    }
                    json(200, JSONObject().put("items", items))
                }
                "/api/preview" -> {
                    val pv = api.preview(q["id"] ?: "")
                    WebResourceResponse(pv.mime, null, 200, "OK", mapOf(
                        "Content-Length" to pv.datos.size.toString(), "X-Start" to String.format(java.util.Locale.ROOT, "%.1f", pv.inicio),
                    ), ByteArrayInputStream(pv.datos))
                }
                "/api/tab" -> json(200, partituras.buscar((q["name"] ?: "").take(300)))
                "/api/tabtxt" -> json(200, partituras.texto(q["url"] ?: ""))
                "/api/lyrics" -> json(200, partituras.letra((q["artist"] ?: "").take(200), (q["title"] ?: "").take(200),
                    (q["name"] ?: "").take(300), q["dur"]?.toDoubleOrNull() ?: 0.0))
                "/api/audio" -> {
                    val a = api.conseguirAudio(q)
                    WebResourceResponse(a.mime, null, 200, "OK", mapOf(
                        "X-Title" to Uri.encode(a.titulo), "X-Id" to a.id,
                        "Content-Length" to a.file.length().toString(),
                    ), a.file.inputStream())
                }
                "/api/local" -> {
                    val f = File(cacheDir, "local/compartida")
                    if (!f.exists()) error(404, "No encuentro ese archivo.")
                    else WebResourceResponse("application/octet-stream", null, 200, "OK",
                        mapOf("Content-Length" to f.length().toString()), f.inputStream())
                }
                else -> error(404, "No existe.")
            }
        } catch (e: Fallo) {
            error(400, e.message ?: "Algo ha fallado.")
        } catch (e: IOException) {
            error(502, "No hay conexión a internet.")
        } catch (e: Exception) {
            android.util.Log.e("guitab", "Error en $path", e)
            error(500, "Algo ha fallado. Prueba otra vez o con otra canción.")
        }
    }

    private fun json(code: Int, o: JSONObject) = WebResourceResponse("application/json", "utf-8", code,
        if (code == 200) "OK" else "Error", emptyMap(), ByteArrayInputStream(o.toString().toByteArray()))

    private fun error(code: Int, msg: String) = json(code, JSONObject().put("error", msg))

    companion object {
        // dominio reservado de Android para contenido de la propia app: nunca sale a internet
        const val HOST = "appassets.androidplatform.net"
        const val ORIGEN = "https://$HOST"
        const val FONDO = "#141311"
        const val PEDIR_ARCHIVO = 7
        const val PEDIR_MICRO = 8
        private var iniciado = false
    }
}
