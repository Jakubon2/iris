# ČS Premium Payments API v1 – poznámky k implementaci (`CsasBank`)

## Proč tu není `payments-v1-openapi.yaml`

Portál developers.erstegroup.com načítá dokumentaci přes GraphQL na `webapi.developers.erstegroup.com`
s vlastní hlavičkou `WEB-API-key`. Ve vývojovém cloudovém kontejneru proxy na tomto hostu doplňuje
**náš** sandboxový klíč, který přepíše klíč portálu → GraphQL vrací `403 KEY_UNAUTHORIZED` a spec
nejde stáhnout (stejný důvod, proč z kontejneru selhává i sandbox IDP `/auth`). Na Macu v prohlížeči
to funguje: stránka API → tlačítko **YAML** → uložit sem jako `payments-v1-openapi.yaml`
a porovnat s tvarem níže.

## Ověřeno z kontejneru

- Base sandbox `https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v1/payments`
- `GET /my/accounts`, `POST /my/payments`, `POST /my/payments/balanceCheck` bez tokenu →
  `403 {"errors":[{"error":"TOKEN_MISSING"}]}` → URL i API klíč sedí, chybí jen přihlášení.

## Tvar požadavků (Český standard pro open banking, ČBA – NEOVĚŘENO proti spec ČS)

`POST /my/payments` (domácí platba):

```json
{
  "paymentIdentification": { "instructionIdentification": "<uuid bez pomlček, max 35>", "endToEndIdentification": "<VS>" },
  "paymentTypeInformation": { "instructionPriority": "NORM" },
  "amount": { "instructedAmount": { "value": 1249.00, "currency": "CZK" } },
  "requestedExecutionDate": "2026-11-25",
  "debtorAccount": { "identification": { "iban": "CZ12…" }, "currency": "CZK" },
  "creditorAccount": { "identification": { "iban": "CZ07…" } },
  "creditor": { "name": "O2" },
  "remittanceInformation": {
    "unstructured": "Vyúčtování listopad",
    "structured": { "creditorReferenceInformation": { "reference": ["VS:2611", "SS:…", "KS:…"] } }
  }
}
```

Odpověď: hledá se `signId` a `hash` kdekoli v JSON (očekávané `signInfo.signId`, `signInfo.state`).

Podpis: `GET /my/payments/federate/sign/{signId}/hash/{hash}` → URL (klíče `signingUrl` / `url` /
`authorizationUrl` / `href`…) a `pollId` → URL se otevře ve WebView („Potvrďte platbu v Georgi“) →
`GET /my/payments/sign/poll/{pollId}` každé 2 s, max 90 s; stav `DONE/COMPLETED/SIGNED/ACSC…` = zaplaceno,
`REJECT/CANCEL/FAIL/RJCT/EXPIRED` = odmítnuto. Pak volitelně `GET /my/payments/{signId}/status`.

`POST /my/payments/balanceCheck`:

```json
{
  "exchangeIdentification": "<uuid>",
  "debtorAccount": { "identification": { "iban": "CZ12…" }, "currency": "CZK" },
  "transactionDetails": { "instructedAmount": { "value": 1249.00, "currency": "CZK" } }
}
```

Odpověď: `response` = `APPR` (dost peněz) / `DECL` (nedostatek); jinak se pokračuje bez kontroly.

## Bezpečnost dema

- Dokud se neukáže podpis, každá chyba API → `FakeBank` (log „ČS platba selhala → FakeBank“).
- Po zobrazení podpisu se už nefallbackuje (dvojí platba) – výsledek je „Platba nebyla potvrzena“.
- Do logu jde jen metoda, cesta bez identifikátorů a HTTP status.

## Ověření na Macu (po přihlášení, viz README.md v této složce)

```bash
curl -s -X POST https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v1/payments/my/payments/balanceCheck \
  -H "WEB-API-key: $CSAS_API_KEY" -H "Authorization: Bearer $ACCESS_TOKEN" -H "Content-Type: application/json" \
  -d '{"exchangeIdentification":"test1","debtorAccount":{"identification":{"iban":"CZ1208000000000259459101"},"currency":"CZK"},"transactionDetails":{"instructedAmount":{"value":1249.00,"currency":"CZK"}}}'
```

Když sandbox vrátí `400 FIELD_MISSING`/`FIELD_INVALID`, pole v `scope` chyby ukazuje, co upravit
v `CsasBank.paymentBody` / `hasFunds`.
