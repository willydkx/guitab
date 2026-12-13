"""Motor local de guitab: sirve la interfaz, busca canciones y baja su audio.

Solo escucha en 127.0.0.1 y cada petición lleva una clave que solo conoce la ventana de
la app. Spotify no deja bajar su audio: se lee el título y el artista del enlace y se busca
la misma canción en YouTube. El buscador de "Canciones" usa el catálogo público de Apple.
"""
import html
import json
import os
import re
import secrets
import shutil
import sys
import threading
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer

PORT = 8770
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
YT_HOSTS = {"youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be"}
SP_HOSTS = {"open.spotify.com", "spotify.link"}
MAX_SECONDS = 20 * 60
CACHE_FILES = 40
TOKEN = secrets.token_urlsafe(16)
WEB_DIR = getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__)))
DATA_DIR = os.path.join(os.environ.get("LOCALAPPDATA", os.path.expanduser("~")), "Acordes")
AUDIO_DIR = os.path.join(DATA_DIR, "audio")
os.makedirs(AUDIO_DIR, exist_ok=True)


# Copia de cada canción bajada, con su título, en Música/guitab (la caché de arriba solo guarda las 40 últimas)
def _carpeta_musica():
    try:
        import ctypes
        from ctypes import wintypes
        buf = ctypes.create_unicode_buffer(wintypes.MAX_PATH)
        ctypes.windll.shell32.SHGetFolderPathW(None, 13, None, 0, buf)  # 13 = Música
        if buf.value:
            return os.path.join(buf.value, "guitab")
    except Exception:  # noqa: BLE001
        pass
    return os.path.join(os.path.expanduser("~"), "Music", "guitab")


MUSIC_DIR = _carpeta_musica()


def guardar_en_musica(ruta, titulo):
    """Deja una copia de la canción en la carpeta Música/guitab con su título como nombre (si no está ya)."""
    try:
        nombre = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "", titulo or "").strip().rstrip(". ")[:120] or "Canción"
        dest = os.path.join(MUSIC_DIR, nombre + os.path.splitext(ruta)[1])
        if not os.path.exists(dest):
            os.makedirs(MUSIC_DIR, exist_ok=True)
            shutil.copy2(ruta, dest)
    except OSError:
        pass


def _cargar_yt_dlp():
    """Usa el yt-dlp instalado con pip si existe (se actualiza sin rehacer el .exe)."""
    import importlib.util
    base = os.path.join(os.environ.get("APPDATA", ""), "Python")
    for d in sorted(os.listdir(base), reverse=True) if os.path.isdir(base) else []:
        init = os.path.join(base, d, "site-packages", "yt_dlp", "__init__.py")
        if os.path.isfile(init) and getattr(sys, "frozen", False):
            try:
                spec = importlib.util.spec_from_file_location("yt_dlp", init, submodule_search_locations=[os.path.dirname(init)])
                mod = importlib.util.module_from_spec(spec)
                sys.modules["yt_dlp"] = mod
                spec.loader.exec_module(mod)
                return mod
            except Exception:  # noqa: BLE001
                for k in [k for k in sys.modules if k == "yt_dlp" or k.startswith("yt_dlp.")]:
                    del sys.modules[k]
    import yt_dlp
    return yt_dlp


yt_dlp = _cargar_yt_dlp()


class Fallo(Exception):
    pass


def leer(url, ua="curl/8"):
    # Spotify solo da los datos de la canción a clientes sencillos; a un navegador le da la web vacía
    req = urllib.request.Request(url, headers={"User-Agent": ua, "Accept-Language": "en"})
    with urllib.request.urlopen(req, timeout=15) as r:
        return r.geturl(), r.read().decode("utf-8", "replace")


