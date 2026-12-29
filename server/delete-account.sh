#!/bin/bash
# Deletes the saved progress of someone who asks for it by email. Run it in AWS CloudShell of the server's account.
# Only do it when the request came from the same email address.
#   delete-account.sh            for the server of the public app
#   delete-account.sh test       for the test server
set -euo pipefail
case "${1:-release}" in release) name=learnstead ;; test) name=exampace ;; *) echo "Use: delete-account.sh [test]"; exit 1 ;; esac
export AWS_PAGER=""

output() { aws cloudformation describe-stacks --stack-name "$name" --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue" --output text; }
table=$(output AccountsTable)
bucket=$(output ProgressBucket)

read -rp "Email address of the Google account: " email
code=$(printf %s "$email" | tr -d '[:space:]' | tr '[:upper:]' '[:lower:]' | sha256sum | cut -d' ' -f1)
accounts=$(aws dynamodb scan --table-name "$table" --filter-expression "email = :email" \
  --expression-attribute-values "{\":email\":{\"S\":\"$code\"}}" --query 'Items[].id.S' --output text)
if [ -z "$accounts" ]; then echo "No saved progress belongs to this address."; exit 0; fi
for account in $accounts; do
  aws dynamodb delete-item --table-name "$table" --key "{\"id\":{\"S\":\"$account\"}}"
  aws s3api delete-object --bucket "$bucket" --key "$account"
done
echo "DONE. The saved progress is deleted."
