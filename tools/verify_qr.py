"""Ověří, že QR PNG v app/src/main/assets/samples/ dekódují přesně na payloady z core/build/payloads.txt.

python3 tools/verify_qr.py   (exit 1 při neshodě)
"""
import pathlib, sys
import cv2

root = pathlib.Path(__file__).resolve().parent.parent
expected = dict(l.split("\t", 1) for l in (root / "core/build/payloads.txt").read_text(encoding="utf-8").splitlines() if l)
det = cv2.QRCodeDetector()
ok = True
for name, payload in expected.items():
    img = cv2.imread(str(root / f"app/src/main/assets/samples/{name}.png"))
    text, _, _ = det.detectAndDecode(img)
    if text != payload:
        # OpenCV může vrátit UTF-8 jako latin-1
        try:
            text = text.encode("latin-1").decode("utf-8")
        except Exception:
            pass
    match = text == payload
    ok &= match
    print(("OK  " if match else "FAIL"), name, repr(text[:70]))
sys.exit(0 if ok else 1)
