#!/usr/bin/env bash
# Generate strong secrets for a Canary production .env.
#
#   ./scripts/gen-secrets.sh
#
# Prints values you paste into .env. Each is 32+ bytes of CSPRNG entropy,
# base64-encoded. Run once per environment; store them somewhere safe (a
# password manager), because rotating CRYPTO_MASTER_KEY later means existing
# encrypted webhook secrets must be re-issued.

set -euo pipefail

gen() { openssl rand -base64 36 | tr -d '\n/+=' | head -c 44; }

echo "# Paste these into your .env (values shown once):"
echo "DB_PASSWORD=$(gen)"
echo "JWT_SECRET=$(gen)"
echo "CRYPTO_MASTER_KEY=$(gen)"
echo
echo "# Generated $(date -u +%Y-%m-%dT%H:%M:%SZ). Store them in a password manager."
