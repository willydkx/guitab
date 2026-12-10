"""Baja a nn/ el modelo de acordes y onnxruntime-web (no van en el repositorio por tamaño) y comprueba su huella.

    py tools/bajar_nn.py

- nn/chordnet.onnx: ChordNet 2E1D de ChordMini (https://github.com/ptnghia-j/ChordMini, licencia MIT),
  convertido a ONNX en https://huggingface.co/musetric/chordmini-onnx
- nn/ort.wasm.min.js, ort-wasm-simd-threaded.mjs/.wasm: onnxruntime-web 1.31.1 (Microsoft, licencia MIT)
- nn/plan.bin (sí está en el repositorio): los filtros de la transformada constant-Q, sacados de librosa (licencia ISC)
"""
import hashlib, io, os, tarfile, urllib.request

NN = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "nn")
MODELO = ("https://huggingface.co/musetric/chordmini-onnx/resolve/8ab85fc0f61439900cd07ac21257a43eac57075c/chordnet.onnx",
          "1faee8e1cf168300afe0f47517e76836ac200c3841b0fb430fad7dfea5ad6394")
ORT = "https://registry.npmjs.org/onnxruntime-web/-/onnxruntime-web-1.31.1.tgz"
ORT_FILES = {
    "ort.wasm.min.js": "b8a78c408c40da65fdc8ba0846f7b2948e92a4c6d6b23cc8e4165e428ad95443",
    "ort-wasm-simd-threaded.mjs": "30ed0b5cd1182ede931fea448afb567d4dc705ec957af09f108a2be5f770dac3",
    "ort-wasm-simd-threaded.wasm": "4b884c203b0fa48d057be3332c65513ff85aa3c5bddd6946acc0fab7ecda001d",
}


def bajar(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "guitab-build"}), timeout=120) as r:
        return r.read()


def guardar(nombre, datos, huella):
    h = hashlib.sha256(datos).hexdigest()
    if h != huella:
        raise SystemExit(f"{nombre}: la huella no coincide ({h})")
    with open(os.path.join(NN, nombre), "wb") as f:
        f.write(datos)
    print("ok", nombre, len(datos), "bytes")


def main():
    os.makedirs(NN, exist_ok=True)
    url, huella = MODELO
    guardar("chordnet.onnx", bajar(url), huella)
    with tarfile.open(fileobj=io.BytesIO(bajar(ORT)), mode="r:gz") as t:
        for nombre, huella in ORT_FILES.items():
            guardar(nombre, t.extractfile("package/dist/" + nombre).read(), huella)


if __name__ == "__main__":
    main()
