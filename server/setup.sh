#!/bin/bash
# Sets up the ExamPace server, or updates it. Run it in AWS CloudShell after "sam build", or from the ready-made zip.
set -euo pipefail
cd "$(dirname "$0")"

KEY_NAME=/exampace/openai-api-key
export AWS_REGION="${AWS_REGION:?Run this in AWS CloudShell}" AWS_PAGER=""

echo "Region: $AWS_REGION"
aws sts get-caller-identity --query Account --output text >/dev/null

read -rp "1/3  Email for AWS bill alerts: " alert_email
read -rp "2/3  Public contact email for the privacy policy: " contact_email

saved=$(aws ssm describe-parameters --parameter-filters "Key=Name,Values=$KEY_NAME" --query 'length(Parameters)' --output text)
while true; do
  prompt="3/3  OpenAI API key (it stays invisible when you paste it): "
  if [ "$saved" != 0 ]; then prompt="3/3  New OpenAI API key, or only Enter to keep the saved one: "; fi
  read -rsp "$prompt" key; echo
  key=$(tr -d '[:space:]' <<<"$key")
  if [ -z "$key" ] && [ "$saved" != 0 ]; then break; fi
  # The key goes through standard input, so it is not part of a command.
  status=$(printf 'header = "Authorization: Bearer %s"\n' "$key" |
    curl -s -o /dev/null -w '%{http_code}' -K - https://api.openai.com/v1/models || true)
  if [ "$status" = 200 ] || [ "$status" = 403 ]; then # 403: a key that may not list models can still be a good one.
    aws ssm put-parameter --name "$KEY_NAME" --type SecureString --overwrite \
      --value file://<(printf %s "$key") >/dev/null
    echo "The key is saved in Parameter Store."
    break
  fi
  echo "OpenAI did not accept this key (answer $status). Try again."
done
unset key

echo "Creating the server. This takes a few minutes."
sam deploy --template-file .aws-sam/build/template.yaml --stack-name exampace --region "$AWS_REGION" --resolve-s3 \
  --capabilities CAPABILITY_IAM --no-confirm-changeset --no-fail-on-empty-changeset \
  --parameter-overrides "AlertEmail=$alert_email" "ContactEmail=$contact_email" \
  AllowTestBuilds=true SetsPerDay=30 ExamsPerDay=15 RepliesPerDay=200

url=$(aws cloudformation describe-stacks --stack-name exampace \
  --query "Stacks[0].Outputs[?OutputKey=='ServerUrl'].OutputValue" --output text)
echo
if curl -sf --retry 5 --retry-delay 3 --retry-all-errors "${url%/}/api/health"; then
  echo
  echo "DONE. The server works. Its address is not a secret:"
else
  echo "The server was created but does not answer yet. Its address:"
fi
echo "$url"
