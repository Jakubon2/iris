# ČS sandbox – Premium Accounts API v3

Data účtu pro dotazy „Kolik mám na účtu?“ a „Kolik jsem utratila?“. Klient je
`app/src/main/java/cz/druheoci/bank/csas/CsasAccountData.kt` (implementuje `AccountData` z `:core`).
Banka pro platby zůstává vždy falešná, z ČS se jen čte.

## Co tu je

| Soubor | Obsah |
|---|---|
| `accounts-v3-openapi.yaml` | OpenAPI specifikace Accounts API v3 (stažená z developers.erstegroup.com) |
| `idp-openapi.yaml` | OpenAPI specifikace OAuth2 IDP |
| `samples/*.json` | ukázkové odpovědi ze specifikace (na nich je otestované parsování `CsasJson`) |
| `get_token.sh` | získání access tokenu (implicit / code / refresh) a ověření voláním API |

## Postup (asi 15 minut, jednou)

1. **Registrace:** <https://developers.erstegroup.com> → Sign up → přihlásit se.
2. **Aplikace:** vytvoř aplikaci, banka **Česká spořitelna**, přidej API **Premium – Accounts API v3**,
   prostředí **Sandbox**.
3. **Redirect URI:** zaregistruj např. `https://www.example.com` (stačí na ruční zkopírování tokenu z adresy).
4. Z portálu si opiš: **API key** (WEB-API-key), **Client ID**, případně **Client secret**.
5. **Token – nejrychlejší cesta (implicit grant, bez client secret):**
   ```bash
   export CSAS_CLIENT_ID=… CSAS_REDIRECT_URI=https://www.example.com
   ./tools/csas/get_token.sh implicit
   ```
   Otevři vypsanou URL, přihlas se v sandboxu a po přesměrování zkopíruj z adresy `access_token=…`.
   (Code grant s refresh tokenem: `get_token.sh code` → `get_token.sh exchange <code>`.)
6. **Ověření:**
   ```bash
   CSAS_API_KEY=… ./tools/csas/get_token.sh verify <access_token>
   ```
   Čekej `HTTP 200` a JSON se seznamem účtů.
7. **Do aplikace:** do `local.properties` v kořeni projektu (je v `.gitignore`, nikdy necommitovat):
   ```properties
   csas.apiKey=<WEB-API-key>
   csas.accessToken=<access_token>
   csas.sandbox=true
   ```
   Pak `./gradlew installDebug`. Hodnoty se do aplikace dostanou přes `BuildConfig.CSAS_API_KEY`,
   `BuildConfig.CSAS_ACCESS_TOKEN`, `BuildConfig.CSAS_SANDBOX`.

## Endpointy a schéma (z `accounts-v3-openapi.yaml`)

Sandbox: `https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v3/accounts`
Produkce: `https://www.csas.cz/webapi/api/v3/accounts`
Hlavičky: `WEB-API-key: <klíč>` (povinná) a `Authorization: Bearer <access_token>`.

| Volání | Klíčová pole |
|---|---|
| `GET /my/accounts?size&page` | `accounts[].id`, `identification.iban`, `currency`, `nameI18N`; stránkování `pageNumber`, `pageCount`, `pageSize`, `nextPage` |
| `GET /my/accounts/{id}/balance` | `balances[].type.codeOrProprietary.code` = **`CLAV`** (disponibilní) / `CLBD` (účetní), `amount.value` (absolutní), `creditDebitIndicator` `DBIT` = záporný zůstatek |
| `GET /my/accounts/{id}/transactions?fromDate&toDate&size&page` | datumy `yyyy-MM-dd` (UTC), `size` max 200, max 10 000 záznamů; `amount.value` je absolutní, znaménko z `creditDebitIndicator` (`DBIT` = odchozí); `bookingDate.date`; protistrana `entryDetails.transactionDetails.relatedParties.creditor.name` (odchozí) / `debtor.name` (příchozí); `additionalTransactionInformation` (typ, např. „Tuzemská odchozí úhrada“) |

OAuth2 IDP sandbox: `https://webapi.developers.erstegroup.com/api/csas/sandbox/v1/sandbox-idp`
(produkce `https://bezpecnost.csas.cz/api/psd2/fl/oidc/v1`).

- `GET /auth?client_id&redirect_uri&response_type=code|token&state&access_type=offline&scope`
  – `token` = implicit (access_token rovnou v přesměrování), `code` = code grant.
- `POST /token` (`application/x-www-form-urlencoded`): `grant_type=authorization_code`, `code`, `client_id`,
  `client_secret`, `redirect_uri` → `access_token`, `refresh_token`, `expires_in`, `scope`.
  `grant_type=refresh_token` → nový access_token (refresh token platí až 180 dní).

## Ověřeno (25. 11. 2026, bez klíče)

- `GET …/sandbox/v3/accounts/my/accounts` bez hlavičky → `412 {"error":"KEY_MISSING"}`.
- `CsasAccountData` s vymyšleným klíčem → `412 KEY_NOT_FOUND` (URL i hlavička `WEB-API-key` sedí).
- `POST …/sandbox-idp/token` bez parametrů → `500` (IDP běží, chce platné parametry).
- `GET …/sandbox-idp/auth` s vymyšleným client_id → `500` (neznámý klient; s pravým client_id má přesměrovat na přihlášení).
- Parsování (`CsasJson`) otestováno na JVM s `org.json` nad ukázkami ze specifikace (6/6): účty, zůstatek
  `DBIT` → záporný, preference `CLAV`, transakce příchozí/odchozí, protistrana, haléře přes `BigDecimal`.

**Neověřeno (potřebuje klíč + token):** skutečné odpovědi sandboxu, přihlašovací stránka sandbox IDP
(testovací uživatel), jaké transakce a zůstatek sandbox vrací.

## Poznámky

- Sandbox vrací jen **statická data** – na „Kolik jsem utratila za jídlo“ nemusí mít vhodné transakce.
  Proto má aplikace vedle `CsasAccountData` i demo data a v pitchi říkáme, odkud data jsou (`sourceLabel`).
- Premium API jsou pro **osobní účty fyzických osob zdarma** a bez licence ČNB (PSD2 API licenci potřebují).
- Odpovědi se v aplikaci cachují 60 s. Logují se jen cesty a HTTP status, nikdy těla odpovědí.