# ---------------------------------------------------------------- búsqueda
def buscar_apple(q):
    url = "https://itunes.apple.com/search?" + urllib.parse.urlencode({"term": q, "entity": "song", "limit": 24, "country": "ES"})
    _, txt = leer(url, UA)
    out, vistos = [], set()
    for r in json.loads(txt).get("results", []):
        clave = (r.get("artistName", "").lower(), r.get("trackName", "").lower())
        if clave in vistos:
            continue
        vistos.add(clave)
        out.append({
            "title": r.get("trackName", ""),
            "artist": r.get("artistName", ""),
            "album": r.get("collectionName", ""),
            "cover": (r.get("artworkUrl100") or "").replace("100x100bb", "200x200bb"),
            "dur": round((r.get("trackTimeMillis") or 0) / 1000),
            "preview": r.get("previewUrl") or "",
        })
    return out


# ---------------------------------------------------------------- preview de un vídeo de YouTube
# Solo se baja el trozo del principio del audio que hace falta para sonar 30 s desde un tercio de la canción
# (unos 2 MB, en 1-2 s), no la canción entera. Se guardan las últimas en memoria por si se vuelven a pulsar.
_previews = {}
_previews_lock = threading.Lock()
_previews_en_curso = {}


def preview_yt(vid):
    if not re.fullmatch(r"[A-Za-z0-9_-]{11}", vid or ""):
        raise Fallo("Ese vídeo no es válido.")
    # ya bajada (setlist o abierta antes): sale del archivo, sin preguntar a YouTube; inicio -1 = que lo calcule la página
    ruta = _en_cache(vid)
    if ruta and os.path.getsize(ruta) < 25 * 1024 * 1024:
        with open(ruta, "rb") as f:
            return (f.read(), "audio/mp4" if ruta.endswith(".m4a") else "audio/webm", -1)
    with _previews_lock:
        if vid in _previews:
            return _previews[vid]
        cerrojo = _previews_en_curso.setdefault(vid, threading.Lock())
    with cerrojo:
        with _previews_lock:
            if vid in _previews:
                return _previews[vid]
        try:
            return _preview_yt_bajar(vid)
        finally:
            with _previews_lock:
                _previews_en_curso.pop(vid, None)


def _preview_yt_bajar(vid):
    # sin la lista HLS ni subtítulos (la preview no los usa): ~1 s en lugar de ~1,4 s
    opts = {"quiet": True, "no_warnings": True, "skip_download": True, "format": "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio",
            "extractor_args": {"youtube": {"skip": ["hls", "subs", "translated_subs"]}}}
    for intento in (0, 1):
        try:
            with yt_dlp.YoutubeDL(opts) as ydl:
                info = ydl.extract_info(f"https://www.youtube.com/watch?v={vid}", download=False)
            break
        except yt_dlp.utils.DownloadError:
            # YouTube a veces pide "confirmar que no eres un bot" en una petición suelta; la siguiente suele pasar
            if intento:
                raise
    dur = float(info.get("duration") or 0)
    inicio = min(max(dur * 0.3, 15), 75) if dur > 60 else 0
    kbps = float(info.get("abr") or info.get("tbr") or 160)
    hasta = int((inicio + 36) * kbps * 125) + 300_000
    tam = info.get("filesize") or info.get("filesize_approx")
    if tam:
        hasta = min(hasta, int(tam) - 1)
    cab = dict(info.get("http_headers") or {})
    cab["Range"] = f"bytes=0-{min(hasta, 6_000_000)}"
    with urllib.request.urlopen(urllib.request.Request(info["url"], headers=cab), timeout=20) as r:
        datos = r.read()
    res = (datos, "audio/mp4" if info.get("ext") == "m4a" else "audio/webm", inicio)
    with _previews_lock:
        if len(_previews) >= 12:
            _previews.pop(next(iter(_previews)))
        _previews[vid] = res
    return res


