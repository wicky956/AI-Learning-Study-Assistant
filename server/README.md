# ExamPace server

Makes study sets for the Android app. It keeps the AI key off the phone, limits how many sets each phone can make, and accepts only the app from Google Play. It stores counts only, never study material.

## Settings

| Name | Default | Meaning |
|---|---|---|
| `OPENAI_API_KEY` | none | AI key, from Secret Manager |
| `OPENAI_MODEL` | `gpt-6-luna` | AI model |
| `SETS_PER_MONTH` | `3` | Free sets for each phone in a calendar month (UTC) |
| `SETS_PER_DAY_TOTAL` | `100` | Attempts from all phones together in a day. This caps the AI bill |
| `INTEGRITY_CHECK` | on | `off` accepts test builds that are not from Google Play |
| `ANDROID_PACKAGE` | `app.exampace` | App the integrity check accepts |

Settings can change at any time without an app update.

## First setup

Run these in [Cloud Shell](https://shell.cloud.google.com), in this folder, with a project that has billing turned on. Replace `YOUR_PROJECT`.

```sh
gcloud config set project YOUR_PROJECT
gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com \
  secretmanager.googleapis.com firestore.googleapis.com playintegrity.googleapis.com

PROJECT=$(gcloud config get-value project)
NUMBER=$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')
SERVER="exampace-server@$PROJECT.iam.gserviceaccount.com"

gcloud firestore databases create --location=us-central1
gcloud firestore fields ttls update expiresAt --collection-group=usage --enable-ttl --async

gcloud iam service-accounts create exampace-server
gcloud projects add-iam-policy-binding "$PROJECT" --member="serviceAccount:$SERVER" --role=roles/datastore.user --condition=None
gcloud projects add-iam-policy-binding "$PROJECT" --member="serviceAccount:$NUMBER-compute@developer.gserviceaccount.com" \
  --role=roles/run.builder --condition=None

# Paste the AI key when it waits, then press Enter. The key is not shown and not saved in the shell history.
read -rs KEY && printf %s "$KEY" | gcloud secrets create openai-api-key --data-file=- && unset KEY
gcloud secrets add-iam-policy-binding openai-api-key --member="serviceAccount:$SERVER" --role=roles/secretmanager.secretAccessor
```

## Deploy

The integrity check is off here so that test builds work. The daily total of 30 keeps the AI bill small meanwhile.

```sh
gcloud run deploy exampace-server --source . --region us-central1 --allow-unauthenticated \
  --service-account "exampace-server@$(gcloud config get-value project).iam.gserviceaccount.com" \
  --set-secrets OPENAI_API_KEY=openai-api-key:1 --max-instances 3 --timeout 120 \
  --set-env-vars INTEGRITY_CHECK=off,SETS_PER_DAY_TOTAL=30
```

Put the address it prints in `exampace.serverUrl` in `../android/gradle.properties`.

## Before the public launch

1. In Play Console, link this Google Cloud project under the Play Integrity API.
2. Put the project number in `exampace.cloudProjectNumber` in `../android/gradle.properties`.
3. Turn the check on: `gcloud run services update exampace-server --region us-central1 --update-env-vars INTEGRITY_CHECK=on,SETS_PER_DAY_TOTAL=100`

## Tests

```sh
npm ci
npm run check
npm test
```

The limits test runs only when `FIRESTORE_EMULATOR_HOST` points to a [Firestore emulator](https://docs.cloud.google.com/firestore/native/docs/emulator).
