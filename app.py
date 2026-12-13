"""guitab: programa de escritorio (ventana propia) que saca los acordes de canciones."""
import ctypes
import os
import sys

# el sonido de entrada suena al abrir, sin esperar a un clic (WebView2 lo bloquea por defecto).
# Esta variable sustituye a los argumentos que pone pywebview, así que se repite el suyo.
os.environ.setdefault(
    "WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS",
    "--disable-features=ElasticOverscroll --autoplay-policy=no-user-gesture-required",
)

import webview  # noqa: E402

import server  # noqa: E402


class Api:
    """Lo que la página puede pedirle a la ventana (window.pywebview.api)."""

    def __init__(self):
        self._ventana = None

    def pantalla(self):
        """F11: pantalla completa o ventana normal."""
        if self._ventana:
            self._ventana.toggle_fullscreen()


def aviso(msg):
    ctypes.windll.user32.MessageBoxW(None, msg, "guitab", 0x40)


def main():
    try:
        url = server.arrancar()
    except OSError:
        aviso("guitab ya está abierto (o el puerto 8770 lo está usando otro programa).")
        return
    api = Api()
    api._ventana = webview.create_window(
        "guitab", url, width=1300, height=900, min_size=(860, 620), background_color="#141311",
        fullscreen=True, js_api=api,
    )
    webview.start(private_mode=False, storage_path=os.path.join(server.DATA_DIR, "ventana"))


if __name__ == "__main__":
    try:
        main()
    except Exception as e:  # noqa: BLE001
        aviso(f"No se ha podido abrir guitab:\n{e}")
        sys.exit(1)
