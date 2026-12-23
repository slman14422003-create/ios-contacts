---
name: ios-contacts-progress
description: Progress log for the ios-contacts Android project (com.iosphone.app contacts module). Read before continuing any task on this project.
---

# ios-contacts progress

## Done
- Nickname search: Contact.nickname field, loaded in ContactsRepository, indexed in ContactSearch. Phone number search already existed.
- Instant sync with Phone: ContactsWriter (save, delete, deleteMany, merge, setStarred) calls changed() -> ContactCache.syncNow() and SuiteBridge.notifyContactsChanged() (debounced 150ms). New ContactsBridge handler registered in ContactsApp so the app also receives the signal from Phone/Messages (before, SuiteBridge.handler was null here and every message was rejected).
- core/ is identical to ios-phone's core/: ACTION_CONTACTS_CHANGED, syncNow(), faster debounce. Keep both copies in sync.

- Audit + Simple-Contacts port (this round):
  - Data loss fixed: saving a contact no longer drops prefix/middle/suffix, phonetic name, job title, nickname, phone/email types and custom labels (the old code turned every label into "other" on Arabic devices). ContactsWriter.save(context, existing, Draft, PhotoChange, account); IM, ringtone, groups and other apps' rows are never touched by a save.
  - Contact model now has: prefix, middle, suffix, nickname, jobTitle, addresses, events (birthday/anniversary), websites, ims, groupIds, sources, ringtone. ContactPhone/ContactEmail keep `type` + `custom`.
  - Editor rewritten: all fields above, type menus with custom labels, date picker, photo pick/remove, groups checklist, account chooser for new contacts, delete with confirmation, double-save guard, contacts hidden from the list are loaded from the provider (before, they were treated as new and duplicated).
  - Detail screen: nickname, title, addresses (maps), websites, dates, IM, groups, ringtone picker, home-screen shortcut, send email, delete with confirmation; no longer closes by itself for contacts hidden by a filter.
  - Groups (Settings > Groups): create, rename, delete, members add/remove, message/email the whole group. Selection bar "more": favourite/unfavourite, add to group, message, email.
  - Contact sources screen: hide accounts, default account for new contacts/groups/imports (AppSettings.hiddenSources, defaultSource; AppData.visible filters).
  - vCard: BOM, escapes and quoted-printable fixed; reads/writes nickname, title, addresses, birthday/anniversary, urls, photos; batched import (ContactsWriter.saveMany); streamed export, optional photos, export-all reads the provider so hidden contacts are included.
  - Import from "open/share .vcf" no longer runs twice (effect restart cancelled it); search handles "+966 55", local 0-prefixed numbers, emails, addresses, notes; SideIndex crash on empty list; pick of a phone with no number is silent no more.
  - New settings: show numbers under names, confirm before calling, export photos. New intent filters: SHOW_OR_CREATE_CONTACT (tel/mailto), QUICK_CONTACT. Arabic strings added for all new text and for the copy_* strings that were missing.
- WhatsApp: util/WhatsApp.kt opens wa.me chat (WhatsApp or Business, number converted to international form with PhoneNumberUtils); shown in the number long-press menu and as an action row in the detail screen; <queries> added in the manifest.
- Not ported from Simple-Contacts (ideas for later): scheduled auto backup, import into a chosen account, other social apps (Signal/Telegram), blocked numbers screen, per-field visibility settings, IM editing.

- Audit round (data layer, smoothness, navigation between the three apps):
  - Shared core (identical in all three apps, keep it so): ContactCache sets PRAGMA synchronous=NORMAL (WAL), full comparison runs at most every 120 s (30 s on resume, 20 s after a provider change) instead of every 3-30 s, guard tick 12 s; SuiteBridge.ACTION_WARM + warmPeers() starts the other suite apps' processes (throttled to once per 90 s, from ContactCache's resume hook) so hopping between Phone, Messages and Contacts hits a warm process; SplashGate holds the splash at most 600 ms when the app was opened by a peer (hero/push extras).
  - Contacts: same RouteLayer interactive back gesture as Phone (off when returnOnEmpty); contacts safety scan 10 s -> 45 s; SettingsRow no longer squeezes its title when the value is long (title keeps up to 210 dp, the value is one line with an ellipsis).

- Navigation hand-back (Phone/Contacts Nav.pop): when the last page was opened by another suite app (returnOnEmpty) the page is no longer removed before finish(); removing it slid the page away and showed this app's own base screen (the contacts list) for a moment before the caller appeared. Now the window's pop animation alone does the hand-back.
- Phone SIM: SimManager serves the SIM list from memory (refresh in the background after 5 min, immediately on a subscription change via OnSubscriptionsChangedListener; an empty list is re-read after 3 s); warmed from PhoneApp.onCreate. Before, the list was re-read on the main thread every 15 s, so the first call tap after that stalled the UI. Menu blur radius moves in steps of 7 (PhoneShell, ContactsShell, ContactsScreen) so the full-screen blur is not re-rendered every frame while a menu or the SIM picker opens. InCallScreen seeds the caller name from ContactLookup.peek so the ringing screen shows the name on its first frame.

