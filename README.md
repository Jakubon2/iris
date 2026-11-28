<p align="center">
  <img src="docs/readme/hero.jpg" alt="Iris – concept for Česká spořitelna" width="100%">
</p>

<h1 align="center">Iris, concept for Česká spořitelna</h1>

<p align="center">
  <b>Ťuknete. Podíváte se. Iris vám to řekne.</b><br>
  Hlasový strážce plateb pro chytré brýle – pro lidi, kterým čtení čísel účtů dělá potíže.
</p>

<p align="center">
  <a href="https://github.com/Jakubon2/iris/releases/download/iris-v42/iris-v42.apk"><b>⬇ Stáhnout aplikaci (APK, Android 10+)</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/Jakubon2/iris/releases/tag/iris-v42">Release v42</a>
  &nbsp;·&nbsp;
  <a href="docs/otazky-poroty.md">Otázky a odpovědi</a>
</p>

> **Hackathonový prototyp.** Nikdy se neplatí skutečné peníze – vždy platí demo banka s ukázkovými daty.

---

## Problém

<img src="docs/readme/persona.jpg" alt="Marie u kuchyňského stolu" width="100%">

Podle České bankovní asociace podvodníci od ledna do září 2026 útočili na 11,8 miliardy korun a klienti
přišli o víc než 2,2 miliardy. Na podvody, které Iris řeší – podvržený QR kód, falešnou fakturu, podvodnou
zprávu nebo „bezpečný účet“ – podle našeho výpočtu připadá **1,34 miliardy korun** (bez telefonátů falešných bankéřů). Na papíře podvod nepoznáte: jméno na faktuře může být pravé
a číslo účtu podvržené. Pro slabozraké a starší lidi je navíc každé opisování čísla účtu z dopisu do telefonu
dřina a riziko.

## Řešení

Uživatelka ťukne na nožičku brýlí a podívá se na složenku, fakturu nebo dopis – nebo se rovnou zeptá
„Kolik mám na účtu?“. Iris přečte platbu, ověří příjemce podle **historie plateb v bance** a česky to řekne do ucha.
Zaplatí se jen po „ano“ a **otisku prstu**. Podvržený QR kód Strážce zastaví dřív, než se cokoli zaplatí.

<p align="center">
  <img src="docs/readme/funkce.jpg" alt="Ověří příjemce, zkontroluje jméno, odhalí falešnou zprávu, odpoví na otázky" width="100%">
</p>

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/readme/telefon-zaplatit.jpg" width="240" alt="Známý příjemce – Zaplatit?"><br><sub><b>Scéna A</b> – známý příjemce: „Zaplatit?“</sub></td>
    <td align="center" width="33%"><img src="docs/readme/telefon-zastavila.jpg" width="240" alt="Platbu jsem zastavila"><br><sub><b>Scéna B</b> – podvržený QR na automatu: zastaveno</sub></td>
    <td align="center" width="33%"><img src="docs/readme/telefon-zaplaceno.jpg" width="240" alt="Platba odeslána"><br><sub>Po „ano“ a otisku prstu: odesláno</sub></td>
  </tr>
</table>

## Proč banka

<img src="docs/readme/data.jpg" alt="Meta má brýle. Google má telefon. Ale Česká spořitelna má data." width="100%">

Čtečky textu přečtou, co je na papíře – a to píše podvodník. Iris přidává, co ví **jen banka**:
platila jste tomuto účtu už někdy, nahlásili ho jiní klienti, je částka obvyklá, není to dvojí platba.

<img src="docs/readme/umi.jpg" alt="Co Iris umí" width="100%">

## Vyzkoušejte si to (i bez brýlí)

1. Stáhněte **[iris-v42.apk](https://github.com/Jakubon2/iris/releases/download/iris-v42/iris-v42.apk)**
   do telefonu s Androidem 10+ a nainstalujte (povolit instalaci z tohoto zdroje).
2. Projděte krátkého průvodce – každý krok jde přeskočit.
3. Na úvodní obrazovce klepněte na **Podívat se** a namiřte telefon na QR kód z našich rekvizit
   (`print/rekvizity.pdf`) – kamera vyfotí sama, jakmile kód uvidí.
4. Odpovězte „ano“ a přiložte prst. U podvrženého QR kódu Iris platbu zastaví a nabídne zavolat blízké osobě.

APK pro porotu sestavuje automaticky GitHub Actions ([`.github/workflows/porota-apk.yml`](.github/workflows/porota-apk.yml))
**bez přístupových klíčů**: platí demo banka a otázky na peníze se vyhodnocují pravidly přímo v telefonu.

## Jak to funguje

<img src="docs/readme/architektura.jpg" alt="Meta brýle → chytrý telefon → sandbox API ČS a AI; data z účtu nikdy do AI" width="100%">

| Část | Technologie |
|---|---|
| Brýle (fotka, ťuknutí) | Meta Ray-Ban, Meta Wearables Device Access Toolkit 1.1 |
| QR Platba a čtení faktur | Google ML Kit – offline v telefonu |
| Strážce (kontrola příjemce) | vlastní pravidla v Kotlinu: nahlášený účet, nesedící jméno, dvojí platba, neobvyklá částka, nový příjemce |
| Podvodné SMS a dopisy | LinkGuard (podvržené domény, zkracovače, nátlak, „bezpečný účet“) + **vlastní ML model** (logistická regrese nad znakovými n-gramy, 106 kB, offline) |
| Otázky na peníze | pravidla v telefonu; jen nejasné otázky převede jazykový model na záměr – **data z účtu do AI nikdy nejdou** |
| Hlas | Android rozpoznávání řeči a český hlas, potvrzení otiskem prstu (BiometricPrompt) |
| Banka | sandbox API České spořitelny (přihlášení, bankomaty, transparentní účty, kurzy) |
| Aplikace | Kotlin, Jetpack Compose, coroutines; čisté jádro `:core` bez Androidu s více než 380 automatickými testy |
