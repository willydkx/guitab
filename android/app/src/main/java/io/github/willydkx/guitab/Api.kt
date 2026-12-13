package io.github.willydkx.guitab

import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.min

/** Error con un mensaje que se puede enseñar tal cual. */
class Fallo(msg: String) : Exception(msg)

/**
 * Lo mismo que hace server.py en el programa de escritorio: buscar canciones, leer enlaces de
 * Spotify y YouTube y bajar el audio (con caché de las últimas 40 canciones).
 */
class Api(private val dataDir: File) {
    private val audioDir = File(dataDir, "audio").apply { mkdirs() }
    private val titulosFile = File(dataDir, "titulos.json")
    private val lock = Any()

    class Audio(val file: File, val titulo: String, val id: String) {
        val mime get() = if (file.extension == "webm") "audio/webm" else "audio/mp4"
    }

    // ------------------------------------------------------------ búsqueda
    fun buscarApple(q: String): JSONArray {
        val url = "https://itunes.apple.com/search?term=${enc(q)}&entity=song&limit=24&country=ES"
        val (_, txt) = leer(url, UA)
        val out = JSONArray()
        val vistos = HashSet<String>()
        val res = JSONObject(txt).optJSONArray("results") ?: return out
        for (i in 0 until res.length()) {
            val r = res.getJSONObject(i)
            val clave = r.optString("artistName").lowercase() + "\u0000" + r.optString("trackName").lowercase()
            if (!vistos.add(clave)) continue
            out.put(JSONObject().apply {
                put("title", r.optString("trackName"))
                put("artist", r.optString("artistName"))
                put("album", r.optString("collectionName"))
                put("cover", r.optString("artworkUrl100").replace("100x100bb", "200x200bb"))
                put("dur", Math.round(r.optLong("trackTimeMillis") / 1000.0))
                put("preview", r.optString("previewUrl")) // el trozo de 30 s de Apple: con él la portada lleva el botón de escuchar
            })
        }
        return out
    }

    private class Video(val id: String, val title: String, val channel: String, val dur: Long)

    private fun buscarVideos(q: String, n: Int): List<Video> {
        val ex = ServiceList.YouTube.getSearchExtractor(q, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "")
        ex.fetchPage()
        return ex.initialPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { it ->
            val id = idDeYoutubeONull(it.url) ?: return@mapNotNull null
            Video(id, it.name ?: "", it.uploaderName ?: "", maxOf(0, it.duration))
        }.take(n)
    }

    fun buscarYt(q: String): JSONArray {
        val out = JSONArray()
        for (v in buscarVideos(q, 16)) out.put(JSONObject().apply {
            put("id", v.id); put("title", v.title); put("channel", v.channel); put("dur", v.dur)
            put("thumb", "https://i.ytimg.com/vi/${v.id}/mqdefault.jpg")
        })
        return out
    }

    private val malas = listOf("live", "en vivo", "directo", "cover", "karaoke", "remix", "sped up", "slowed", "8d", "instrumental",
        "nightcore", "reverb", "tutorial", "lesson", "reaction", "1 hour", "1 hora", "acoustic", "acústic")

    /** Elige el vídeo de YouTube que más se parece a la canción buscada. */
    private fun mejorVideo(q: String, dur: Double): Video {
        val cand = buscarVideos(q, 8)
        if (cand.isEmpty()) throw Fallo("No he encontrado esa canción en YouTube.")
        val ql = q.lowercase()
        fun nota(c: Video): Double {
            val t = (c.title + " " + c.channel).lowercase()
            var s = 0.0
            if (dur > 0 && c.dur > 0) s -= min(abs(c.dur - dur), 120.0) / 4
            else if (dur > 0) s -= 10
            s -= malas.count { it in t && it !in ql } * 8
            if (c.channel.endsWith(" - Topic")) s += 6
            if ("official audio" in t || "audio oficial" in t || "(audio)" in t) s += 3
            return s
        }
        return cand.maxBy { nota(it) }
    }

