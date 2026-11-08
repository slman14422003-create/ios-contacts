# Task log

## Split: Contacts app extracted from ios-phone into its own project
- Source: ios-phone-main (ContactsActivity + ContactsShell already existed). New project `ios-contacts`, applicationId `com.iosphone.contacts`, namespace/package kept as `com.iosphone.app` so the copied UI files are byte-identical.
- Copied unchanged: ContactsScreen/ContactDetailScreen/ContactEditorScreen (see edits below), Glass, Widgets, Avatar, IosIcons, SimPicker, EdgeScrims, Caller, IosTheme, ContactsRepository, ContactsWriter, ContactSearch, SimManager, Messaging, PhoneFormat, LocaleHelper, blurview module, drawables and launcher icon, keystore and workflow.
- Trimmed: Route (only ContactDetail and Editor), AppData (no call log), AppSettings (appearance, defaultSim, roamingAssist, hideNoNumber), Models (no CallEntry), PermissionGate (contacts, phone state, call permissions; no DefaultDialer), strings pruned to the used ones.
- Removed from contact detail: recordings circle and "Block caller" (default-dialer-only features).
- Added (no visual change): ContactIntents.kt (intent parsing, URI to contact id, vCard reader/importer), pick mode (`onPick` in ContactsScreen), preset params in ContactEditorScreen, request handling in ContactsShell, intent filters in the manifest (VIEW, EDIT, INSERT, INSERT_OR_EDIT, PICK, GET_CONTENT, vcf VIEW/SEND, APP_CONTACTS).
- Not verified by a local build: run the GitHub Actions workflow.
