# Releasing to the closed test

1. Add a folder with the next version number to `release-notes`, for example `release-notes/0.9.4`, with one text file for each language, up to 500 characters each. Copy the previous folder to start. The folder name sets the version everywhere, so there is no other number to change.
2. Merge it into `main`.
3. On GitHub, open **Actions**, **Release**, **Run workflow**, choose **Release to testers** and press **Run workflow**.

**Check only** does the same up to the last step, then throws the draft away. Testers and reviewers see nothing.

The job can only reach the closed test, never the public release. It stops if the version is already on Google Play or if Google is still reviewing an earlier change. Notes are sent for the languages the store page has, and the others are named in the result.

If a version was sent and has a problem, fix it under the next number. Google never accepts the same one twice.

## How it is protected

- The app is built in one job and signed in another, so build tools and libraries never see the upload key.
- The key is a secret of the `closed-test` environment, which only the `main` branch can use. Pull requests can't reach it.
- Google trusts only this repository's `main` branch and this environment. There is no stored Google password or key file.

## Set up once

1. In [Google Cloud Shell](https://shell.cloud.google.com), run `bash <(curl -sL https://raw.githubusercontent.com/RamezCh/qibla/main/release/setup-google.sh)`. It prints two lines that are not secret. Add them as variables of the [`closed-test` environment](https://github.com/RamezCh/qibla/settings/environments).
2. In Play Console, open **Users and permissions** and invite the printed `GOOGLE_ACCOUNT` address for this app only, with **View app information (read-only)** and **Release apps to testing tracks**.
3. Add the secrets `UPLOAD_KEY` (the key file in base64) and `UPLOAD_KEY_PASSWORD` to the same environment.
4. If there are several closed tests, add a variable `PLAY_TRACK` with the name of the one to use.
