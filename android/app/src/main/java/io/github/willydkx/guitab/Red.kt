package io.github.willydkx.guitab

import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

/** Abre una conexión siguiendo redirecciones (también de https a http y entre dominios, como spotify.link). */
fun abrir(url: String, ua: String = UA, metodo: String = "GET", cabeceras: Map<String, String> = emptyMap()): HttpURLConnection {
    var actual = url
    repeat(6) {
        val c = URL(actual).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.requestMethod = metodo
        c.setRequestProperty("User-Agent", ua)
        c.setRequestProperty("Accept-Language", "en")
        cabeceras.forEach { (k, v) -> c.setRequestProperty(k, v) }
        val code = c.responseCode
        if (code in 300..399) {
            val loc = c.getHeaderField("Location") ?: return c
            actual = URL(URL(actual), loc).toString()
            c.disconnect()
        } else return c
    }
    throw Fallo("Demasiadas redirecciones.")
}

/** Devuelve (dirección final, texto). Spotify solo da los datos a clientes sencillos, de ahí el UA "curl". */
fun leer(url: String, ua: String = "curl/8"): Pair<String, String> {
    val c = abrir(url, ua)
    try {
        val txt = (if (c.responseCode >= 400) c.errorStream else c.inputStream)?.use { it.readBytes() } ?: ByteArray(0)
        return c.url.toString() to String(txt, Charsets.UTF_8)
    } finally {
        c.disconnect()
    }
}

/** Lo que NewPipeExtractor usa para hablar con YouTube. */
object Descargador : Downloader() {
    override fun execute(request: Request): Response {
        val c = URL(request.url()).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.requestMethod = request.httpMethod()
        c.setRequestProperty("User-Agent", UA)
        for ((k, vs) in request.headers()) {
            c.setRequestProperty(k, null)
            vs.forEach { c.addRequestProperty(k, it) }
        }
        val datos = request.dataToSend()
        if (datos != null) {
            c.doOutput = true
            c.outputStream.use { it.write(datos) }
        }
        val code = c.responseCode
        val cuerpo = (if (code >= 400) c.errorStream else c.inputStream)?.use { leerTodo(it) } ?: ""
        val cabs = c.headerFields.filterKeys { it != null }
        val r = Response(code, c.responseMessage ?: "", cabs, cuerpo, c.url.toString())
        c.disconnect()
        return r
    }

    private fun leerTodo(s: InputStream): String {
        val b = ByteArrayOutputStream()
        s.copyTo(b)
        return b.toString("UTF-8")
    }
}
