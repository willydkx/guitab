package io.github.willydkx.guitab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.io.File
import java.nio.file.Files

/** Pruebas con internet de verdad: solo se ejecutan con -Dguitab.red=1 */
class ApiRedTest {
    companion object {
        lateinit var api: Api
        @BeforeClass @JvmStatic fun init() {
            NewPipe.init(Descargador, Localization("es", "ES"), ContentCountry("ES"))
            api = Api(Files.createTempDirectory("guitab").toFile())
        }
    }
    private fun red() = assumeTrue(System.getProperty("guitab.red") == "1")

    @Test fun apple() { red()
        val r = api.buscarApple("let it be beatles")
        println("apple: ${r.length()} -> ${r.getJSONObject(0)}")
        assertTrue(r.length() > 3)
    }

    @Test fun youtube() { red()
        val r = api.buscarYt("stand by me ben e king")
        println("yt: ${r.length()} -> ${r.getJSONObject(0)}")
        assertTrue(r.length() > 3)
        assertEquals(11, r.getJSONObject(0).getString("id").length)
    }

    @Test fun audioPorBusqueda() { red()
        val t = System.currentTimeMillis()
        val a = api.conseguirAudio(mapOf("q" to "The Beatles Let It Be", "dur" to "243"))
        println("audio: ${a.id} '${a.titulo}' ${a.file.name} ${a.file.length() / 1024} KB en ${System.currentTimeMillis() - t} ms")
        assertTrue(a.file.length() > 500_000)
        val cab = a.file.inputStream().use { it.readNBytes(12) }
        println("cabecera: " + String(cab, 4, 4))
        // segunda vez: de la caché
        val t2 = System.currentTimeMillis(); val b = api.conseguirAudio(mapOf("id" to a.id))
        println("caché: ${System.currentTimeMillis() - t2} ms"); assertEquals(a.file, b.file)
    }

    @Test fun enlaces() { red()
        val y = api.conseguirAudio(mapOf("url" to "https://youtu.be/hwZNL7QVJjE?si=abc"))
        println("youtu.be: ${y.id} ${y.titulo}"); assertEquals("hwZNL7QVJjE", y.id)
        val s = api.conseguirAudio(mapOf("url" to "https://open.spotify.com/track/7iN1s7xHE4ifF5povM6A48"))
        println("spotify: ${s.id} '${s.titulo}'"); assertTrue(s.titulo.contains("-"))
    }

    @Test fun partituras() { red()
        val p = Partituras(Files.createTempDirectory("guitab").toFile())
        val r = p.buscar("Los Planetas - Un buen día")
        val v = r.getJSONArray("versiones")
        println("ug: ${v.length()} versiones, tab ${r.optJSONObject("tab")?.optString("url")}")
        assertTrue(v.length() > 1)
        assertTrue("[ch]" in r.getJSONObject("tab").getString("texto"))
        val t = p.texto(v.getJSONObject(v.length() - 1).getString("url"))
        assertTrue(t.getString("texto").isNotEmpty())
        assertEquals(listOf("The Beatles" to "Let It Be", "Let It Be" to "The Beatles"), Partituras.limpiar("The Beatles - Let It Be (Official Video) [Remastered]"))
        assertEquals("a&b\"c'", Partituras.entidades("a&amp;b&quot;c&#39;"))
    }

    @Test fun letra() { red()
        val p = Partituras(Files.createTempDirectory("guitab").toFile())
        val r = p.letra("The Beatles", "Let It Be", "", 243.0)
        val l = r.getJSONArray("lineas")
        println("lrc: ${l.length()} lineas, dur ${r.getDouble("dur")}, primera ${l.getJSONArray(0)}")
        assertTrue(l.length() > 20)
        assertEquals(243.0, r.getDouble("dur"), 8.0)
    }

    @Test fun preview() { red()
        val id = api.buscarYt("stand by me ben e king").getJSONObject(0).getString("id")
        val t = System.currentTimeMillis()
        val p = api.preview(id)
        val t2 = System.currentTimeMillis()
        val otra = api.preview(id) // la segunda sale de memoria
        println("preview: ${p.datos.size} bytes ${p.mime} desde ${p.inicio} s en ${t2 - t} ms; segunda en ${System.currentTimeMillis() - t2} ms")
        assertTrue(p.datos.size > 400_000)
        assertTrue(p.inicio >= 15)
        assertTrue(otra === p)
        // cabecera de un M4A o un WebM de verdad
        val cab = String(p.datos.copyOfRange(4, 8))
        assertTrue(cab == "ftyp" || p.datos[0] == 0x1A.toByte())
    }
}
