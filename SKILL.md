---
name: ios-contacts-progress
description: Progress log for the ios-contacts Android project (com.iosphone.app contacts module). Read before continuing any task on this project.
---

# ios-contacts progress

## Done
- Nickname search: Contact.nickname field, loaded in ContactsRepository, indexed in ContactSearch. Phone number search already existed.
- Instant sync with Phone: ContactsWriter (save, delete, deleteMany, merge, setStarred) calls changed() -> ContactCache.syncNow() and SuiteBridge.notifyContactsChanged() (debounced 150ms). New ContactsBridge handler registered in ContactsApp so the app also receives the signal from Phone/Messages (before, SuiteBridge.handler was null here and every message was rejected).
- core/ is identical to ios-phone's core/: ACTION_CONTACTS_CHANGED, syncNow(), faster debounce. Keep both copies in sync.

## Notes
- Not compiled in the sandbox: build in CI and fix any compile errors first.
