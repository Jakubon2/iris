# ML skóre podvodných textů

Model pro `ScamTextScorer` (kontrakt v2): pravděpodobnost 0–1, že SMS nebo dopis přečtený OCR je podvod.
Inference v čistém Kotlinu (`core/src/main/kotlin/cz/druheoci/core/ScamTextModel.kt`), offline, bez závislostí.
Skóre je jen jeden ze signálů LinkGuardu (`ScamReason.ML_SCORE`) – nikdy podle něj neříkáme „je to bezpečné“.

## Přetrénování

```bash
python3 tools/ml/train.py           # z kořene repa; jen numpy (+ scipy, pokud je), bez scikit-learn
./gradlew :core:test                # ScamTextModelTest ověří paritu Kotlin × Python (tolerance 1e-6)
```

Skript zapíše `core/src/main/resources/scam_model.json` (~106 kB, 4000 rysů) a `tools/ml/parity.tsv`
(25 textů + pravděpodobnost z Pythonu). **Obojí commitnout spolu.** Při změně `normalize()`/`ngrams()`
v `train.py` upravit stejně i `ScamTextModel.kt`.

## Dataset – syntetický, napsaný týmem

`data/scam.txt` (200 vět) a `data/legit.txt` (198 vět), jedna zpráva na řádek, česky. **Žádná skutečná data:**
vše jsme napsali vlastními slovy podle typů podvodů, před kterými varují banky a policie. Domény, čísla
účtů i telefonní čísla jsou smyšlená (`georqe-cs.net`, `krat.ky/…`, `777 000 …`), žádné skutečné osoby.

- **Podvody:** falešná banka (zablokovaný účet, ověření přes odkaz, „bezpečný účet“), falešná policie/ČNB,
  vzdálený přístup (AnyDesk), vylákání kódu z SMS, doplatek za zásilku (pošta, kurýři, clo), falešný
  kupující z bazaru s „bezpečnou platbou“, vnuk/dítě v nouzi a „nové číslo“, výhry a loterie, kryptoměny
  a investice, nedoplatek za energie/pokuty/exekuce s odkazem, změna čísla účtu dodavatele, QR na parkovném.
- **Běžné:** bankovní notifikace (příchozí platba, platba kartou, výběr, inkaso), OTP kódy „nikomu
  nesdělujte“, varování banky před podvody (záměrně těžké negativy se slovy „bezpečný účet“, „kód z SMS“),
  doručení zásilek bez platby, lékař/lékárna, rodinné zprávy, vyúčtování energií odkazující do oficiální aplikace.
- Asi 35 řádků je ručně psaných „po OCR“ (bez diakritiky, VELKÁ písmena, mezery v adresách).
- `train.py` navíc ke každé větě vygeneruje jednu variantu se šumem OCR (bez diakritiky, mezery kolem teček,
  o→0, l→1, m→rn, vypadlá písmena, slepená slova) → **796 řádků**. Originál a jeho varianta jsou vždy ve
  stejné části splitu (jinak by odložená sada „prosakovala“).

## Model

- Normalizace: NFD bez diakritiky, ASCII malá písmena, každá číslice → `0`, ponechá `. : / @ - _ ? = & % +`,
  ostatní → mezera, sloučené mezery.
- Rysy: znakové n-gramy 2–4 uvnitř slov obalených mezerami (jako `char_wb`), `min_df = 2`, 4000 nejčastějších.
- Hodnota: `(1 + ln tf) · idf`, `idf = ln((1 + N)/(1 + df)) + 1`, L2 normalizace vektoru.
- Logistická regrese, L2 regularizace λ = 1e-4 (vybráno 5-fold CV podle log-ztráty; F1 bylo pro
  λ 3e-5…1e-3 a 3000–5000 rysů prakticky stejné, ~0,92). Finální model je natrénovaný na všech 796 řádcích.

## Metriky (odložená sada, 25 %, seed 20261126, stratifikováno po skupinách)

Odložená sada: 200 řádků (100 podvodů, 100 běžných), model natrénovaný jen na zbylých 596.

| práh | precision | recall | F1 | matice záměn |
|---|---|---|---|---|
| **0,65 (zvolený)** | **0,976** | **0,800** | **0,879** | legit 98 ✓ / 2 ✗, podvod 80 ✓ / 20 ✗ |
| 0,50 | 0,929 | 0,920 | 0,925 | legit 93 ✓ / 7 ✗, podvod 92 ✓ / 8 ✗ |

5-fold CV na tréninkové části při prahu 0,65: precision 0,974, recall 0,863, F1 0,915.

**Práh 0,65** (`threshold` v JSONu, `ScamTextModel.threshold`): nejvyšší recall při precision ≥ 0,95 na
OOF predikcích z 5-fold CV (ne na odložené sadě). Upřednostňujeme málo falešných poplachů – podvody s odkazem
chytají hlavně pravidla LinkGuardu, ML skóre má dochytat texty bez odkazu.

Typické chyby: podvody bez odkazu a bez typických slov („nová práce z domova“, „sestra s novým číslem“,
„policie: uložte šperky u kolegy“); falešný poplach na „Dobrý den, tady instalatér, budu u Vás později.“

## Omezení

- Data jsou syntetická a malá (398 vět) – metriky jsou optimistické a model se může přeučit na náš styl psaní.
  Na skutečných SMS bude přesnost nižší. Pro produkci by byla potřeba skutečná anonymizovaná data.
- Model nezná kontext (odesílatele, historii) – jen text. Vždy kombinovat s pravidly a Strážcem.
