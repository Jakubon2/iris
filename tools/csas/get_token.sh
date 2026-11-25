#!/usr/bin/env bash
# Získání OAuth2 access tokenu pro ČS sandbox (Premium Accounts API v3).
#
# Dva způsoby (podle IDP specifikace, tools/csas/idp-openapi.yaml):
#
#   ./get_token.sh implicit     – NEJRYCHLEJŠÍ: bez client_secret. Vypíše URL, otevřeš ji v prohlížeči,
#                                 přihlásíš se v sandboxu a access_token zkopíruješ z adresy, kam tě to přesměruje.
#   ./get_token.sh code         – vypíše URL pro code grant; po přihlášení zkopíruj `code` z adresy a pak:
#   ./get_token.sh exchange CODE – vymění code za access_token + refresh_token (potřebuje CSAS_CLIENT_SECRET).
#   ./get_token.sh refresh RT    – nový access_token z refresh tokenu (platí až 180 dní).
#
# Proměnné prostředí (hodnoty z developers.erstegroup.com → tvoje aplikace → sandbox):
#   CSAS_CLIENT_ID       OAuth2 Client ID
#   CSAS_CLIENT_SECRET   OAuth2 Client secret (jen pro exchange/refresh)
#   CSAS_REDIRECT_URI    redirect URI zaregistrovaná v portálu (např. https://www.example.com)
#   CSAS_API_KEY         WEB-API-key (jen pro závěrečné ověření voláním API)
#
# Tajné hodnoty nikdy necommituj. Výsledek patří do local.properties (je v .gitignore):
#   csas.apiKey=<WEB-API-key>
#   csas.accessToken=<access_token>
#   csas.sandbox=true
set -euo pipefail

IDP="https://webapi.developers.erstegroup.com/api/csas/sandbox/v1/sandbox-idp"
API="https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v3/accounts"

need() { [[ -n "${!1:-}" ]] || { echo "Chybí proměnná $1 (viz hlavička skriptu)." >&2; exit 1; }; }
urlenc() { python3 -c 'import sys,urllib.parse;print(urllib.parse.quote(sys.argv[1],safe=""))' "$1"; }

auth_url() {
  need CSAS_CLIENT_ID; need CSAS_REDIRECT_URI
  local type="$1"
  # access_type=offline (refresh token) jde jen s response_type=code, s implicit tokem ho sandbox odmítne.
  local extra=""; [[ "$type" == "code" ]] && extra="&access_type=offline"
  echo "${IDP}/auth?client_id=$(urlenc "$CSAS_CLIENT_ID")&redirect_uri=$(urlenc "$CSAS_REDIRECT_URI")&response_type=${type}${extra}&state=druheoci"
}

verify() {
  local token="$1"
  if [[ -z "${CSAS_API_KEY:-}" ]]; then
    echo "Pro ověření nastav CSAS_API_KEY a spusť znovu: ./get_token.sh verify <access_token>"
    return
  fi
  echo "Ověřuji GET /my/accounts …"
  curl -sS -w "\nHTTP %{http_code}\n" "${API}/my/accounts" \
    -H "WEB-API-key: ${CSAS_API_KEY}" -H "Authorization: Bearer ${token}" -H "Accept: application/json" | head -c 1500
  echo
}

print_result() {
  local json="$1"
  local at rt
  at=$(python3 -c 'import sys,json;print(json.load(sys.stdin).get("access_token",""))' <<<"$json")
  rt=$(python3 -c 'import sys,json;print(json.load(sys.stdin).get("refresh_token",""))' <<<"$json")
  if [[ -z "$at" ]]; then echo "Token nepřišel. Odpověď IDP:" >&2; echo "$json" >&2; exit 1; fi
  echo
  echo "Do local.properties (kořen projektu) přidej:"
  echo "  csas.apiKey=\${CSAS_API_KEY}"
  echo "  csas.accessToken=${at}"
  echo "  csas.sandbox=true"
  [[ -n "$rt" ]] && echo "Refresh token (schovej si ho, ne do gitu): ${rt}"
  verify "$at"
}

case "${1:-}" in
  implicit)
    echo "1) Otevři v prohlížeči a přihlas se v sandboxu:"
    auth_url token
    echo
    echo "2) Po přesměrování zkopíruj z adresy hodnotu access_token=… (do znaku &)."
    echo "3) Ověř: CSAS_API_KEY=… ./get_token.sh verify <access_token>"
    ;;
  code)
    echo "1) Otevři v prohlížeči a přihlas se v sandboxu:"
    auth_url code
    echo
    echo "2) Po přesměrování zkopíruj z adresy hodnotu code=… a spusť: ./get_token.sh exchange <code>"
    ;;
  exchange)
    need CSAS_CLIENT_ID; need CSAS_CLIENT_SECRET; need CSAS_REDIRECT_URI
    code="${2:?Použití: ./get_token.sh exchange <code>}"
    json=$(curl -sS -X POST "${IDP}/token" -H "Content-Type: application/x-www-form-urlencoded" \
      --data-urlencode "grant_type=authorization_code" \
      --data-urlencode "code=${code}" \
      --data-urlencode "client_id=${CSAS_CLIENT_ID}" \
      --data-urlencode "client_secret=${CSAS_CLIENT_SECRET}" \
      --data-urlencode "redirect_uri=${CSAS_REDIRECT_URI}")
    print_result "$json"
    ;;
  refresh)
    need CSAS_CLIENT_ID; need CSAS_CLIENT_SECRET
    rt="${2:?Použití: ./get_token.sh refresh <refresh_token>}"
    json=$(curl -sS -X POST "${IDP}/token" -H "Content-Type: application/x-www-form-urlencoded" \
      --data-urlencode "grant_type=refresh_token" \
      --data-urlencode "refresh_token=${rt}" \
      --data-urlencode "client_id=${CSAS_CLIENT_ID}" \
      --data-urlencode "client_secret=${CSAS_CLIENT_SECRET}")
    print_result "$json"
    ;;
  verify)
    verify "${2:?Použití: ./get_token.sh verify <access_token>}"
    ;;
  *)
    sed -n '2,22p' "$0"
    exit 1
    ;;
esac