def buscar_yt(q, n=16):
    opts = {"quiet": True, "no_warnings": True, "extract_flat": "in_playlist", "skip_download": True}
    with yt_dlp.YoutubeDL(opts) as ydl:
        info = ydl.extract_info(f"ytsearch{n}:{q}", download=False)
    out = []
    for e in (info or {}).get("entries") or []:
        if not e or not e.get("id") or e.get("ie_key") not in (None, "Youtube"):
            continue
        out.append({
            "id": e["id"],
            "title": e.get("title") or "",
            "channel": e.get("channel") or e.get("uploader") or "",
            "dur": round(e.get("duration") or 0),
            "thumb": f"https://i.ytimg.com/vi/{e['id']}/mqdefault.jpg",
        })
    return out


MALAS = ("live", "en vivo", "directo", "cover", "karaoke", "remix", "sped up", "slowed", "8d", "instrumental",
         "nightcore", "reverb", "tutorial", "lesson", "reaction", "1 hour", "1 hora", "acoustic", "acústic")


def mejor_video(q, dur):
    """Elige el vídeo de YouTube que más se parece a la canción buscada."""
    cand = buscar_yt(q, 8)
    if not cand:
        raise Fallo("No he encontrado esa canción en YouTube.")
    ql = q.lower()

    def nota(c):
        t = (c["title"] + " " + c["channel"]).lower()
        s = 0.0
        if dur and c["dur"]:
            s -= min(abs(c["dur"] - dur), 120) / 4
        elif dur:
            s -= 10
        s -= sum(8 for m in MALAS if m in t and m not in ql)
        if c["channel"].endswith(" - Topic"):
            s += 6
        if "official audio" in t or "audio oficial" in t or "(audio)" in t:
            s += 3
        return s

    return max(cand, key=nota)


# ---------------------------------------------------------------- Spotify
def spotify_a_busqueda(url):
    final, page = leer(url)
    m = re.search(r"/track/([A-Za-z0-9]{10,})", final)
    if not m:
        raise Fallo("Ese enlace de Spotify no es de una canción. Abre la canción y copia su enlace (Compartir > Copiar enlace).")
    titulo = artista = ""
    dur = 0
    try:  # 1) reproductor incrustado: trae título, artistas y duración en JSON
        _, emb = leer(f"https://open.spotify.com/embed/track/{m.group(1)}", UA)
        t = re.search(r'"title":"((?:[^"\\]|\\.)*)"', emb)
        a = re.search(r'"artists":\[\{"name":"((?:[^"\\]|\\.)*)"', emb)
        d = re.search(r'"duration":(\d+)', emb)
        if t:
            titulo = json.loads(f'"{t.group(1)}"')
        if a:
            artista = json.loads(f'"{a.group(1)}"')
        if d:
            dur = int(d.group(1)) / 1000
    except Exception:  # noqa: BLE001
        pass
    if not titulo:  # 2) título de la página: "Canción - Song ... by Artista | Spotify"
        tm = re.search(r"<title>(.*?)</title>", page, re.S)
        t = html.unescape(tm.group(1)).strip() if tm else ""
        m2 = re.match(r"(.*?) - (?:song|single).*? by (.*?) \| Spotify", t, re.I)
        if m2:
            titulo, artista = m2.group(1), m2.group(2)
    if not titulo:
        raise Fallo("No he podido leer el título de esa canción de Spotify.")
    nombre = f"{artista} - {titulo}" if artista else titulo
    return f"{artista} {titulo}".strip(), dur, nombre


def id_de_youtube(url):
    p = urllib.parse.urlparse(url)
    host = (p.hostname or "").lower()
    if host == "youtu.be":
        vid = p.path.strip("/").split("/")[0]
    else:
        vid = urllib.parse.parse_qs(p.query).get("v", [""])[0]
        if not vid:
            m = re.match(r"/(?:shorts|embed|live)/([\w-]{11})", p.path)
            vid = m.group(1) if m else ""
    if not re.fullmatch(r"[\w-]{11}", vid or ""):
        raise Fallo("No reconozco ese enlace de YouTube.")
    return vid


