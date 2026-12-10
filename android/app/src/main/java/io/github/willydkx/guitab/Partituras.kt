package io.github.willydkx.guitab

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer

/**
 * Lo mismo que buscar_partitura y texto_partitura de server.py: las versiones de la canción en
 * Ultimate Guitar (acordes, tablatura, bajo, ukelele) y el texto de cada una.
 */
class Partituras(dataDir: File) {
    private val cacheFile = File(dataDir, "partituras.json")
    private val lock = Any()
    private val textos = object : LinkedHashMap<String, JSONObject>() {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, JSONObject>) = size > 60
    }

    /** Devuelve {tab, versiones}: la de acordes con más votos (o null) y todas las versiones. */
    fun buscar(nombre: String): JSONObject {
        val clave = norm(nombre)
        if (clave.isEmpty()) return JSONObject().put("tab", JSONObject.NULL).put("versiones", JSONArray())
        val hit = cache().optJSONObject(clave)
        if (hit != null && hit.has("versiones") &&
            (!hit.isNull("tab") || System.currentTimeMillis() / 1000.0 - hit.optDouble("t", 0.0) < 7 * 86400)
        ) return JSONObject().put("tab", hit.opt("tab") ?: JSONObject.NULL).put("versiones", hit.getJSONArray("versiones"))

        var todas = emptyList<JSONObject>()
        for ((artista, titulo) in limpiar(nombre)) {
            todas = ugBuscar(artista, titulo)
            if (todas.isNotEmpty()) break
        }
        todas = todas.sortedByDescending { it.optDouble("votes", 0.0) * it.optDouble("rating", 0.0) }
        val versiones = JSONArray().apply { todas.take(80).forEach { put(version(it)) } }
        var tab: Any = JSONObject.NULL
        todas.firstOrNull { it.optString("type") == "Chords" }?.let { r ->
            val t = texto(r.getString("tab_url"))
            if ("[ch]" in t.optString("texto")) tab = version(r).apply {
                put("fuente", "Ultimate Guitar")
                t.keys().forEach { k -> put(k, t.get(k)) }
            }
        }
        synchronized(lock) {
            val c = cache()
            c.put(clave, JSONObject().put("t", System.currentTimeMillis() / 1000.0).put("tab", tab).put("versiones", versiones))
            cacheFile.writeText(c.toString())
        }
        return JSONObject().put("tab", tab).put("versiones", versiones)
    }

    /** El texto de una versión concreta (solo direcciones de partituras de Ultimate Guitar). */
    fun texto(url: String): JSONObject {
        if (!Regex("^https://tabs\\.ultimate-guitar\\.com/tab/[\\w\\-/]+$").matches(url)) throw Fallo("Esa dirección no es de una partitura.")
        synchronized(textos) { textos[url]?.let { return it } }
        val d = datos(url).optJSONObject("tab_view") ?: JSONObject()
        val meta = d.optJSONObject("meta") ?: JSONObject()
        val capo = meta.opt("capo")
        val afin = meta.optJSONObject("tuning")?.optString("value") ?: ""
        val o = JSONObject()
            .put("texto", (d.optJSONObject("wiki_tab")?.optString("content") ?: "").take(80000))
            .put("cejilla", if (capo is Int) capo else 0)
            .put("afinacion", if (afin in setOf("", "E A D G B E", "E A D G")) "" else afin)
            .put("tono", meta.optString("tonality", ""))
        synchronized(textos) { textos[url] = o }
        return o
    }

    private val letras = object : LinkedHashMap<String, JSONObject>() {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, JSONObject>) = size > 60
    }

    /** La letra con el segundo de cada línea, de lrclib.net (como letra() de server.py): {lineas: [[s, texto]...], dur}. */
    fun letra(artista: String, titulo: String, nombre: String, dur: Double): JSONObject {
        val pares = ArrayList<Pair<String, String>>()
        if (titulo.isNotEmpty()) pares.add(artista to titulo)
        limpiar(nombre).forEach { if (it !in pares) pares.add(it) }
        val clave = "${pares.firstOrNull()}|${Math.round(dur)}"
        synchronized(letras) { letras[clave]?.let { return it } }
        var mejor: JSONObject? = null
        for ((a, t) in pares.take(3)) {
            var url = "https://lrclib.net/api/search?track_name=${Api.enc(t)}"
            if (a.isNotEmpty()) url += "&artist_name=${Api.enc(a)}"
            val (_, txt) = leer(url, LRC_UA)
            val arr = try { JSONArray(txt) } catch (_: Exception) { JSONArray() }
            val cand = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                .filter { it.optString("syncedLyrics").isNotEmpty() && !it.optBoolean("instrumental") }
                .filter { dur <= 0 || Math.abs(it.optDouble("duration", 0.0) - dur) <= 8 }
            if (cand.isNotEmpty()) { mejor = cand.minBy { Math.abs(it.optDouble("duration", 0.0) - dur) }; break }
        }
        val lineas = JSONArray()
        mejor?.optString("syncedLyrics")?.lines()?.forEach { l ->
            Regex("""^\[(\d+):(\d+(?:\.\d+)?)\]\s*(.*)$""").find(l)?.let { m ->
                val t = m.groupValues[1].toInt() * 60 + m.groupValues[2].toDouble()
                lineas.put(JSONArray().put(Math.round(t * 100) / 100.0).put(m.groupValues[3].trim().take(200)))
            }
        }
        val o = JSONObject().put("lineas", lineas).put("dur", mejor?.optDouble("duration", 0.0) ?: 0)
        synchronized(letras) { letras[clave] = o }
        return o
    }

    private fun cache(): JSONObject = synchronized(lock) { try { JSONObject(cacheFile.readText()) } catch (_: Exception) { JSONObject() } }

    private fun datos(url: String): JSONObject {
        val c = abrir(url, UA)
        val page = try {
            if (c.responseCode == 404) return JSONObject() // su buscador contesta 404 cuando no encuentra nada
            if (c.responseCode >= 400) throw Fallo("Ultimate Guitar no ha contestado bien.")
            c.inputStream.use { String(it.readBytes(), Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
        val m = Regex("class=\"js-store\" data-content=\"([^\"]+)\"").find(page) ?: throw Fallo("Ultimate Guitar no ha contestado bien.")
        return JSONObject(entidades(m.groupValues[1])).getJSONObject("store").getJSONObject("page").getJSONObject("data")
    }

    private fun ugBuscar(artista: String, titulo: String): List<JSONObject> {
        val q = "$artista $titulo".trim()
        val d = datos("https://www.ultimate-guitar.com/search.php?search_type=title&value=${Api.enc(q)}")
        val nt = norm(titulo)
        val na = norm(artista)
        val res = d.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<JSONObject>()
        for (i in 0 until res.length()) {
            val r = res.optJSONObject(i) ?: continue
            if (r.optString("type") !in TIPOS || !r.optString("tab_url").startsWith("https://tabs.ultimate-guitar.com/")) continue
            val st = norm(r.optString("song_name"))
            val sa = norm(r.optString("artist_name"))
            if (!(st == nt || (nt.length >= 4 && (st.startsWith(nt) || nt.startsWith(st))) || (na.isEmpty() && st.length >= 4 && st in nt))) continue
            if (na.isNotEmpty() && !(sa == na || sa in na || na in sa)) continue
            if (na.isEmpty() && norm(q).length > nt.length && sa !in norm(q)) continue
            out.add(r)
        }
        return out
    }

    private fun version(r: JSONObject) = JSONObject()
        .put("url", r.getString("tab_url"))
        .put("tipo", TIPOS[r.optString("type")])
        .put("parte", r.optString("part", "").trim().lowercase())
        .put("votos", r.optInt("votes", 0))
        .put("nota", Math.round(r.optDouble("rating", 0.0) * 10) / 10.0)
        .put("cancion", r.optString("song_name", ""))
        .put("artista", r.optString("artist_name", ""))

    companion object {
        // lo que es texto (Guitar Pro, Power y los vídeos solo se ven con su reproductor)
        const val LRC_UA = "guitab (https://github.com/willydkx/guitab)" // LRCLIB pide que cada programa diga quién es
        val TIPOS = mapOf("Chords" to "acordes", "Tabs" to "tab", "Bass Tabs" to "bajo", "Ukulele Chords" to "ukelele")
        private val RUIDO = Regex("\\s*[(\\[][^)\\]]*[)\\]]")
        private val COLA = Regex("\\s+-\\s+(remaster(ed)?|live|en vivo|ac[uú]stic|single|radio edit|version|versi[oó]n).*$", RegexOption.IGNORE_CASE)
        private val FEAT = Regex("\\s+(feat\\.?|ft\\.?|featuring|con)\\s+.*$", RegexOption.IGNORE_CASE)

        fun norm(t: String?): String = Normalizer.normalize(t ?: "", Normalizer.Form.NFKD)
            .replace(Regex("[^\\p{ASCII}]"), "").lowercase().replace(Regex("[^a-z0-9]+"), "")

        /** "The Beatles - Let It Be (Official Video)" -> [(The Beatles, Let It Be), (Let It Be, The Beatles)] */
        fun limpiar(nombre: String): List<Pair<String, String>> {
            var t = RUIDO.replace(nombre, "").replace("_", " ").trim()
            t = t.replace(Regex("\\s+-\\s+Topic$"), "")
            val p0 = t.split(Regex("\\s+[-–|]\\s+")).filter { it.isNotBlank() }.map { FEAT.replace(COLA.replace(it, ""), "").trim() }
            val p = p0.filterIndexed { i, x -> x.isNotEmpty() && (i == 0 || norm(x) != norm(p0[i - 1])) }
            return when {
                p.size >= 2 -> listOf(p[0] to p[1], p[1] to p[0]) // a veces es "Canción - Artista"
                p.isNotEmpty() -> listOf("" to p[0])
                else -> emptyList()
            }
        }

        /** Todas las entidades HTML que usa el atributo data-content. */
        fun entidades(s: String): String = Regex("&(#x[0-9a-fA-F]+|#\\d+|quot|amp|lt|gt|apos|#39);").replace(s) {
            when (val e = it.groupValues[1]) {
                "quot" -> "\""; "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "apos", "#39" -> "'"
                else -> String(Character.toChars(if (e.startsWith("#x")) e.substring(2).toInt(16) else e.substring(1).toInt()))
            }
        }
    }
}
