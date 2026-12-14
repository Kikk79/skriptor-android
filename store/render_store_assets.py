"""Erzeugt die Play-Store-Grafiken: Icon 512², Vorstellungsgrafik 1024×500,
und drei Screenshot-Mockups 1080×1920 (Startseite, Protokoll, Aufnahme).
Aufruf: python3 render_store_assets.py  → Dateien landen neben dem Skript.
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).parent
FONT_DIR = Path("/usr/share/fonts/truetype/lato")
def font(size, bold=False):
    name = "Lato-Bold.ttf" if bold else "Lato-Regular.ttf"
    return ImageFont.truetype(str(FONT_DIR / name), size)

INDIGO = (47, 62, 158); INDIGO_DARK = (30, 40, 110); MINT = (127, 217, 190); CORAL = (224, 90, 58)
BG = (243, 245, 251); SURFACE = (255, 255, 255); INK = (23, 27, 43); MUTE = (74, 79, 99); LINE = (230, 233, 244)
SPEAKERS = [(224, 90, 58), (47, 128, 237), (39, 174, 96), (194, 66, 155)]

def circles(draw, cx, cy, r):
    draw.ellipse((cx - r, cy - 1.15 * r - r, cx + r, cy - 1.15 * r + r), fill=CORAL)
    draw.ellipse((cx - 1.15 * r - r, cy + 0.6 * r - r, cx - 1.15 * r + r, cy + 0.6 * r + r), fill=MINT)
    draw.ellipse((cx + 1.15 * r - r, cy + 0.6 * r - r, cx + 1.15 * r + r, cy + 0.6 * r + r), fill=(255, 255, 255, 235))

def icon():
    s = 512
    img = Image.new("RGBA", (s, s), INDIGO)
    d = ImageDraw.Draw(img, "RGBA")
    circles(d, s / 2, s / 2, 96)
    img.convert("RGB").save(OUT / "icon-512.png")

def feature_graphic():
    w, h = 1024, 500
    img = Image.new("RGB", (w, h), INDIGO)
    d = ImageDraw.Draw(img, "RGBA")
    # weiche Lichtflaeche rechts
    d.ellipse((620, -200, 1300, 620), fill=(60, 78, 190))
    circles(d, 820, 250, 78)
    d.text((70, 150), "Skriptor", font=font(88, True), fill=(255, 255, 255))
    d.text((72, 258), "Gespräche aufnehmen. Mitschreiben lassen.", font=font(34), fill=(220, 225, 255))
    d.text((72, 302), "Jede Stimme ihrer Person zuordnen.", font=font(34), fill=(220, 225, 255))
    d.rounded_rectangle((72, 372, 430, 420), 24, fill=MINT)
    d.text((96, 383), "Sprechererkennung inklusive", font=font(22, True), fill=INDIGO_DARK)
    img.save(OUT / "feature-graphic-1024x500.png")

def phone_frame(title_caption, caption):
    w, h = 1080, 1920
    img = Image.new("RGB", (w, h), INDIGO)
    d = ImageDraw.Draw(img, "RGBA")
    d.text((80, 110), title_caption, font=font(64, True), fill=(255, 255, 255))
    d.text((80, 195), caption, font=font(34), fill=(215, 220, 250))
    # Geraeteflaeche
    d.rounded_rectangle((90, 300, 990, 1860), 48, fill=BG)
    return img, d

def status_bar(d, x, y, w, title, back=False):
    d.text((x + 40, y + 24), ("‹  " if back else "") + title, font=font(40, True), fill=INK)

def home_mock():
    img, d = phone_frame("Alle Sitzungen an einem Ort", "Aufnehmen oder Datei wählen — der Rest passiert automatisch.")
    x, y, w = 90, 300, 900
    status_bar(d, x, y, w, "Skriptor")
    # Zahnrad als Ring (Lato hat kein Symbol)
    d.ellipse((x + 812, y + 30, x + 856, y + 74), outline=MUTE, width=6)
    d.ellipse((x + 828, y + 46, x + 840, y + 58), fill=MUTE)
    rows = [("Teamrunde Quartalsplanung", "30.08.2026 · 42:17 · 4 Stimmen · Deutsch"),
            ("Interview Frau Berger", "28.08.2026 · 25:03 · 2 Stimmen · Deutsch"),
            ("Elternabend Klasse 7b", "26.08.2026 · 1:10:44 · 6 Stimmen · Deutsch"),
            ("Podcast-Folge 12", "22.08.2026 · 58:20 · 3 Stimmen · Englisch")]
    cy = y + 110
    for t, m in rows:
        d.rounded_rectangle((x + 30, cy, x + w - 30, cy + 150), 28, fill=SURFACE)
        d.text((x + 64, cy + 32), t, font=font(36, True), fill=INK)
        d.text((x + 64, cy + 88), m, font=font(27), fill=MUTE)
        cy += 172
    # Buttons unten
    by = y + 1560 - 130
    d.rounded_rectangle((x + 30, by, x + 440, by + 100), 50, fill=INDIGO)
    d.ellipse((x + 130, by + 36, x + 158, by + 64), fill=(255, 255, 255))
    d.text((x + 176, by + 30), "Aufnehmen", font=font(32, True), fill=(255, 255, 255))
    d.rounded_rectangle((x + 460, by, x + w - 30, by + 100), 50, fill=(221, 225, 255))
    d.rounded_rectangle((x + 545, by + 36, x + 581, by + 66), 4, outline=INDIGO_DARK, width=4)
    d.text((x + 600, by + 30), "Datei wählen", font=font(32, True), fill=INDIGO_DARK)
    img.save(OUT / "screenshot-1-start.png")

def transcript_mock():
    img, d = phone_frame("Wer hat was gesagt?", "Jede Stimme bekommt Farbe, Namen und Redeanteil.")
    x, y, w = 90, 300, 900
    status_bar(d, x, y, w, "Teamrunde Quartalsplanung", back=True)
    d.text((x + 40, y + 96), "30.08.2026 · 42:17 · Deutsch · 118 Beiträge", font=font(24), fill=MUTE)
    # Sprecher-Chips
    chips = [("Georg", 41, 0), ("Anna", 33, 1), ("Murat", 18, 2), ("Lea", 8, 3)]
    cx = x + 40
    for name, share, i in chips:
        d.rounded_rectangle((cx, y + 150, cx + 260, y + 280), 24, fill=(230, 233, 244))
        d.ellipse((cx + 22, y + 176, cx + 46, y + 200), fill=SPEAKERS[i])
        d.text((cx + 60, y + 170), name, font=font(30, True), fill=INK)
        d.text((cx + 22, y + 214), f"{share} % Redeanteil", font=font(22), fill=MUTE)
        d.rounded_rectangle((cx + 22, y + 252, cx + 238, y + 260), 4, fill=(*SPEAKERS[i], 40))
        d.rounded_rectangle((cx + 22, y + 252, cx + 22 + int(216 * share / 100), y + 260), 4, fill=SPEAKERS[i])
        cx += 280
    turns = [("Georg", "00:00", 0, "Guten Morgen, Anna. Schön, dass du da bist. Wollen wir mit dem Quartalsbericht anfangen?"),
             ("Anna", "00:09", 1, "Ja, gerne. Ich habe die Zahlen gestern Abend noch fertig gemacht. Der Umsatz liegt zwölf Prozent über Plan."),
             ("Georg", "00:21", 0, "Zwölf Prozent? Das ist deutlich mehr, als wir erwartet hatten. Woran liegt das?"),
             ("Murat", "00:29", 2, "Vor allem am Neukundengeschäft im Süden. Die Kampagne hat besser gezogen als geplant."),
             ("Lea", "00:41", 3, "Ich würde vorschlagen, dass wir das Budget für das nächste Quartal entsprechend anpassen.")]
    ty = y + 320
    for name, ts, i, text in turns:
        d.rounded_rectangle((x + 40, ty, x + 48, ty + 60), 4, fill=SPEAKERS[i])
        d.text((x + 70, ty), name, font=font(28, True), fill=SPEAKERS[i])
        d.text((x + 70 + 28 * len(name) // 1.6 + 20, ty + 4), ts, font=font(22), fill=MUTE)
        # Textumbruch
        words, line, lines = text.split(), "", []
        for wd in words:
            test = (line + " " + wd).strip()
            if d.textlength(test, font=font(29)) > w - 130: lines.append(line); line = wd
            else: line = test
        lines.append(line)
        for k, ln in enumerate(lines):
            d.text((x + 70, ty + 42 + k * 38), ln, font=font(29), fill=INK)
        ty += 42 + len(lines) * 38 + 36
    # Player
    py = y + 1560 - 110
    d.rectangle((x, py - 1, x + w, py), fill=LINE)
    d.ellipse((x + 40, py + 20, x + 110, py + 90), fill=INDIGO)
    d.polygon([(x + 66, py + 38), (x + 66, py + 72), (x + 94, py + 55)], fill=(255, 255, 255))
    d.text((x + 130, py + 40), "07:12", font=font(24), fill=INK)
    d.rounded_rectangle((x + 220, py + 50, x + w - 130, py + 58), 4, fill=(*INDIGO, 50))
    d.rounded_rectangle((x + 220, py + 50, x + 330, py + 58), 4, fill=INDIGO)
    d.ellipse((x + 318, py + 42, x + 342, py + 66), fill=INDIGO)
    d.text((x + w - 110, py + 40), "42:17", font=font(24), fill=INK)
    img.save(OUT / "screenshot-2-protokoll.png")

def record_mock():
    img, d = phone_frame("Direkt in der App aufnehmen", "Beenden — und Skriptor schreibt mit. Auch im Hintergrund.")
    x, y, w = 90, 300, 900
    status_bar(d, x, y, w, "Aufnahme", back=True)
    cx, cy = x + w // 2, y + 640
    d.ellipse((cx - 190, cy - 190, cx + 190, cy + 190), fill=(224, 90, 58, 30))
    d.ellipse((cx - 130, cy - 130, cx + 130, cy + 130), fill=(224, 90, 58, 55))
    d.rounded_rectangle((cx - 28, cy - 70, cx + 28, cy + 20), 28, fill=CORAL)
    d.arc((cx - 55, cy - 40, cx + 55, cy + 50), 0, 180, fill=CORAL, width=10)
    d.line((cx, cy + 50, cx, cy + 80), fill=CORAL, width=10)
    d.text((cx - 150, cy + 250), "12:47", font=font(120, True), fill=INK)
    d.text((cx - 105, cy + 400), "Aufnahme läuft", font=font(34), fill=MUTE)
    d.ellipse((cx - 110, cy + 560, cx + 110, cy + 780), fill=INDIGO)
    d.rounded_rectangle((cx - 38, cy + 632, cx + 38, cy + 708), 8, fill=(255, 255, 255))
    d.text((cx - 190, cy + 810), "Beenden und transkribieren", font=font(30, True), fill=INK)
    img.save(OUT / "screenshot-3-aufnahme.png")

if __name__ == "__main__":
    icon(); feature_graphic(); home_mock(); transcript_mock(); record_mock()
    for f in sorted(OUT.glob("*.png")):
        im = Image.open(f); print(f.name, im.size)