# ---------------------------------------------------------------- audio
_titulos_path = os.path.join(DATA_DIR, "titulos.json")
_lock = threading.Lock()


def _titulos():
    try:
        with open(_titulos_path, encoding="utf-8") as f:
            return json.load(f)
    except Exception:  # noqa: BLE001
        return {}


def _en_cache(vid):
    for f in os.listdir(AUDIO_DIR):
        if f.startswith(vid + ".") and not f.endswith(".part"):
            return os.path.join(AUDIO_DIR, f)
    return None


def _limpiar_cache():
    fs = sorted((os.path.join(AUDIO_DIR, f) for f in os.listdir(AUDIO_DIR)), key=os.path.getmtime, reverse=True)
    for f in fs[CACHE_FILES:]:
        try:
            os.remove(f)
        except OSError:
            pass


def conseguir_audio(params):
    """Devuelve (ruta, título, id) del audio pedido, bajándolo si no está guardado."""
    nombre = None
    if params.get("url"):
        url = params["url"]
        host = (urllib.parse.urlparse(url).hostname or "").lower()
        if host in SP_HOSTS:
            q, dur, nombre = spotify_a_busqueda(url)
            vid = mejor_video(q, dur)["id"]
        elif host in YT_HOSTS:
            vid = id_de_youtube(url)
        else:
            raise Fallo("Solo acepto enlaces de YouTube o de Spotify.")
    elif params.get("q"):
        try:
            dur = float(params.get("dur") or 0)
        except ValueError:
            dur = 0
        v = mejor_video(params["q"], dur)
        vid = v["id"]
    elif params.get("id"):
        vid = params["id"]
        if not re.fullmatch(r"[\w-]{11}", vid):
            raise Fallo("Canción no válida.")
    else:
        raise Fallo("Falta la canción.")

    ruta = _en_cache(vid)
    titulos = _titulos()
    if not ruta:
        def filtro(info, *, incomplete):
            d = info.get("duration")
            return "La canción dura más de 20 minutos." if d and d > MAX_SECONDS else None

        opts = {
            "format": "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio",
            "outtmpl": os.path.join(AUDIO_DIR, "%(id)s.%(ext)s"),
            "noplaylist": True, "quiet": True, "no_warnings": True,
            "match_filter": filtro, "max_filesize": 80 * 1024 * 1024,
        }
        try:
            with yt_dlp.YoutubeDL(opts) as ydl:
                info = ydl.extract_info(f"https://www.youtube.com/watch?v={vid}", download=True)
        except yt_dlp.utils.DownloadError as e:
            msg = str(e)
            if "rivate" in msg:
                raise Fallo("Ese vídeo es privado.")
            if "Sign in" in msg:
                raise Fallo("YouTube pide iniciar sesión para ese vídeo (restricción de edad).")
            if "20 minutos" in msg:
                raise Fallo("La canción dura más de 20 minutos.")
            raise Fallo("YouTube no ha dejado bajar ese vídeo. Prueba con otro.")
        ruta = _en_cache(vid)
        if not ruta:
            raise Fallo("No se ha podido bajar el audio.")
        with _lock:
            titulos = _titulos()
            titulos[vid] = nombre or (info or {}).get("title") or "Canción"
            with open(_titulos_path, "w", encoding="utf-8") as f:
                json.dump(titulos, f, ensure_ascii=False)
        _limpiar_cache()
    else:
        os.utime(ruta)
    titulo = nombre or titulos.get(vid) or "Canción"
    guardar_en_musica(ruta, titulo)
    return ruta, titulo, vid