- Back gesture and the base screen: Nav.backProgress mirrors the drag; the shell's parallax and dim use min(pushed, 1 - backProgress), so the list under the page follows the finger and does not jump or slide in a second time after the page is gone. After a committed gesture the drag value is reset only once the base slide has finished (or at once if a new page is pushed).

- Full scan round (all three apps, by pattern): no runBlocking / commit() / GlobalScope; lazy lists are keyed; list transforms are remembered; receivers use goAsync; contact/call queries run off the main thread. Fixed what the scan did find: SuiteBridge.warmPeers runs its signature checks on a background thread (it is called from the main-thread resume hook).
- Contacts: release builds strip Log.v/d/i/w (proguard-rules.pro).

## Notes
- Not compiled in the sandbox: build in CI and fix any compile errors first.

## Motion pass (shared core, identical in all three apps)
- core Motion: pushF()/pushOffset() are critically damped springs (stiffness 400, thresholds 0.0015 / 1px) so pushes and gesture releases keep the finger velocity; PushMs 380 (XML window anims too); BackVelocity tracks predictive-back / edge-swipe speed; Tier.low(context) flags weak devices (low RAM, memoryClass <= 128, <= 4 cores).
- Weak devices: no full-screen blur behind menus (dim only), no tab cross-fade, no backdrop cross-fade in calls, animated call backdrop frozen.
- Phone/Contacts Nav: spring slides, no full-page fade on parallax, release uses gesture velocity. Shells: pushed parallax uses the same spring, blur steps of 10, bottom bar slides with the push spring.
- CallBackdrop: gradient brushes cached per size (drawWithCache), blobs drawn as translated circles instead of 3 full-screen rects per frame.
- Messages: edge swipe uses VelocityTracker (fling closes), no coroutine dispatch per drag event, menus open after 1 frame instead of 2, chat open waits at most 240 ms, per-row coordinates via onPlaced, core Hero.kt synced.
- Not compiled in the sandbox: build in CI and fix any compile errors first.

## Navigation and swipe pass
- Phone/Contacts RouteLayer: one Animatable (nav.progress) drives the first page slide, the base parallax and the dim for button back, edge back and push; AnimatedContent only animates depth 1 <-> 2+ page swaps. No skip flag, no timed reset.
- Swipe actions on call rows (Phone) and conversation rows (Messages) removed on purpose (too sensitive); the same actions stay in the long-press menus and edit mode.
- Contacts editor uses the detail screen palette (gradient backdrop, translucent cards, glass buttons, DetailAvatar).

## Shared glass setting
- core/SuiteGlass holds the Liquid Glass clarity value; changing it in one app saves it and sends it to the other two through SuiteBridge (ACTION_GLASS), debounced while the slider moves.


## Round: avatar blur-up, scroll lag, shared design, baseline profile
- Photo drawn twice (initials/thumbnail first, real photo after): fixed in core/AvatarPhotos.kt, one loader for all three apps (Avatar.kt in Phone and Contacts, Avatar in Messages Components.kt now call it). Cache keyed by contact (thumbnail and display photo share an entry), so the list thumbnail is the blurred placeholder of the detail photo, which comes into focus (AvatarPhotoImage) instead of popping in. A cached photo is on screen in the first frame (no initials flash). Hero hop: Hero carries a ~4 KB JPEG preview (heroOf fills it, HeroHost.accept seeds the cache) so the Contacts / Messages landing screen draws the photo blurred on its first frame, in both the flying overlay and the real avatar. ContactCache.notifyChanged marks only the changed contacts stale (old image stays until the new one is decoded).
- Decode pool: 3 threads, requests nobody waits for any more are dropped before decoding, one provider stream per photo (was two). Detail screens use photoUri (display photo) with thumbUri as fallback; Phone sends photoUri ?: thumbUri in the hero.
- Phone Recents scroll: VectorPainters hoisted once per list (RowIcons), row text styles remembered, SimMenu/QuickMenu only called while open, animateItem only while editing, iOS fling (core IosScroll, UIScrollView 0.998/ms). CallDetailScreen: spam heuristic moved off the main thread (it ran during the push animation).
- Contacts list: rememberCaller() (ActivityResultLauncher registration) and 3 stringResource calls were per row; now once per screen. animateItem only while selecting, QuickMenu only while open, iOS fling. Messages conversation list uses the iOS fling.
- Design/motion (core, identical in all three apps): Motion has Apple springs (apple/smooth/snappy/bouncy/interactive, stiffness = (2*pi/response)^2) and press/menuIn/pop/layout/bubble/knob are expressed with them; LiquidGlass.kt holds IosDesign tokens (CardRadius 26 dp for grouped cards, menu/sheet/tile radii, glass fills, shadows) and the single liquidRim implementation (adds an inner shade for thickness); Phone/Contacts liquidEdge and Messages liquidEdge delegate to it; pressable / springPress use Motion.press() and 0.95 / 0.94 scale. Grouped cards in Phone, Contacts and Messages settings/detail screens use IosDesign.CardRadius.
- iOS 27 reference (checked on the web): no redesign, refined Liquid Glass (readability, translucency slider clear..tinted, sharper icon layers). The slider already exists (SuiteGlass).
- Baseline profile: new :baselineprofile module per app (BaselineProfileGenerator: cold start, fling both ways, tabs, push/pop), androidx.baselineprofile 1.3.4 (root plugins, app consumer block with dexLayoutOptimization, saveInSrc), BENCH=true only in the plugin's nonMinifiedRelease variant, workflow .github/workflows/baseline-profile.yml (manual, Gradle managed device pixel6Api34). Run it once, commit app/src/**/generated/baselineProfiles. Macrobenchmark: scrollNoProfile vs scrollWithProfile added to :benchmark.
- Not compiled in the sandbox (no Gradle / network): run the Build workflow first and fix any compile error; then run Baseline profile.

