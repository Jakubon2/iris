# Zdroje čísel pro pitch

**Pravidlo:** v pitchi jen čísla z této stránky. Číslo bez zdroje nepoužívat.

## Škody z podvodů na klientech bank (ČBA) – slide 1

Česká bankovní asociace, tisková zpráva 10. 11. 2026 („E-šmejdi útočili na 11,8 miliardy korun. Banky přes 81 % zachránily“):

- **leden–září 2026: škody přes 2,2 miliardy Kč**, přes 75 tisíc útoků
- průměrná škoda na klienta **29 266 Kč** („skoro třicet tisíc“)
- podvodníci se pokusili o 11,8 mld, **banky zachránily přes 9,6 mld (81 %)**
- meziročně: Banky.cz uvádí +840 mil. (~60 %), CNN Prima +700 mil. Údaje se rozcházejí, proto **meziroční srovnání neříkat**.
- Nejvíc zasažení jsou lidé 18–34 let, ne důchodci (CNN Prima podle ČBA).

Odkazy:
- https://www.banky.cz/clanky/kyberpodvody-2026-skody-pres-22-mld-kc-pri-vice-nez-75-tisicich-utocich/
- https://cnn.iprima.cz/zarazejici-data-klienti-ceskych-bank-prisli-o-miliardy-526862

Starší číslo **1,9 mld Kč** je za leden–červenec 2026 (ČBA, září 2026). Je překonané, proto ho nepoužívat.

**ČBA nezveřejňuje rozpad škod podle typu útoku.** Číslo proto podáváme jako velikost problému,
ne jako částku, kterou Iris zachrání.

## Ověření jména příjemce (otázky poroty)

Z návrhu pitche v2 (`docs/superpowers/specs/2026-11-27-pitch-v2-design.md` §10). **Neověřil Krab, ověřit před pitchem:**
- pro eura povinné od 9. 7. 2027: https://aedu.cz/okamzite-platby/
- první česká banka ověřuje příjemce: https://penize.cz/osobni-ucty/479304-prvni-banka-v-cesku-umi-overit-komu-posilate-penize

## Senioři (jen záloha, neověřil Krab)

Ipsos pro Neviditelní + Creditea, únor 2026, n = 525 (65–99 let): ≥ 44 % se setkalo s online podvodem,
~4 % naletěla, 60 % by nejdřív kontaktovalo banku.
https://www.feedit.cz/2026/03/20/seniori-online-aktivni-a-zranitelni-s-podvodem-se-setkala-temer-polovina-lidi-nad-65-let/

## Vlastní měření (ne veřejný zdroj)

- Latence na Ray-Ban Meta + Pixel 10: ťuknutí → první slovo ~1,3 s, → otázka 3,3–7,2 s (`CLAUDE.md`,
  aktuálně: aplikace → Pro vývojáře → Statistika zkoušek).
- Evaluace na **syntetických** datech: `docs/eval.md` (45/75 podvodů zastaveno, zbytek varován, 5 % falešných zastavení).