    // ------------------------------------------------------------ enlaces
    private fun spotifyABusqueda(url: String): Triple<String, Double, String> {
        val (final, page) = leer(url)
        val m = Regex("/track/([A-Za-z0-9]{10,})").find(final)
            ?: throw Fallo("Ese enlace de Spotify no es de una canción. Abre la canción y copia su enlace (Compartir > Copiar enlace).")
        var titulo = ""
        var artista = ""
        var dur = 0.0
        try { // 1) reproductor incrustado: trae título, artistas y duración en JSON
            val (_, emb) = leer("https://open.spotify.com/embed/track/${m.groupValues[1]}", UA)
            Regex("\"title\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(emb)?.let { titulo = JSONArray("[\"${it.groupValues[1]}\"]").getString(0) }
            Regex("\"artists\":\\[\\{\"name\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(emb)?.let { artista = JSONArray("[\"${it.groupValues[1]}\"]").getString(0) }
            Regex("\"duration\":(\\d+)").find(emb)?.let { dur = it.groupValues[1].toDouble() / 1000 }
        } catch (_: Exception) {
        }
        if (titulo.isEmpty()) { // 2) título de la página: "Canción - Song ... by Artista | Spotify"
            val t = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(page)?.groupValues?.get(1)?.let { htmlUnescape(it).trim() } ?: ""
            Regex("(.*?) - (?:song|single).*? by (.*?) \\| Spotify", RegexOption.IGNORE_CASE).find(t)?.let {
                titulo = it.groupValues[1]; artista = it.groupValues[2]
            }
        }
        if (titulo.isEmpty()) throw Fallo("No he podido leer el título de esa canción de Spotify.")
        val nombre = if (artista.isNotEmpty()) "$artista - $titulo" else titulo
        return Triple("$artista $titulo".trim(), dur, nombre)
    }

    private fun idDeYoutubeONull(url: String?): String? {
        if (url == null) return null
        val u = try { URI(url) } catch (_: Exception) { return null }
        val host = (u.host ?: "").lowercase()
        val vid = if (host == "youtu.be") {
            (u.path ?: "").trim('/').split('/').firstOrNull() ?: ""
        } else {
            val v = query(u.rawQuery)["v"] ?: ""
            v.ifEmpty { Regex("^/(?:shorts|embed|live)/([\\w-]{11})").find(u.path ?: "")?.groupValues?.get(1) ?: "" }
        }
        return vid.takeIf { Regex("[\\w-]{11}").matches(it) }
    }

    // ------------------------------------------------------------ audio
    fun conseguirAudio(p: Map<String, String>): Audio {
        var nombre: String? = null
        val vid: String = when {
            !p["url"].isNullOrEmpty() -> {
                val url = p["url"]!!
                val host = (try { URI(url).host } catch (_: Exception) { null } ?: "").lowercase()
                when (host) {
                    in SP_HOSTS -> {
                        val (q, dur, n) = spotifyABusqueda(url)
                        nombre = n
                        mejorVideo(q, dur).id
                    }
                    in YT_HOSTS -> idDeYoutubeONull(url) ?: throw Fallo("No reconozco ese enlace de YouTube.")
                    else -> throw Fallo("Solo acepto enlaces de YouTube o de Spotify.")
                }
            }
            !p["q"].isNullOrEmpty() -> mejorVideo(p["q"]!!, p["dur"]?.toDoubleOrNull() ?: 0.0).id
            !p["id"].isNullOrEmpty() -> p["id"]!!.also { if (!Regex("[\\w-]{11}").matches(it)) throw Fallo("Canción no válida.") }
            else -> throw Fallo("Falta la canción.")
        }

        var f = enCache(vid)
        var titulos = titulos()
        if (f == null) {
            val info = try {
                StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$vid")
            } catch (e: PrivateContentException) {
                throw Fallo("Ese vídeo es privado.")
            } catch (e: AgeRestrictedContentException) {
                throw Fallo("YouTube pide iniciar sesión para ese vídeo (restricción de edad).")
            } catch (e: ContentNotAvailableException) {
                throw Fallo("Ese vídeo no está disponible.")
            }
            if (info.duration > MAX_SECONDS) throw Fallo("La canción dura más de 20 minutos.")
            val s = elegirAudio(info.audioStreams) ?: throw Fallo("YouTube no ha dejado bajar ese vídeo. Prueba con otro.")
            val ext = if (s.format == MediaFormat.WEBMA || s.format == MediaFormat.WEBMA_OPUS) "webm" else "m4a"
            f = File(audioDir, "$vid.$ext")
            bajar(s.content, f)
            synchronized(lock) {
                titulos = titulos()
                titulos.put(vid, nombre ?: info.name ?: "Canción")
                titulosFile.writeText(titulos.toString())
            }
            limpiarCache()
        } else {
            f.setLastModified(System.currentTimeMillis())
        }
        return Audio(f, nombre ?: titulos.optString(vid, "Canción"), vid)
    }

    /** M4A primero (lo abre cualquier Android), y de calidad media: para sacar acordes sobra y baja antes. */
    private fun elegirAudio(ss: List<AudioStream>): AudioStream? {
        val ok = ss.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
        val m4a = ok.filter { it.format == MediaFormat.M4A }
        val pool = m4a.ifEmpty { ok }
        return pool.filter { it.averageBitrate in 1..160 }.maxByOrNull { it.averageBitrate }
            ?: pool.minByOrNull { if (it.averageBitrate > 0) it.averageBitrate else Int.MAX_VALUE }
    }

