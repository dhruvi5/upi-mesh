#!/usr/bin/env bash
# Walks through the whole flow with curl. Start the app first: ./mvnw spring-boot:run
set -euo pipefail
BASE=${BASE:-http://localhost:8080}
j() { if command -v jq >/dev/null; then jq "$@"; else cat; fi; }

echo "== Reset =="
curl -s -X POST "$BASE/api/mesh/reset" | j .

echo; echo "== Balances before =="
curl -s "$BASE/api/accounts" | j -c '.[] | {vpa, balance}'

echo; echo "== Alice's phone (offline) creates a Rs 500 payment to Bob =="
curl -s -X POST "$BASE/api/mesh/inject" -H 'Content-Type: application/json' \
  -d '{"deviceId":"phone-alice","senderVpa":"alice@upi","receiverVpa":"bob@upi","amount":500}' | j '{packetId, ttl, ciphertext: (.ciphertext[0:40] + "...")}'

echo; echo "== Gossip: packet spreads to every nearby phone, including 3 bridges =="
curl -s -X POST "$BASE/api/mesh/gossip" | j .

echo; echo "== All 3 bridges get internet and upload at the same moment =="
curl -s -X POST "$BASE/api/mesh/flush" | j -c '.[] | {outcome, message}'

echo; echo "== Balances after (moved exactly once) =="
curl -s "$BASE/api/accounts" | j -c '.[] | {vpa, balance}'

echo; echo "== Ledger =="
curl -s "$BASE/api/transactions" | j -c '.[] | {id, senderVpa, receiverVpa, amount, status, bridgeDeviceId}'