## Favorites, dropdowns, direct call (shared across the three apps)
- core/ContactPrefs: per-contact favorite action (call/message/video/mail + number) and preferred SIM, stored in SharedPreferences and mirrored to the other two apps through SuiteBridge.ACTION_PREF. core/SuiteBridge gains stamp()/verified() for trusted explicit intents.
- Contacts AppData.contactById/contactFor read the contacts state, so the detail screen recomposes when a contact changes (favorite star no longer waits for re-entering the contact).
- Contacts detail: Message/Call/Video/Mail circles open an anchored dropdown when there is more than one number/address; number rows call at once; star icon removed from the number row; Add to Favorites opens an action dropdown (Message, Call, Video, Email, then the number); the SIM chip choice is saved per contact.
- Call path (Contacts and Phone): no SIM sheet any more. Order: chip SIM, contact SIM, default SIM setting, system default account, first SIM. SimPicker removed from both apps.
- Phone: favorites (tiles and Classic tab) run the saved action and show its icon; QuickCallActivity places a call for a trusted suite sender.
- Not compiled in the sandbox: build in CI and fix any compile error first.

## Round 2: names, glass avatar, iOS prompts, springs
- splitName uses the full display name so middle names survive; negative letter-spacing removed.
- Avatar without photo is translucent glass; number menu rows show number plus label with an edge margin.
- ui/common/IosPrompt.kt: IosPrompt.current + IosPromptHost (hosted in ContactsContent) replaces every android AlertDialog/DatePickerDialog (text, choice, multi-select, date wheels). askText/pickGroup/pickDate keep their call sites.
- Springs replace position/scale tweens; mailto/smsto are encoded.
- Not compiled in the sandbox: build in CI and fix any compile error first.

## Round 3: detail crash from call log, glass rim
- ContactDetailScreen/ContactEditorScreen: the provider load (loadOne) is keyed on id only and goes through util.safely, which rethrows CancellationException. Before, the list finishing its load cancelled the effect, runCatching swallowed the cancellation, seed stayed null and nav.pop() closed the page (the app seemed to crash on a cold start from the call log). The page now pops only after AppData.loaded and when the contact is still missing.
- core LiquidGlass.liquidRim: inner lensing band clipped to the shape, zero-size guard (identical in the three apps).
- Not compiled in the sandbox: build in CI and fix any compile error first.

## Round 4: elastic press
- core ElasticPress.kt: Modifier.elasticPress swells under the finger, stretches and shifts toward it, and springs back with a small overshoot (Motion.apple response .22/.6 in, .42/.5 out); it only observes pointers, never consumes.
- Used by PadKey (Phone keypad and in-call pad) and by the glass buttons in all three apps.
- Not compiled in the sandbox: build in CI and fix any compile error first.

## Round 5: liquid glass lens, spring switch
- core/glass: original Kotlin GlassView/GlassSource/Glass (live blur, 1.5x saturation, refraction lens API 33+, specular rim). Only the AGSL shaders are third-party: Kyant backdrop, Apache-2.0 (glass/NOTICE.txt). No GPL code. Default quality Light; Glass.setQuality(QUALITY_FULL) for the seven-band lens.
- Phone and Contacts: the activity content sits in a GlassSource and GlassBox draws a GlassView over it instead of BlurView (call backdrop in Phone still uses BlurView). Messages has no source/chrome split yet, so it keeps its own snapshot glass.
- core SpringSwitch: knob stretches on touch, follows the finger, settles with a spring; used by IosSwitch in all three apps.
- PadKey digit uses a fixed line height so every digit sits on the same line.
- Not compiled in the sandbox: build in CI and fix any compile error first.
