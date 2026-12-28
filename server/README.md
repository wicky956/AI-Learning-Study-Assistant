# ExamPace server

Makes study sets for the Android app. It keeps the AI key off the phone, limits how many sets each phone can make, and accepts only the app from Google Play. It stores counts only, never study material.

It runs on AWS: one Lambda function with its own HTTPS address, and one DynamoDB table for the counts. The keys are in Parameter Store. `template.yaml` describes all of it and lists the settings, such as the free sets for each phone.

## First setup

Open [CloudShell](https://console.aws.amazon.com/cloudshell/home?region=us-east-1) in AWS, get this repository there, and go to this folder.

Save the AI key. Paste it when the command waits, then press Enter. It is not shown and not saved in the history.

```sh
export AWS_REGION=us-east-1
read -rs KEY && aws ssm put-parameter --name /exampace/openai-api-key --type SecureString --value "$KEY"; unset KEY
```

## Deploy

Use your own email address for the bill alert. The integrity check is off here so that test builds work. The daily total of 30 keeps the AI bill small meanwhile.

```sh
npm ci
PATH="$PWD/node_modules/.bin:$PATH" sam build
sam deploy --stack-name exampace --region us-east-1 --resolve-s3 --capabilities CAPABILITY_IAM \
  --parameter-overrides AlertEmail=YOU@EXAMPLE.COM IntegrityCheck=off SetsPerDayTotal=30
```

It prints `ServerUrl`. Check that `ServerUrl` followed by `api/health` answers `{"ok":true}`, then put the address in `exampace.serverUrl` in `../android/gradle.properties`.

To change a setting later, run the last command again with the new values. The app needs no update.

## Before the public launch

Google's check that the app is genuine needs a Google Cloud project, even though the server is on AWS.

1. In Play Console, open the Play Integrity API page of the app and link a Google Cloud project.
2. In that project, create a service account with the role Service Usage Consumer, and make a JSON key for it.
3. In CloudShell, upload the key file and save it: `aws ssm put-parameter --name /exampace/google-service-account --type SecureString --value file://KEY_FILE.json`. Then delete the file.
4. Put the Google Cloud project number in `exampace.cloudProjectNumber` in `../android/gradle.properties`.
5. Run the deploy command with `IntegrityCheck=on SetsPerDayTotal=100`.
6. If the AWS account is on the Free plan, upgrade it to the Paid plan. AWS suspends Free plan accounts after 6 months or when the credits run out.

## Tests

```sh
npm ci
npm run check
npm test
```

The limits test runs only when `AWS_ENDPOINT_URL_DYNAMODB` points to [DynamoDB local](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/DynamoDBLocal.html).
