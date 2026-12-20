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

## Settings page, edit mode, merge, import/export, favorites
- Contacts list header: gear glass button (opens Route.Settings), Edit button, Add button. Edit (or long-press a row) turns on selection mode: round tick per row, "N Selected" title, Select All / Done, bottom bar with Delete (iOS action-sheet confirm) and Export (vCard of the ticked contacts). Back closes selection first. Pick mode (ACTION_PICK) has no Edit and no long-press.
- ui/contacts/ContactSelection.kt (state), SelectionBar.kt, ui/common/Confirm.kt (ConfirmSheet), ContactsWriter.deleteMany (batched).
- Settings screen (SettingsScreen.kt, kit in ui/common/SettingsKit.kt: SettingsScaffold/Group/Row/PickerRow/ToggleRow, IosSwitch, IosSegmented): Merge Duplicate Contacts, Import, Export, Sort by (first/last), Name format (first,last / last,first), Phone numbers only, Show Favorites, Show Frequently Contacted, Appearance (auto/light/dark).
- New AppSettings keys: sort_by, name_format, show_favorites, show_frequent (existing hide_no_number and appearance now have UI). hideNoNumber toggle calls data.invalidate().
- Merge: domain/Duplicates.kt groups contacts sharing name / phone key (last 9 digits, min 5) / email via union-find. DuplicatesScreen merges with ContactsWriter.merge = AggregationExceptions TYPE_KEEP_TOGETHER, so nothing is lost and photos stay.
- Import/export: ui/contacts/VcardTransfer.kt (SAF OpenDocument and CreateDocument "contacts.vcf"). Import reuses ContactIntents.importVcard, export uses new VCards.write (vCard 3.0, no photos).
- Frequently contacted: data/FrequentContacts.kt reads CallLog for the last 30 days (top 5). Needs READ_CALL_LOG (added to manifest); requested only when the toggle is switched on. If denied the toggle stays off.
- Sorting by last name and section letters use the family name (fallback: last word of the display name). Favorites and Frequent sections sit above the letters and are excluded from the A-Z index.
- iosRow got an overload with onLongClick. Route got Settings and Duplicates. Strings added in values and values-ar.
- Not done (needs account APIs): "Move contacts to other storage location", "Default storage location", "Profile card and picture".
- Not verified by a local build: run the GitHub Actions workflow.


## Round: avatar blur-up, scroll lag, shared design, baseline profile
- Photo drawn twice (initials/thumbnail first, real photo after): fixed in core/AvatarPhotos.kt, one loader for all three apps (Avatar.kt in Phone and Contacts, Avatar in Messages Components.kt now call it). Cache keyed by contact (thumbnail and display photo share an entry), so the list thumbnail is the blurred placeholder of the detail photo, which comes into focus (AvatarPhotoImage) instead of popping in. A cached photo is on screen in the first frame (no initials flash). Hero hop: Hero carries a ~4 KB JPEG preview (heroOf fills it, HeroHost.accept seeds the cache) so the Contacts / Messages landing screen draws the photo blurred on its first frame, in both the flying overlay and the real avatar. ContactCache.notifyChanged marks only the changed contacts stale (old image stays until the new one is decoded).
- Decode pool: 3 threads, requests nobody waits for any more are dropped before decoding, one provider stream per photo (was two). Detail screens use photoUri (display photo) with thumbUri as fallback; Phone sends photoUri ?: thumbUri in the hero.
- Phone Recents scroll: VectorPainters hoisted once per list (RowIcons), row text styles remembered, SimMenu/QuickMenu only called while open, animateItem only while editing, iOS fling (core IosScroll, UIScrollView 0.998/ms). CallDetailScreen: spam heuristic moved off the main thread (it ran during the push animation).
- Contacts list: rememberCaller() (ActivityResultLauncher registration) and 3 stringResource calls were per row; now once per screen. animateItem only while selecting, QuickMenu only while open, iOS fling. Messages conversation list uses the iOS fling.
- Design/motion (core, identical in all three apps): Motion has Apple springs (apple/smooth/snappy/bouncy/interactive, stiffness = (2*pi/response)^2) and press/menuIn/pop/layout/bubble/knob are expressed with them; LiquidGlass.kt holds IosDesign tokens (CardRadius 26 dp for grouped cards, menu/sheet/tile radii, glass fills, shadows) and the single liquidRim implementation (adds an inner shade for thickness); Phone/Contacts liquidEdge and Messages liquidEdge delegate to it; pressable / springPress use Motion.press() and 0.95 / 0.94 scale. Grouped cards in Phone, Contacts and Messages settings/detail screens use IosDesign.CardRadius.
- iOS 27 reference (checked on the web): no redesign, refined Liquid Glass (readability, translucency slider clear..tinted, sharper icon layers). The slider already exists (SuiteGlass).
- Baseline profile: new :baselineprofile module per app (BaselineProfileGenerator: cold start, fling both ways, tabs, push/pop), androidx.baselineprofile 1.3.4 (root plugins, app consumer block with dexLayoutOptimization, saveInSrc), BENCH=true only in the plugin's nonMinifiedRelease variant, workflow .github/workflows/baseline-profile.yml (manual, Gradle managed device pixel6Api34). Run it once, commit app/src/**/generated/baselineProfiles. Macrobenchmark: scrollNoProfile vs scrollWithProfile added to :benchmark.
- Not compiled in the sandbox (no Gradle / network): run the Build workflow first and fix any compile error; then run Baseline profile.
