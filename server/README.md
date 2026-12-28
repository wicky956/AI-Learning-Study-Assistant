# ExamPace server

Makes study sets and practice exams for the Android app and answers its tutor questions. It keeps the AI key off the phone, checks Pro purchases with Google Play, limits use, and accepts only the app from Google Play. It stores counts and the questions students report, never study material.

It runs on AWS: one Lambda function with its own HTTPS address, and two DynamoDB tables. The keys are in Parameter Store. `template.yaml` describes all of it and lists the settings. The free and Pro limits are in `src/limits.ts`.

## First setup

Open [CloudShell](https://console.aws.amazon.com/cloudshell/home?region=us-east-1) in AWS, get this repository there, and go to this folder.

Save the AI key. Paste it when the command waits, then press Enter. It is not shown and not saved in the history.

```sh
export AWS_REGION=us-east-1
read -rs KEY && aws ssm put-parameter --name /exampace/openai-api-key --type SecureString --value "$KEY"; unset KEY
```

## Deploy

`AlertEmail` gets the bill alerts. `ContactEmail` is public: it is in the privacy policy at `ServerUrl` followed by `privacy`. Test builds are allowed here, and the low daily totals keep the AI bill small meanwhile.

```sh
npm ci
PATH="$PWD/node_modules/.bin:$PATH" sam build
sam deploy --stack-name exampace --region us-east-1 --resolve-s3 --capabilities CAPABILITY_IAM \
  --parameter-overrides AlertEmail=YOU@EXAMPLE.COM ContactEmail=HELP@EXAMPLE.COM \
  AllowTestBuilds=true SetsPerDay=30 ExamsPerDay=15 RepliesPerDay=200
```

It prints `ServerUrl`. Check that `ServerUrl` followed by `api/health` answers `{"ok":true}`, then put the address in `exampace.serverUrl` in `../android/gradle.properties`.

To change a setting later, run the last command again with the new values. The app needs no update.

## Before the public launch

Google's checks of the app and of purchases need a Google Cloud project, even though the server is on AWS.

1. In Play Console, open the Play Integrity API page of the app and link a Google Cloud project. In that project, turn on the Google Play Android Developer API.
2. In the same project, create a service account with the role Service Usage Consumer, and make a JSON key for it.
3. In Play Console, under Users and permissions, invite the service account's email address and let it view financial data, orders and subscriptions.
4. In CloudShell, upload the key file and save it: `aws ssm put-parameter --name /exampace/google-service-account --type SecureString --value file://KEY_FILE.json`. Then delete the file.
5. Put the Google Cloud project number in `exampace.cloudProjectNumber` in `../android/gradle.properties`.
6. Run the deploy command with `AllowTestBuilds=false SetsPerDay=100 ExamsPerDay=50 RepliesPerDay=1000`.
7. Have the text in `src/privacy.ts` checked by a lawyer.
8. If the AWS account is on the Free plan, upgrade it to the Paid plan. AWS suspends Free plan accounts after 6 months or when the credits run out.

## Tests

```sh
npm ci
npm run check
npm test
```

The limits test runs only when `AWS_ENDPOINT_URL_DYNAMODB` points to [DynamoDB local](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/DynamoDBLocal.html).
