# Task log

## Split: Contacts app extracted from ios-phone into its own project
- Source: ios-phone-main (ContactsActivity + ContactsShell already existed). New project `ios-contacts`, applicationId `com.iosphone.contacts`, namespace/package kept as `com.iosphone.app` so the copied UI files are byte-identical.
- Copied unchanged: ContactsScreen/ContactDetailScreen/ContactEditorScreen (see edits below), Glass, Widgets, Avatar, IosIcons, SimPicker, EdgeScrims, Caller, IosTheme, ContactsRepository, ContactsWriter, ContactSearch, SimManager, Messaging, PhoneFormat, LocaleHelper, blurview module, drawables and launcher icon, keystore and workflow.
- Trimmed: Route (only ContactDetail and Editor), AppData (no call log), AppSettings (appearance, defaultSim, roamingAssist, hideNoNumber), Models (no CallEntry), PermissionGate (contacts, phone state, call permissions; no DefaultDialer), strings pruned to the used ones.
- Removed from contact detail: recordings circle and "Block caller" (default-dialer-only features).
- Added (no visual change): ContactIntents.kt (intent parsing, URI to contact id, vCard reader/importer), pick mode (`onPick` in ContactsScreen), preset params in ContactEditorScreen, request handling in ContactsShell, intent filters in the manifest (VIEW, EDIT, INSERT, INSERT_OR_EDIT, PICK, GET_CONTENT, vcf VIEW/SEND, APP_CONTACTS).
- Not verified by a local build: run the GitHub Actions workflow.

## Hand-off to the Phone app
- telecom/PhoneLink.kt: explicit-package intents to com.iosphone.app for what only the dialer can do. openRecordings(contactId) and openCallInfo(number) (call history and block).
- Contact detail: recordings circle and a "Call History & Block" row, both shown only when the Phone app is installed. New string call_history_block (en, ar). Manifest queries include com.iosphone.app.
- The Phone app already opens this app for: Contacts tab (MAIN launcher), view contact (ACTION_VIEW contact URI), create (ACTION_INSERT with phone), add to existing (ACTION_INSERT_OR_EDIT with phone). No intent filter changes were needed here.
- Known limit: add-to-existing from the Phone app opens the editor for a matching number or a new contact; there is no contact picker step for attaching a number to a different contact.
- Not verified by a local build: run the GitHub Actions workflow.
