# ios-contacts

A standalone **Contacts** app for Android with the exact iOS-style design of the Contacts tab from the `ios-phone` project (glass search bar, A–Z side index, large title, contact card, editor). It runs on its own — no Phone app needed — and keeps working next to it: calling goes through the system dialer (your Phone app) and messaging goes to the companion Messages app (`app.ios.messages`) when installed.

- Package: `com.iosphone.contacts` (Kotlin sources keep the `com.iosphone.app` namespace, so shared code stays identical to ios-phone)
- Android 12+ (minSdk 31), Jetpack Compose, BlurView bundled as the `:blurview` module
- Arabic and English, RTL supported
- Build: push to GitHub and run the **Build** workflow, the signed APK is the `app-release` artifact

## Features
Contacts list with Arabic/Latin sections and side index, search, contact details (call, message, mail, favorite, share), new / edit / delete contact with phone labels and e-mails, dual-SIM chooser sheet, light/dark.

## Works as the system's contacts app
The app answers the standard Android contact intents, so after installing it other apps can send their requests to it (choose it with **Always** the first time Android asks, or in Settings → Apps → Default apps where the phone offers it):

| Intent | What it does |
|---|---|
| `VIEW` contact (`content://com.android.contacts/...`) | opens that contact |
| `EDIT` contact | opens the editor |
| `INSERT` (with name / phone / email / company / notes extras) | opens a new, pre-filled contact |
| `INSERT_OR_EDIT` | edits the contact that owns the number, or creates a new one |
| `PICK` / `GET_CONTENT` (contact, phone, email) | lets other apps pick a contact, number or address |
| `VIEW` / `SEND` of a `.vcf` file | imports every contact in the file (vCard 2.1 / 3.0 / 4.0, Arabic quoted-printable supported) |
| `MAIN` + `APP_CONTACTS` | lets launchers and the dialer find the Contacts app |

Android has no official "default contacts app" role (only Phone and SMS have one), so this is the closest a normal app can get.

## Left out on purpose (they belong to the Phone app)
- Call recordings button and screen
- "Block caller" (Android only lets the default dialer / SMS app write the block list)
