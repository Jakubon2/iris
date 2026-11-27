"""Vygeneruje QR PNG pro demo scénáře z core/build/payloads.txt (vzniká při ./gradlew :core:test).

python3 tools/make_qr.py  ->  app/src/main/assets/samples/<SCENARIO>.png
"""
import pathlib
import qrcode
from PIL import Image, ImageDraw, ImageFont

root = pathlib.Path(__file__).resolve().parent.parent
out = root / "app/src/main/assets/samples"
out.mkdir(parents=True, exist_ok=True)
labels = {
    "O2": "Složenka O2 · 1 249,00 Kč",
    "PARKING_SCAM": "Parkování Praha · 80,00 Kč (PODVRŽENÝ)",
    "HANDYMAN": "Instalatér Novák · 3 500,00 Kč",
    "ENERGY_UNUSUAL": "Energie Praha · 12 000,00 Kč",
    "CHARITY": "Sbírka – Nadační fond Evy Matějkové · 500,00 Kč",
    "FAKE_ENERGY": "Energie Plus · 3 200,00 Kč",
}
for line in (root / "core/build/payloads.txt").read_text(encoding="utf-8").splitlines():
    name, payload = line.split("\t", 1)
    qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, box_size=12, border=4)
    qr.add_data(payload.encode("utf-8"))
    qr.make(fit=True)
    img = qr.make_image(fill_color="black", back_color="white").convert("RGB")
    w, h = img.size
    canvas = Image.new("RGB", (w, h + 70), "white")
    canvas.paste(img, (0, 0))
    draw = ImageDraw.Draw(canvas)
    try:
        font = ImageFont.truetype("DejaVuSans.ttf", 26)
    except OSError:
        font = ImageFont.load_default()
    draw.text((w // 2, h + 20), labels.get(name, name), fill="black", font=font, anchor="mt")
    canvas.save(out / f"{name}.png")
    print(out / f"{name}.png", canvas.size)
