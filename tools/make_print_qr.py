"""Čisté QR (bez popisku, vysoké rozlišení) pro tisk: print/qr/<SCENARIO>.png.
Zdroj: core/build/payloads.txt (vzniká při ./gradlew :core:test)."""
import pathlib
import qrcode

root = pathlib.Path(__file__).resolve().parent.parent
out = root / "print/qr"
out.mkdir(parents=True, exist_ok=True)
for line in (root / "core/build/payloads.txt").read_text(encoding="utf-8").splitlines():
    if not line:
        continue
    name, payload = line.split("\t", 1)
    qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, box_size=24, border=2)
    qr.add_data(payload.encode("utf-8"))
    qr.make(fit=True)
    qr.make_image(fill_color="black", back_color="white").save(out / f"{name}.png")
    print(name, qr.modules_count, "modulů")
