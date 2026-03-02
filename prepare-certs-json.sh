#!/usr/bin/env bash

set -euo pipefail

# === Configuration ===
CERT_FILE="client.crt"
KEY_FILE="client.key"
CA_FILE="ca.crt"
OUTPUT_JSON="certs.json"

# Check if all files exist
for file in "$CERT_FILE" "$KEY_FILE" "$CA_FILE"; do
    if [[ ! -f "$file" ]]; then
        echo "Error: File not found: $file"
        exit 1
    fi
done

# Read files as single strings, escaping for JSON (backslashes, quotes, and newlines)
CERT_CONTENT=$(cat "$CERT_FILE" | sed ':a;N;$!ba;s/\n/\\n/g' | sed 's/\\/\\\\/g; s/"/\\"/g')
KEY_CONTENT=$(cat "$KEY_FILE" | sed ':a;N;$!ba;s/\n/\\n/g' | sed 's/\\/\\\\/g; s/"/\\"/g')
CA_CONTENT=$(cat "$CA_FILE" | sed ':a;N;$!ba;s/\n/\\n/g' | sed 's/\\/\\\\/g; s/"/\\"/g')

# Create JSON (using printf for clean control over output)
printf '{\n' > "$OUTPUT_JSON"
printf '  "certificate": "%s",\n' "$CERT_CONTENT" >> "$OUTPUT_JSON"
printf '  "private-key": "%s",\n' "$KEY_CONTENT" >> "$OUTPUT_JSON"
printf '  "ca-certificate": "%s"\n' "$CA_CONTENT" >> "$OUTPUT_JSON"
printf '}\n' >> "$OUTPUT_JSON"

echo "Created $OUTPUT_JSON successfully."
echo "Next step: vault kv put secret/outbound-client @$OUTPUT_JSON"
echo ""
echo "Verify content:"
echo "vault kv get -format=json secret/outbound-client | jq .data.data"