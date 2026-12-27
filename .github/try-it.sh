#!/bin/sh
# One exchange against the installed service, from asking for the price to finding the money in the wallet.
set -eu
url=http://localhost:8090
post() { curl --silent --show-error --fail-with-body "$url$1" --header 'Content-Type: application/json' --data "$2"; }

customer=$(post /demo/customers '{}' | jq -r .id)
quote=$(post /quotes "{\"customer\": \"$customer\", \"amount\": \"100\", \"sell\": \"EUR\", \"buy\": \"JPY\"}")
echo "$quote"
id=$(echo "$quote" | jq -r .id)
post "/quotes/$id/acceptance" '{}' >/dev/null
post "/quotes/$id/acceptance" '{}' >/dev/null
wallets=$(curl --silent --fail "$url/customers/$customer/wallets")
echo "$wallets"
test "$(echo "$wallets" | jq -r .EUR)" = 900.00
test "$(echo "$wallets" | jq -r .JPY)" = "$(echo "$quote" | jq -r .gets)"
