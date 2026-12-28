# Push: the pod's own Firebase project

> **Not for use yet.** Since 2026-12-28 the demo runs on the owner's Windows PC. The commands below are for the laptop, which is out of use. #717 replaces them.

Push messages to Android phones go through Firebase Cloud Messaging. Each pod has a Firebase project of its own. Only the owner of the pod can make it, once. Everything here is on Firebase's free plan (Spark), which asks for no payment method.

Read on Google's pages on 2026-12-25. The names of buttons change now and then; the order does not.

## What you get
| File | What it is | Where it goes |
|---|---|---|
| `google-services.json` | Tells the app which project it belongs to. Google calls its contents non-secret | `mobile/android/app/` |
| A key, `<project>-firebase-adminsdk-….json` | **A password.** It can send push to every phone of the pod | `~/.config/munserv/firebase-service-account.json` |

Git ignores both names. The backend works without the key and the app builds without the other file; push is then off.

## 1. In a browser, on another machine
1. Open <https://console.firebase.google.com> with a personal Google account, and create a project. The name is yours to choose, for example `munserv-demo`.
2. When it asks about Google Analytics, leave it off. MunServ sends no usage data to Google.
3. On the project's page, add an app and choose **Android**. The package name is `com.munserv.munserv_mobile`, exactly. Click **Register app**, then **Download google-services.json**. Skip the steps about Gradle after that.
4. Open the project's settings, then **Service accounts**, then **Generate new private key**, and confirm with **Generate key**. The file downloads once and never again.

Does Google refuse to make the key? Then the project sits in an organisation that forbids keys, which is the default for organisations made since May 2024. Make the project again with a personal account that belongs to no organisation.

## 2. Copy both files to the laptop
Run this on the machine with the browser, in its download folder, with your own user and the laptop's address:
```bash
# put both files in the home folder of the laptop
scp google-services.json ./*firebase-adminsdk*.json USER@LAPTOP:
```
Then delete the key from the download folder.

## 3. On the laptop
```bash
# a folder that only you can open
install -d -m 700 ~/.config/munserv
# the key, readable only for you
install -m 600 ~/*firebase-adminsdk*.json ~/.config/munserv/firebase-service-account.json && rm ~/*firebase-adminsdk*.json
# the app's file, in the main checkout; the console copies it to the others
mv ~/google-services.json ~/Work/munserv/mobile/android/app/
```

## 4. Check it
Start the backend again from the TUI, and look in its log for `Push is on`. Then install the app again: a build from before has no Firebase in it. The line and the app's part arrive with #502 and #509; before those, nothing reads the files.

Is it off? `ls -l ~/.config/munserv` shows whether the key has its right name.

## A new key
When the key may have leaked, or somebody who had it leaves:
1. Generate a new one (part 1, step 4), copy it over and replace the file (parts 2 and 3). Start the backend again.
2. Delete the old key: <https://console.cloud.google.com/iam-admin/serviceaccounts>, choose the project, click the address that starts with `firebase-adminsdk`, open **Keys**, and delete the older one. This cannot be undone.

## Turn push off
```bash
# the backend starts without push from now on
mv ~/.config/munserv/firebase-service-account.json ~/.config/munserv/firebase-service-account.off
```
Start the backend again. The messages stay in the app; no phone gets a notification.
