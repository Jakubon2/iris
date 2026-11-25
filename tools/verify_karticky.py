"""Ověří, že každá kartička v print/karticky-porota.pdf dekóduje na správný payload.

python3 tools/verify_karticky.py   (exit 1 při neshodě; potřebuje pdftoppm a opencv)
"""
import pathlib, subprocess, sys, tempfile
import cv2

root = pathlib.Path(__file__).resolve().parent.parent
expected = dict(l.split("\t", 1) for l in (root / "core/build/payloads.txt").read_text(encoding="utf-8").splitlines() if l)
order = ["O2", "HANDYMAN", "PARKING_SCAM"]  # karta 1, 2, 3 shora dolů
with tempfile.TemporaryDirectory() as tmp:
    subprocess.run(["pdftoppm", "-r", "150", "-f", "1", "-l", "1", "-png",
                    str(root / "print/karticky-porota.pdf"), f"{tmp}/p"], check=True)
    img = cv2.imread(next(pathlib.Path(tmp).glob("p*.png")).as_posix())
h = img.shape[0]
det = cv2.QRCodeDetector()
ok = True
for i, name in enumerate(order):
    crop = img[int(h * i / 3):int(h * (i + 1) / 3), :]
    text, _, _ = det.detectAndDecode(crop)
    try:
        text = text.encode("latin-1").decode("utf-8")
    except Exception:
        pass
    match = text == expected[name]
    ok &= match
    print(("OK  " if match else "FAIL"), f"karta {i + 1}", name, repr(text[:60]))
sys.exit(0 if ok else 1)
