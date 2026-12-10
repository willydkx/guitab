"""Genera nn/plan.bin: lo que necesita la página para calcular la transformada constant-Q igual que librosa.cqt
(sr 22050, salto 2048, 144 notas desde C1, 24 por octava), que es la entrada del modelo de acordes.

    pip install librosa scipy numpy
    py tools/plan_cqt.py

Formato (float32): [1] versión, [255] filtro paso bajo para bajar a la mitad, 6 octavas x (24x257 real + 24x257 imaginaria)
de la base de filtros en frecuencia (de agudo a grave), [144] escala por nota, [170] acorde del modelo -> columna 0-24
(0-11 mayores, 12-23 menores, 24 sin acorde). La página parte del audio ya a 11025 Hz (la primera bajada de librosa).
"""
import importlib, json, os, urllib.request
import librosa, numpy as np, scipy.signal as ss

AQUI = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONFIG = "https://huggingface.co/musetric/chordmini-onnx/resolve/8ab85fc0f61439900cd07ac21257a43eac57075c/config.json"
cq = importlib.import_module("librosa.core.constantq")
vqt_fft = getattr(cq, "_vqt_filter_fft", None) or getattr(cq, "__vqt_filter_fft")

sr, hop, nb, bpo = 22050, 2048, 144, 24
freqs = librosa.interval_frequencies(n_bins=nb, fmin=librosa.note_to_hz("C1"), intervals="equal", bins_per_octave=bpo, sort=True)
alpha = librosa.filters._relative_bandwidth(freqs=freqs)
my_sr, partes = sr / 2, []
for i in range(6):
    sl = slice(-24, None) if i == 0 else slice(-24 * (i + 1), -24 * i)
    fb, nfft, _ = vqt_fft(my_sr, freqs[sl], 1, 1, 0.01, window="hann", gamma=0, dtype=np.complex64, alpha=alpha[sl])
    fb = (fb.toarray() if hasattr(fb, "toarray") else np.asarray(fb)) * np.sqrt((sr / 2) / my_sr)
    assert nfft == 512
    partes += [fb.real.ravel(), fb.imag.ravel()]
    my_sr /= 2
largos, _ = librosa.filters.wavelet_lengths(freqs=freqs, sr=sr / 2, window="hann", filter_scale=1, gamma=0, alpha=alpha)

voc = json.load(urllib.request.urlopen(CONFIG))["chordVocab"]
PC = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}
mapa = []
for l in voc:
    if l in ("N", "X"):
        mapa.append(24)
        continue
    raiz, _, q = l.partition(":")
    r = (PC[raiz[0]] + (1 if "#" in raiz else -1 if "b" in raiz[1:] else 0)) % 12
    mapa.append(r + (12 if q.startswith(("min", "dim", "hdim")) else 0))

todo = [np.array([1.0]), ss.firwin(255, 0.48, window=("kaiser", 12.0))] + partes + [1 / np.sqrt(largos), np.array(mapa, float)]
np.concatenate(todo).astype("<f4").tofile(os.path.join(AQUI, "nn", "plan.bin"))
print("nn/plan.bin escrito")