# ---------------------------------------------------------------- partituras de Ultimate Guitar
# Una búsqueda por canción, solo cuando se abre, y guardada: así no se repite (tampoco cuando no hay nada).
_tabs_path = os.path.join(DATA_DIR, "partituras.json")
_tabs_lock = threading.Lock()
RUIDO = re.compile(r"\s*[\(\[][^\)\]]*[\)\]]")  # (Official Video), [Lyrics], (feat. X)...
COLA = re.compile(r"\s+-\s+(remaster(ed)?|live|en vivo|ac[uú]stic|single|radio edit|version|versi[oó]n)\b.*$", re.I)
FEAT = re.compile(r"\s+(feat\.?|ft\.?|featuring|con)\s+.*$", re.I)


def _norm(t):
    t = unicodedata.normalize("NFKD", t or "").encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9]+", "", t)


def _limpiar(nombre):
    """'The Beatles - Let It Be (Official Video) [Remastered]' -> [('The Beatles', 'Let It Be'), ...]"""
    t = RUIDO.sub("", nombre or "").replace("_", " ").strip()
    t = re.sub(r"\s+-\s+Topic$", "", t)
    partes = [FEAT.sub("", COLA.sub("", x)).strip() for x in re.split(r"\s+[-–|]\s+", t) if x.strip()]
    partes = [x for i, x in enumerate(partes) if x and (i == 0 or _norm(x) != _norm(partes[i - 1]))]  # "The Beatles - The Beatles - ..."
    if len(partes) >= 2:
        return [(partes[0], partes[1]), (partes[1], partes[0])]  # a veces es "Canción - Artista"
    return [("", partes[0])] if partes else []


def _ug_datos(url):
    try:
        _, page = leer(url, UA)
    except urllib.error.HTTPError as e:
        if e.code == 404:  # su buscador contesta 404 cuando no encuentra nada
            return {}
        raise
    m = re.search(r'class="js-store" data-content="([^"]+)"', page)
    if not m:
        raise Fallo("Ultimate Guitar no ha contestado bien.")
    return json.loads(html.unescape(m.group(1)))["store"]["page"]["data"]


# lo que es texto (Guitar Pro, Power y los vídeos solo se ven con su reproductor)
TIPOS = {"Chords": "acordes", "Tabs": "tab", "Bass Tabs": "bajo", "Ukulele Chords": "ukelele"}


def _ug_buscar(artista, titulo):
    q = f"{artista} {titulo}".strip()
    datos = _ug_datos("https://www.ultimate-guitar.com/search.php?" + urllib.parse.urlencode({"search_type": "title", "value": q}))
    nt, na = _norm(titulo), _norm(artista)
    todas = []
    for r in datos.get("results") or []:
        if r.get("type") not in TIPOS or not r.get("tab_url", "").startswith("https://tabs.ultimate-guitar.com/"):
            continue
        st, sa = _norm(r.get("song_name")), _norm(r.get("artist_name"))
        if not (st == nt or (len(nt) >= 4 and (st.startswith(nt) or nt.startswith(st))) or (not na and len(st) >= 4 and st in nt)):
            continue
        if na and not (sa == na or sa in na or na in sa):
            continue
        if not na and len(_norm(q)) > len(nt) and sa not in _norm(q):  # "Luis Fonsi Despacito": el artista va dentro
            continue
        todas.append(r)
    return todas


def _peso(r):
    return (r.get("votes") or 0) * (r.get("rating") or 0)


def _version(r):
    return {"url": r["tab_url"], "tipo": TIPOS[r["type"]], "parte": (r.get("part") or "").strip().lower(),
            "votos": r.get("votes") or 0, "nota": round(r.get("rating") or 0, 1),
            "cancion": r.get("song_name", ""), "artista": r.get("artist_name", "")}


