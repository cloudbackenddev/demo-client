#!/bin/bash

# This script regenerates the client certificate signed by the CA

echo "Regenerating client certificate signed by my-downstream-ca..."

# 1. Generate client private key
openssl genrsa -out client.key 2048

# 2. Create a certificate signing request (CSR) for the client
# Use MSYS_NO_PATHCONV to prevent Git Bash from converting the subject path
MSYS_NO_PATHCONV=1 openssl req -new -key client.key \
  -out client.csr \
  -subj "/CN=my-outbound-client"

# 3. Sign the CSR with the CA to create the client certificate
openssl x509 -req -in client.csr \
  -CA ca.crt \
  -CAkey ca.key \
  -CAcreateserial \
  -out client.crt \
  -days 1 \
  -sha256

# 4. Verify the certificate chain
echo ""
echo "Verifying client certificate..."
openssl verify -CAfile ca.crt client.crt

# 5. Display certificate details
echo ""
echo "Client certificate details:"
openssl x509 -in client.crt -text -noout | grep -E "(Issuer|Subject):"

# 6. Update certs.json with the new certificate
echo ""
echo "Updating certs.json..."

# Read and escape the certificates for JSON
CLIENT_CERT=$(cat client.crt | sed 's/$/\\n/' | tr -d '\n' | sed 's/\\n$//')
CLIENT_KEY=$(cat client.key | sed 's/$/\\n/' | tr -d '\n' | sed 's/\\n$//')
CA_CERT=$(cat ca.crt | sed 's/$/\\n/' | tr -d '\n' | sed 's/\\n$//')

# Create the JSON file
cat > certs.json <<EOF
{
  "certificate": "${CLIENT_CERT}",
  "private-key": "${CLIENT_KEY}",
  "ca-certificate": "${CA_CERT}"
}
EOF

echo "Done! Client certificate has been regenerated and certs.json updated."
echo ""
echo "The client certificate is now signed by: CN=my-downstream-ca"
