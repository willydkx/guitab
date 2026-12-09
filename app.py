"""guitab: programa de escritorio (ventana propia) que saca los acordes de canciones."""
import ctypes
import os
import sys

import webview

import server


def aviso(msg):
    ctypes.windll.user32.MessageBoxW(None, msg, "guitab", 0x40)


def main():
    try:
        url = server.arrancar()
    except OSError:
        aviso("guitab ya está abierto (o el puerto 8770 lo está usando otro programa).")
        return
    webview.create_window("guitab", url, width=1300, height=900, min_size=(860, 620), background_color="#141311")
    webview.start(private_mode=False, storage_path=os.path.join(server.DATA_DIR, "ventana"))


if __name__ == "__main__":
    try:
        main()
    except Exception as e:  # noqa: BLE001
        aviso(f"No se ha podido abrir guitab:\n{e}")
        sys.exit(1)