def buscar_partitura(nombre):
    """Busca los acordes de la canción en Ultimate Guitar (la versión con más votos). None si no hay."""
    clave = _norm(nombre)
    if not clave:
        return None, []
    with _tabs_lock:
        try:
            with open(_tabs_path, encoding="utf-8") as f:
                cache = json.load(f)
        except Exception:  # noqa: BLE001
            cache = {}
    hit = cache.get(clave)
    if hit and "versiones" in hit and (hit.get("tab") or time.time() - hit.get("t", 0) < 7 * 86400):
        return hit.get("tab"), hit["versiones"]
    todas = []
    for artista, titulo in _limpiar(nombre):
        todas = _ug_buscar(artista, titulo)
        if todas:
            break
    todas.sort(key=_peso, reverse=True)
    versiones = [_version(r) for r in todas][:80]
    tab = None
    acordes = [r for r in todas if r["type"] == "Chords"]
    if acordes:
        r = acordes[0]
        t = texto_partitura(r["tab_url"])
        if "[ch]" in t["texto"]:
            tab = dict(_version(r), fuente="Ultimate Guitar", **t)
    with _tabs_lock:
        try:
            with open(_tabs_path, encoding="utf-8") as f:
                cache = json.load(f)
        except Exception:  # noqa: BLE001
            cache = {}
        cache[clave] = {"t": time.time(), "tab": tab, "versiones": versiones}
        with open(_tabs_path, "w", encoding="utf-8") as f:
            json.dump(cache, f, ensure_ascii=False)
    return tab, versiones


_textos = {}  # url -> texto, mientras el programa está abierto


def texto_partitura(url):
    """El texto de una versión concreta de Ultimate Guitar (acordes o tablatura)."""
    if not re.match(r"^https://tabs\.ultimate-guitar\.com/tab/[\w\-/]+$", url or ""):
        raise Fallo("Esa dirección no es de una partitura.")
    if url not in _textos:
        d = _ug_datos(url).get("tab_view") or {}
        meta = d.get("meta") or {}
        capo = meta.get("capo")
        afin = (meta.get("tuning") or {}).get("value") or ""
        _textos[url] = {"texto": ((d.get("wiki_tab") or {}).get("content") or "")[:80000],
                        "cejilla": capo if isinstance(capo, int) else 0,
                        "afinacion": "" if afin in ("", "E A D G B E", "E A D G") else afin, "tono": meta.get("tonality") or ""}
        if len(_textos) > 60:
            _textos.pop(next(iter(_textos)))
    return _textos[url]


# ---------------------------------------------------------------- letra sincronizada (LRCLIB)
LRC_UA = "guitab (https://github.com/willydkx/guitab)"  # LRCLIB pide que cada programa diga quién es
_letras = {}


def letra(artista, titulo, nombre, dur):
    """La letra con el segundo en que empieza cada línea, de lrclib.net: [[segundos, texto], ...] y su duración."""
    pares = [(artista, titulo)] if titulo else []
    pares += [p for p in _limpiar(nombre) if p not in pares]
    clave = repr((pares[:1], round(dur or 0)))
    if clave in _letras:
        return _letras[clave]
    mejor = None
    for a, t in pares[:3]:
        q = {"track_name": t}
        if a:
            q["artist_name"] = a
        _, txt = leer("https://lrclib.net/api/search?" + urllib.parse.urlencode(q), LRC_UA)
        cand = [x for x in json.loads(txt) if x.get("syncedLyrics") and not x.get("instrumental")]
        if dur:
            cand = [x for x in cand if abs((x.get("duration") or 0) - dur) <= 8]
        if cand:
            mejor = min(cand, key=lambda x: abs((x.get("duration") or 0) - (dur or 0)))
            break
    out = {"lineas": [], "dur": 0}
    if mejor:
        for l in mejor["syncedLyrics"].splitlines():
            m = re.match(r"^\[(\d+):(\d+(?:\.\d+)?)\]\s*(.*)$", l)
            if m:
                out["lineas"].append([round(int(m.group(1)) * 60 + float(m.group(2)), 2), m.group(3).strip()[:200]])
        out["dur"] = mejor.get("duration") or 0
    _letras[clave] = out
    if len(_letras) > 60:
        _letras.pop(next(iter(_letras)))
    return out


