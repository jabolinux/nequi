#!/usr/bin/env bash
#
# End to end smoke test of the Franchises API with curl.
#
#   BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh
#
# It creates a franchise with two branches, exercises every endpoint, checks the
# error paths and prints the HTTP status of each call. Exits non zero if any
# expectation fails.

set -uo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
API="$BASE_URL/api/v1/franchises"
FAILURES=0
PASS=0

json() { python3 -c "import sys,json;print(json.load(sys.stdin)$1)"; }

# call METHOD EXPECTED_STATUS ENDPOINT [BODY]
call() {
  local method="$1" expected="$2" endpoint="$3" body="${4:-}"
  local output status
  if [[ -n "$body" ]]; then
    output=$(curl -sS -X "$method" "$endpoint" -H 'Content-Type: application/json' -d "$body" \
      -w '\n%{http_code}')
  else
    output=$(curl -sS -X "$method" "$endpoint" -w '\n%{http_code}')
  fi
  status="${output##*$'\n'}"
  local payload="${output%$'\n'*}"
  if [[ "$status" == "$expected" ]]; then
    PASS=$((PASS + 1))
    printf '  ok   %-6s %-3s %s\n' "$method" "$status" "${endpoint#"$BASE_URL"}"
  else
    FAILURES=$((FAILURES + 1))
    printf '  FAIL %-6s %-3s (expected %s) %s\n' "$method" "$status" "$expected" "${endpoint#"$BASE_URL"}"
  fi
  RESPONSE="$payload"
  [[ -n "${VERBOSE:-}" ]] && printf '       %s\n' "$payload"
}

echo "Franchises API smoke test against $BASE_URL"
echo "----------------------------------------------------------------"

echo "health"
call GET 200 "$BASE_URL/actuator/health"

echo "criterion 2 - create franchise"
call POST 201 "$API" '{"name":"Nequi Antioquia"}'
FRANCHISE_ID=$(echo "$RESPONSE" | json "['id']")
echo "       franchiseId=$FRANCHISE_ID"

echo "criterion 3 - add branches"
call POST 201 "$API/$FRANCHISE_ID/branches" '{"name":"Centro"}'
CENTRO_ID=$(echo "$RESPONSE" | json "['id']")
call POST 201 "$API/$FRANCHISE_ID/branches" '{"name":"Nordoccidente"}'
NORTH_ID=$(echo "$RESPONSE" | json "['id']")
echo "       branchId(Centro)=$CENTRO_ID branchId(Nordoccidente)=$NORTH_ID"

echo "criterion 4 - add products"
call POST 201 "$API/$FRANCHISE_ID/branches/$CENTRO_ID/products" '{"name":"Gaseosa","stock":40}'
GASEOSA_ID=$(echo "$RESPONSE" | json "['id']")
call POST 201 "$API/$FRANCHISE_ID/branches/$CENTRO_ID/products" '{"name":"Raspadita","stock":12}'
RASPADITA_ID=$(echo "$RESPONSE" | json "['id']")
call POST 201 "$API/$FRANCHISE_ID/branches/$NORTH_ID/products" '{"name":"Cafe","stock":7}'
call POST 201 "$API/$FRANCHISE_ID/branches/$NORTH_ID/products" '{"name":"Empanada","stock":7}'

echo "criterion 7 - top stock per branch"
call GET 200 "$API/$FRANCHISE_ID/top-stock-per-branch"
echo "       $RESPONSE"
TOP_BRANCH=$(echo "$RESPONSE" | json "[0]['branchName']")
TOP_PRODUCT=$(echo "$RESPONSE" | json "[0]['productName']")
[[ "$TOP_BRANCH" == "Centro" && "$TOP_PRODUCT" == "Gaseosa" ]] \
  && { echo "       ok   winner is Gaseosa(40) in Centro"; PASS=$((PASS + 1)); } \
  || { echo "       FAIL unexpected winner: $TOP_BRANCH/$TOP_PRODUCT"; FAILURES=$((FAILURES + 1)); }

echo "criterion 6 - update stock"
call PUT 200 "$API/$FRANCHISE_ID/branches/$CENTRO_ID/products/$GASEOSA_ID/stock" '{"stock":5}'
call GET 200 "$API/$FRANCHISE_ID/top-stock-per-branch"
NEW_WINNER=$(echo "$RESPONSE" | json "[0]['productName']")
[[ "$NEW_WINNER" == "Raspadita" ]] \
  && { echo "       ok   report follows the new stock (Raspadita)"; PASS=$((PASS + 1)); } \
  || { echo "       FAIL report still says $NEW_WINNER"; FAILURES=$((FAILURES + 1)); }

echo "extras - rename franchise, branch and product"
call PUT 200 "$API/$FRANCHISE_ID" '{"name":"Nequi EAFIT"}'
call PUT 200 "$API/$FRANCHISE_ID/branches/$NORTH_ID" '{"name":"Itagui"}'
call PUT 200 "$API/$FRANCHISE_ID/branches/$CENTRO_ID/products/$GASEOSA_ID" '{"name":"Gaseosa Grande"}'

echo "reads"
call GET 200 "$API"
call GET 200 "$API/$FRANCHISE_ID"
call GET 200 "$API/$FRANCHISE_ID/branches"
call GET 200 "$API/$FRANCHISE_ID/branches/$CENTRO_ID/products"

echo "criterion 5 - delete product"
call DELETE 204 "$API/$FRANCHISE_ID/branches/$CENTRO_ID/products/$RASPADITA_ID"
call GET 200 "$API/$FRANCHISE_ID/branches/$CENTRO_ID/products"
echo "       remaining: $RESPONSE"

echo "error paths"
call GET 404 "$API/00000000-0000-0000-0000-000000000000"
call POST 404 "$API/00000000-0000-0000-0000-000000000000/branches" '{"name":"Centro"}'
call POST 409 "$API/$FRANCHISE_ID/branches" '{"name":"centro"}'
call POST 400 "$API" '{"name":""}'
call POST 400 "$API/$FRANCHISE_ID/branches/$CENTRO_ID/products" '{"name":"Negra","stock":-1}'
call PUT 404 "$API/$FRANCHISE_ID/branches/$CENTRO_ID/products/00000000-0000-0000-0000-000000000000/stock" '{"stock":1}'

echo "cleanup"
call DELETE 204 "$API/$FRANCHISE_ID"
call GET 404 "$API/$FRANCHISE_ID"

echo "----------------------------------------------------------------"
echo "passed: $PASS  failed: $FAILURES"
[[ "$FAILURES" -eq 0 ]] || exit 1
