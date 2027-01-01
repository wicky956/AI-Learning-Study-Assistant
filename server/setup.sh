#!/bin/bash
# Sets up the Learnstead server, or updates it. Run it in AWS CloudShell after "sam build", or from the ready-made zip.
#   setup.sh           a server for testing: accepts test builds and has no daily totals
#   setup.sh release   the server for the public app: accepts only the app from Google Play
set -euo pipefail
cd "$(dirname "$0")"

case "${1:-test}" in
  # The test server was made while the app was called ExamPace. With this name it keeps its address and its key.
  # No daily totals here: the prepaid credit of the test key is the limit. Every user still has the limits of src/limits.ts.
  test) name=exampace settings=(AllowTestBuilds=true)
    for what in Sets Exams Replies Paths Topics Tools; do settings+=("${what}PerDay=1000000" "Pro${what}PerDay=1000000"); done ;;
  release) name=learnstead settings=(AllowTestBuilds=false SetsPerDay=100 ExamsPerDay=50 RepliesPerDay=1000 PathsPerDay=50 TopicsPerDay=100 ToolsPerDay=200
    ProSetsPerDay=200 ProExamsPerDay=100 ProRepliesPerDay=2000 ProPathsPerDay=100 ProTopicsPerDay=200 ProToolsPerDay=400) ;;
  *) echo "Use: setup.sh [release]"; exit 1 ;;
esac

GOOGLE_NAME=/$name/google-service-account
GOOGLE_FILE=~/google-service-account.json
KEY_NAME=/$name/openai-api-key
export AWS_REGION="${AWS_REGION:?Run this in AWS CloudShell}" AWS_PAGER=""

echo "Setup: ${1:-test}, region: $AWS_REGION"
aws sts get-caller-identity --query Account --output text >/dev/null

is_saved() { aws ssm describe-parameters --parameter-filters "Key=Name,Values=$1" --query 'length(Parameters)' --output text; }

if [ "${1:-test}" = release ]; then
  if [ -f "$GOOGLE_FILE" ]; then
    aws ssm put-parameter --name "$GOOGLE_NAME" --type SecureString --overwrite --value "file://$GOOGLE_FILE" >/dev/null
    rm "$GOOGLE_FILE"
    echo "Google's key file is saved in Parameter Store and removed from CloudShell."
  elif [ "$(is_saved "$GOOGLE_NAME")" = 0 ]; then
    echo "First upload Google's key file to CloudShell as google-service-account.json. README.md says how to get it."
    exit 1
  fi
fi

read -rp "1/4  Email for AWS bill alerts: " alert_email
read -rp "2/4  Public contact email for the privacy policy: " contact_email

saved=$(is_saved "$KEY_NAME")
while true; do
  prompt="3/4  OpenAI API key (it stays invisible when you paste it): "
  if [ "$saved" != 0 ]; then prompt="3/4  New OpenAI API key, or only Enter to keep the saved one: "; fi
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

while true; do
  read -rp "4/4  Google sign-in client ID, or only Enter to leave it as it is: " client_id
  client_id=$(tr -d '[:space:]' <<<"$client_id")
  if [ -z "$client_id" ]; then break; fi
  if [[ "$client_id" == *.apps.googleusercontent.com ]]; then settings+=("GoogleClientId=$client_id"); break; fi
  echo "A client ID ends with .apps.googleusercontent.com. Try again."
done

echo "Creating the server. This takes a few minutes."
sam deploy --template-file .aws-sam/build/template.yaml --stack-name "$name" --region "$AWS_REGION" --resolve-s3 \
  --capabilities CAPABILITY_IAM --no-confirm-changeset --no-fail-on-empty-changeset \
  --parameter-overrides "AlertEmail=$alert_email" "ContactEmail=$contact_email" \
    "KeyFolder=$name" AndroidPackage=app.learnstead "${settings[@]}"

url=$(aws cloudformation describe-stacks --stack-name "$name" \
  --query "Stacks[0].Outputs[?OutputKey=='ServerUrl'].OutputValue" --output text)
echo
if curl -sf --retry 5 --retry-delay 3 --retry-all-errors "${url%/}/api/health"; then
  echo
  echo "DONE. The server works. Its address is not a secret:"
else
  echo "The server was created but does not answer yet. Its address:"
fi
echo "$url"
