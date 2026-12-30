# Learnstead server

Makes study sets and practice exams for the Android app, writes the lessons of the AI Study Path, answers tutor questions, solves homework questions step by step, writes and grades written tests, grades photographed papers, and writes podcast scripts. Photos are passed on to the AI and not kept. It keeps the AI key off the phone, checks Pro purchases with Google Play, limits use, and accepts only the app from Google Play. It stores counts and the questions students report. Study material is stored only for students who sign in with Google to save their progress.

It runs on AWS: one Lambda function with its own HTTPS address, three DynamoDB tables, and an S3 bucket with one file for each account that saved its progress. The keys are in Parameter Store. `template.yaml` describes all of it and lists the settings. The free and Pro limits are in `src/limits.ts`.

## Setup for testing

You need an OpenAI API key with credit. In [CloudShell](https://console.aws.amazon.com/cloudshell/home) in AWS, get this repository there, go to this folder and run:

```sh
npm ci
PATH="$PWD/node_modules/.bin:$PATH" sam build
./setup.sh
```

It asks for two email addresses, the key, and the client ID for Google sign-in, which can wait. Test builds have a pretend sign-in until then. It checks the key, which it saves in Parameter Store. The first address gets the bill alerts. The second is public: it is in the privacy policy at `ServerUrl` followed by `privacy`. Test builds are allowed, and low daily totals keep the AI bill small. The server goes to the region that CloudShell is in. New AWS accounts may use only the one that AWS gave them.

At the end it prints the server's address. Put it in `learnstead.testServerUrl` in `../android/gradle.properties`.

Run `./setup.sh` again to update the server or change the key.

Run `./reset-limits.sh` to set all counts of the test server back to zero, so that testing can go on.

To change another setting, run the `sam deploy` command from `setup.sh` with the new values. The app needs no update.

## Before the public launch

The release gets its own AWS account on the Paid plan, with its own OpenAI key. The test server stays separate, so tests never touch the students' limits or reports.

Google's checks of the app and of purchases need a Google Cloud project, even though the server is on AWS.

1. In Play Console, open the Play Integrity API page of the app and link a Google Cloud project. In that project, turn on the Google Play Android Developer API.
2. In the same project, create a service account with the role Service Usage Consumer, and make a JSON key for it.
3. In Play Console, under Users and permissions, invite the service account's email address and let it view financial data, orders and subscriptions.
4. In CloudShell of the AWS account for the release, get this folder ready as for testing. Upload the key file as `google-service-account.json` and run `./setup.sh release`. It saves the file in Parameter Store, removes it from CloudShell, and creates a server that accepts only the app from Google Play.
5. Put the address it prints in `learnstead.serverUrl` in `../android/gradle.properties`.
6. Put the Google Cloud project number in `learnstead.cloudProjectNumber` in the same file.
7. For Google sign-in, set up the consent screen in the same Google Cloud project (external, published, no extra scopes) and make two OAuth clients: one of type Android with the package name `app.learnstead` and the SHA-1 of the app signing key from Play Console, and one of type Web application. Give the ID of the web client to `setup.sh release` and put it in `learnstead.googleClientId` in `../android/gradle.properties`.
8. In Play Console, under Data safety, give `serverUrl` followed by `privacy#delete` as the link for deleting an account. When someone asks by email, run `./delete-account.sh`.
9. Have the text in `src/privacy.ts` checked by a lawyer.
10. When testing is over, delete the test server: `sam delete --stack-name exampace` (the name it was first made with) in the CloudShell of the test account. AWS closes Free plan accounts after 6 months or when the credits run out.

## Tests

```sh
npm ci
npm run check
npm test
```

The tests of the limits and accounts need stand-ins for DynamoDB and S3, and are skipped without them. [Moto](https://docs.getmoto.org) has both: run `pip install 'moto[server]'` and `moto_server -p 5055`, then `AWS_ENDPOINT_URL=http://127.0.0.1:5055 npm test`.
