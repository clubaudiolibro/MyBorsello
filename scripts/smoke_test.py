#!/usr/bin/env python3
"""Prova l'APK release (con R8) su un emulatore: apre l'app, usa le schermate, controlla che non si chiuda."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "it.clubaudiolibro.myborsello"


def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True, text=True, errors="replace").stdout


def nodes():
    for _ in range(5):
        try:
            # se lo schermo non sta mai fermo il dump non scrive il file: meglio un errore che uno vecchio
            adb("shell", "rm", "-f", "/sdcard/ui.xml")
            adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
            return list(ET.fromstring(adb("shell", "cat", "/sdcard/ui.xml")).iter("node"))
        except (subprocess.CalledProcessError, ET.ParseError):
            time.sleep(2)
    raise SystemExit("impossibile leggere lo schermo")


def find(label, timeout=40):
    end = time.time() + timeout
    while time.time() < end:
        for n in nodes():
            if label in (n.get("text"), n.get("content-desc")):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                return (x1 + x2) // 2, (y1 + y2) // 2
        time.sleep(1)
    seen = [n.get("text") or n.get("content-desc") for n in nodes()]
    raise SystemExit(f"non trovo «{label}». Sullo schermo: {[s for s in seen if s]}")


def tap(label):
    x, y = find(label)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1)


def type_text(text):
    adb("shell", "input", "text", text)
    time.sleep(1)


def check_still(where):
    """A schermo fermo l'app non deve ridisegnare di continuo (batteria)."""
    time.sleep(2)
    adb("shell", "dumpsys", "gfxinfo", PKG, "reset")
    time.sleep(3)
    report = adb("shell", "dumpsys", "gfxinfo", PKG)
    frames = int(re.search(r"Total frames rendered: (\d+)", report).group(1))
    if frames > 60:
        raise SystemExit(f"{where}: lo schermo si ridisegna di continuo ({frames} fotogrammi in 3 secondi)")


def check_screenshot():
    """Gli screenshot devono mostrare l'app: se fossero bloccati il centro dello schermo sarebbe di un solo colore."""
    raw = subprocess.run(["adb", "exec-out", "screencap"], check=True, capture_output=True).stdout
    width, height = (int.from_bytes(raw[i:i + 4], "little") for i in (0, 4))
    pixels = raw[len(raw) - width * height * 4:]
    middle = pixels[width * (height // 4) * 4:width * (height * 3 // 4) * 4]
    colors = {middle[i:i + 4] for i in range(0, len(middle), 4)}
    if len(colors) < 2:
        raise SystemExit("lo screenshot non mostra il contenuto dell'app")


def main():
    adb("install", "-r", sys.argv[1])
    adb("logcat", "-c")
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")

    tap("Saldo iniziale in euro")
    type_text("1000")
    adb("shell", "input", "keyevent", "BACK")
    tap("Inizia")

    tap("Nuovo movimento")
    find("Importo in euro")
    type_text("12.50")
    adb("shell", "input", "keyevent", "ENTER")
    find("Saldo in banca")
    find("987,50 €")
    check_screenshot()

    # una categoria nuova senza lasciare la pagina: resta scelta e si salva con il movimento
    tap("Nuovo movimento")
    find("Importo in euro")
    type_text("7.50")
    adb("shell", "input", "keyevent", "BACK")
    tap("Nuova categoria")
    tap("Nome")
    type_text("Animali")
    check_still("finestra della nuova categoria")
    tap("Salva")
    find("Importo in euro")
    find("Animali")
    tap("Salva")
    find("980,00 €")
    adb("shell", "input", "swipe", "500", "1400", "500", "500", "500")
    find("Animali")

    tap("Periodici")
    find("Aggiungi le entrate e le uscite che si ripetono, come affitto o stipendio.")
    tap("Investimenti")
    find("Patrimonio totale")
    tap("Altro")
    find("Backup su Google Drive")

    # finestre con un campo di testo
    tap("Saldo iniziale")
    find("Annulla")
    check_still("finestra del saldo iniziale")
    tap("Annulla")
    tap("Categorie")
    if not find("Altro")[1] < find("Animali")[1] < find("Bollette")[1] < find("Casa")[1]:
        raise SystemExit("le categorie non sono in ordine alfabetico")
    tap("Casa")
    find("Annulla")
    check_still("finestra della categoria")
    tap("Annulla")
    tap("Indietro")

    # chiusa e riaperta: i dati ci sono ancora
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
    find("980,00 €")

    # il filtro per tipo degli investimenti
    tap("Investimenti")
    tap("Nuovo acquisto")
    tap("Quantità di bitcoin (fino a 8 decimali)")
    type_text("0.001")
    adb("shell", "input", "keyevent", "BACK")
    tap("Pagato in euro, commissioni comprese")
    type_text("50")
    adb("shell", "input", "keyevent", "BACK")
    tap("Salva")
    find("Patrimonio totale")
    tap("Nuovo acquisto")
    tap("Altro")
    tap("Nome, es. Libretto postale")
    type_text("Libretto")
    adb("shell", "input", "keyevent", "BACK")
    tap("Importo versato in euro")
    type_text("100")
    adb("shell", "input", "keyevent", "BACK")
    tap("Salva")
    find("Bitcoin")
    tap("Filtra per tipo")
    tap("Libretti e altro")
    check_still("finestra del filtro")
    tap("Fatto")
    find("Solo Libretti e altro")
    find("Libretto")
    if any(n.get("text") == "Bitcoin" for n in nodes()):
        raise SystemExit("il filtro non nasconde gli altri investimenti")

    # le due pagine che apre il widget, con l'app già aperta e da chiusa
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity", "-a", f"{PKG}.NUOVO_MOVIMENTO")
    find("Importo in euro")
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity", "-a", f"{PKG}.INVESTIMENTI")
    find("Patrimonio totale")
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity", "-a", f"{PKG}.NUOVO_MOVIMENTO")
    find("Importo in euro")
    if "InvestmentWidget" not in adb("shell", "dumpsys", "appwidget"):
        raise SystemExit("il widget non è nell'elenco del telefono")

    crashes = adb("logcat", "-d", "-b", "crash")
    if PKG in crashes:
        print(crashes)
        raise SystemExit("l'app è andata in errore")
    print("Prova dell'APK release superata")


if __name__ == "__main__":
    main()