    /** Baja por trozos: YouTube frena las descargas de una sola petición. */
    private fun bajar(url: String, destino: File) {
        val tmp = File(destino.path + ".part")
        val trozo = 4L * 1024 * 1024
        var pos = 0L
        var total = -1L
        tmp.outputStream().use { out ->
            while (total < 0 || pos < total) {
                val c = abrir(url, UA, cabeceras = mapOf("Range" to "bytes=$pos-${pos + trozo - 1}"))
                try {
                    val code = c.responseCode
                    if (code != 206 && code != 200) throw Fallo("YouTube no ha dejado bajar ese vídeo. Prueba con otro.")
                    if (total < 0) {
                        total = c.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull()
                            ?: c.contentLengthLong.takeIf { code == 200 } ?: -1L
                    }
                    val n = c.inputStream.use { it.copyTo(out) }
                    pos += n
                    if (code == 200 || n == 0L) break
                    if (pos > 80L * 1024 * 1024) throw Fallo("La canción es demasiado grande.")
                } finally {
                    c.disconnect()
                }
            }
        }
        if (tmp.length() == 0L) { tmp.delete(); throw Fallo("No se ha podido bajar el audio.") }
        tmp.renameTo(destino)
    }

    // ------------------------------------------------------------ preview
    /** Trozo de audio para escuchar 30 s sin abrir la canción. [inicio] = segundo donde empieza a sonar (-1: lo calcula la página). */
    class Preview(val datos: ByteArray, val mime: String, val inicio: Double)

    // las últimas 12 en memoria por si se vuelven a pulsar (como server.py)
    private val previews = object : LinkedHashMap<String, Preview>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Preview>?) = size > 12
    }
    private val previewsEnCurso = HashMap<String, Any>()

    fun preview(vid: String): Preview {
        if (!Regex("[\\w-]{11}").matches(vid)) throw Fallo("Ese vídeo no es válido.")
        // ya bajada (setlist o abierta antes): sale del archivo, sin preguntar a YouTube
        enCache(vid)?.takeIf { it.length() < 25L * 1024 * 1024 }?.let {
            return Preview(it.readBytes(), if (it.extension == "webm") "audio/webm" else "audio/mp4", -1.0)
        }
        synchronized(previews) { previews[vid]?.let { return it } }
        val cerrojo = synchronized(previewsEnCurso) { previewsEnCurso.getOrPut(vid) { Any() } }
        try {
            synchronized(cerrojo) {
                synchronized(previews) { previews[vid]?.let { return it } }
                return previewBajar(vid).also { synchronized(previews) { previews[vid] = it } }
            }
        } finally {
            synchronized(previewsEnCurso) { previewsEnCurso.remove(vid) }
        }
    }

    /** Solo el principio del audio que hace falta para sonar 30 s desde un tercio de la canción (unos 2 MB). */
    private fun previewBajar(vid: String): Preview {
        val info = try {
            StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$vid")
        } catch (e: Exception) {
            // YouTube a veces pide "confirmar que no eres un bot" en una petición suelta; la siguiente suele pasar
            StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$vid")
        }
        val s = elegirAudio(info.audioStreams) ?: throw Fallo("YouTube no ha dejado escuchar ese vídeo.")
        val dur = info.duration.toDouble()
        val inicio = if (dur > 60) (dur * 0.3).coerceIn(15.0, 75.0) else 0.0
        val kbps = (if (s.averageBitrate > 0) s.averageBitrate else 160).toDouble()
        val hasta = min(((inicio + 36) * kbps * 125).toLong() + 300_000, 6_000_000L)
        val c = abrir(s.content, UA, cabeceras = mapOf("Range" to "bytes=0-$hasta"))
        try {
            if (c.responseCode != 206 && c.responseCode != 200) throw Fallo("YouTube no ha dejado escuchar ese vídeo.")
            val datos = c.inputStream.use { inp ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                while (out.size() <= hasta) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                out.toByteArray()
            }
            val mime = if (s.format == MediaFormat.WEBMA || s.format == MediaFormat.WEBMA_OPUS) "audio/webm" else "audio/mp4"
            return Preview(datos, mime, inicio)
        } finally {
            c.disconnect()
        }
    }

    private fun titulos(): JSONObject = try { JSONObject(titulosFile.readText()) } catch (_: Exception) { JSONObject() }

    private fun enCache(vid: String): File? =
        audioDir.listFiles()?.firstOrNull { it.name.startsWith("$vid.") && !it.name.endsWith(".part") }

    private fun limpiarCache() {
        audioDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(CACHE_FILES)?.forEach { it.delete() }
    }

    companion object {
        val YT_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be")
        val SP_HOSTS = setOf("open.spotify.com", "spotify.link")
        const val MAX_SECONDS = 20 * 60
        const val CACHE_FILES = 40

        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

        fun query(raw: String?): Map<String, String> = (raw ?: "").split('&').filter { '=' in it }.associate {
            URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }

        fun htmlUnescape(s: String): String = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&#x27;", "'").replace("&lt;", "<").replace("&gt;", ">")
    }
}
