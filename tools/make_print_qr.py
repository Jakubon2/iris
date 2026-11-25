"""Čisté QR (bez popisku, vysoké rozlišení) pro tisk: print/qr/<SCENARIO>.png.
Zdroj: core/build/payloads.txt (vzniká při ./gradlew :core:test)."""
import pathlib
import qrcode

root = pathlib.Path(__file__).resolve().parent.parent
out = root / "print/qr"
out.mkdir(parents=True, exist_ok=True)
rows = [l.split("\t", 1) for l in (root / "core/build/payloads.txt").read_text(encoding="utf-8").splitlines() if l]

def version_for(payload: str) -> int:
    q = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M)
    q.add_data(payload.encode("utf-8"))
    q.make(fit=True)
    return q.version

# Všechny QR stejné verze (stejná hustota mřížky) – kartičky pro porotce se nesmí lišit ani tím.
version = max(version_for(p) for _, p in rows)
for name, payload in rows:
    qr = qrcode.QRCode(version=version, error_correction=qrcode.constants.ERROR_CORRECT_M, box_size=24, border=2)
    qr.add_data(payload.encode("utf-8"))
    qr.make(fit=False)
    qr.make_image(fill_color="black", back_color="white").save(out / f"{name}.png")
    print(name, qr.modules_count, "modulů")
