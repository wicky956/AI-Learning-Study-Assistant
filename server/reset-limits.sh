#!/bin/bash
# Sets every count on the TEST server back to zero: the daily totals and what each phone and account has used.
# Run it in AWS CloudShell of the test account. It never touches the server of the public app or saved progress.
set -euo pipefail
export AWS_PAGER=""
table=$(aws cloudformation describe-stack-resource --stack-name exampace --logical-resource-id Usage \
  --query StackResourceDetail.PhysicalResourceId --output text)
aws dynamodb scan --table-name "$table" --query 'Items[].[id.S]' --output text | grep -v '^None$' |
  xargs -r -P 8 -I ID aws dynamodb delete-item --table-name "$table" --key '{"id":{"S":"ID"}}' || true
left=$(aws dynamodb scan --table-name "$table" --select COUNT --query Count --output text)
if [ "$left" = 0 ]; then echo "DONE. All limits of the test server start again."; else echo "$left counts are left. Run it again."; fi