# ---------------------------------------------------------------- HTTP
class Handler(SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=WEB_DIR, **k)

    def log_message(self, fmt, *args):
        pass

    # el modelo de IA: el navegador solo compila el .wasm si llega con su tipo (Windows a veces tiene otros en el registro)
    extensions_map = {**SimpleHTTPRequestHandler.extensions_map, ".wasm": "application/wasm", ".mjs": "text/javascript",
                      ".js": "text/javascript", ".onnx": "application/octet-stream", ".bin": "application/octet-stream"}

    def do_GET(self):
        p = urllib.parse.urlparse(self.path)
        if p.path.startswith("/api/"):
            if p.path != "/api/ping" and self.headers.get("X-Token") != TOKEN:
                return self.json(403, {"error": "Abre la canción desde el programa guitab."})
            q = {k: v[0] for k, v in urllib.parse.parse_qs(p.query).items()}
            try:
                if p.path == "/api/ping":
                    return self.json(200, {"ok": True})
                if p.path == "/api/search":
                    texto = (q.get("q") or "").strip()[:200]
                    if not texto:
                        return self.json(200, {"items": []})
                    items = buscar_apple(texto) if q.get("src") != "yt" else buscar_yt(texto)
                    return self.json(200, {"items": items})
                if p.path == "/api/preview":
                    datos, tipo, inicio = preview_yt(q.get("id") or "")
                    self.send_response(200)
                    self.send_header("Content-Type", tipo)
                    self.send_header("Content-Length", str(len(datos)))
                    self.send_header("X-Start", f"{inicio:.1f}")
                    self.end_headers()
                    self.wfile.write(datos)
                    return
                if p.path == "/api/tab":
                    tab, versiones = buscar_partitura((q.get("name") or "")[:300])
                    return self.json(200, {"tab": tab, "versiones": versiones})
                if p.path == "/api/lyrics":
                    try:
                        dur = float(q.get("dur") or 0)
                    except ValueError:
                        dur = 0
                    return self.json(200, letra((q.get("artist") or "")[:200], (q.get("title") or "")[:200], (q.get("name") or "")[:300], dur))
                if p.path == "/api/tabtxt":
                    return self.json(200, texto_partitura(q.get("url") or ""))
                if p.path == "/api/audio":
                    ruta, titulo, vid = conseguir_audio(q)
                    with open(ruta, "rb") as f:
                        datos = f.read()
                    ext = os.path.splitext(ruta)[1].lstrip(".")
                    self.send_response(200)
                    self.send_header("Content-Type", "audio/mp4" if ext == "m4a" else f"audio/{ext}")
                    self.send_header("Content-Length", str(len(datos)))
                    self.send_header("X-Title", urllib.parse.quote(titulo))
                    self.send_header("X-Id", vid)
                    self.end_headers()
                    self.wfile.write(datos)
                    return
            except Fallo as e:
                return self.json(400, {"error": str(e)})
            except urllib.error.URLError:
                return self.json(502, {"error": "No hay conexión a internet."})
            except Exception as e:  # noqa: BLE001
                sys.stderr.write(f"Error: {e!r}\n")
                return self.json(500, {"error": "Algo ha fallado. Prueba otra vez o con otra canción."})
            return self.send_error(404)
        if p.path not in ("/", "/index.html", "/favicon.ico"):
            return self.send_error(404)
        return super().do_GET()

    def json(self, code, obj):
        b = json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)


def arrancar(port=PORT):
    """Arranca el servidor en segundo plano y devuelve la dirección para la ventana."""
    srv = ThreadingHTTPServer(("127.0.0.1", port), Handler)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return f"http://127.0.0.1:{port}/?t={TOKEN}"


if __name__ == "__main__":  # modo desarrollo: abre en el navegador
    import time
    import webbrowser
    u = arrancar()
    print("guitab (modo desarrollo):", u)
    if "--no-browser" not in sys.argv:
        webbrowser.open(u)
    while True:
        time.sleep(3600)
