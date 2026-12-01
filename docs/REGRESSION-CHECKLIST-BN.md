# Smart Salary — Current Regression Checklist (বাংলা)

Canonical source baseline: latest `main` commit. Current release: `VERSION` file. This checklist is version-neutral and does not treat v9.18 as the app baseline.


## UI / responsive
- [ ] Opening/intro: unwanted splash photo নেই; portrait ঠিক; একটিমাত্র Play/Start button; overlap নেই
- [ ] সালাম ও বিসমিল্লাহ পাঠযোগ্য; portrait overlap করে না
- [ ] Login/Register ছোট-বড় display, landscape, keyboard-open অবস্থায় ঠিক
- [ ] Text/button screen-এর বাইরে যায় না; horizontal overflow নেই
- [ ] Menu, Settings, Admin pages navigable; Back/Exit expected

## Accounts/data
- [ ] Registration, login, logout, password-change/reset
- [ ] Disabled account login block; local fallback server rejection bypass করে না
- [ ] Dummy salary/attendance data save ও refresh/reopen-এ থাকে
- [ ] User A ও B data isolation; admin actions authorized
- [ ] Restore/sync failure handling; duplicate record নেই

## Salary formulas
- [ ] General OT 5h → Tiffin ৳22, Night ৳0
- [ ] General OT 7h → Tiffin ৳0, Night ৳100
- [ ] A Shift OT 5h → Tiffin ৳0, Night ৳0
- [ ] A Shift OT 7h → Tiffin ৳0, Night ৳0
- [ ] B Shift OT 3h/5h/5.5h → Night ৳45, Tiffin ৳0
- [ ] Leave/Holiday/Friday pay and attendance bonus match owner-approved rules
- [ ] Future Fund separate from received salary; জমা balance tracked
- [ ] Historical recalculation backed up and verified before mutation

## Platform/delivery
- [ ] PWA offline/reopen and cache refresh
- [ ] Android Back, permissions, notifications, deep-link
- [ ] Google Drive backup/restore OAuth tested, not assumed
- [ ] APK package ID/signature/versionCode update compatibility verified
- [ ] Build artifact checksum; install/update on test device
- [ ] Production deploy and API health checked

## Release evidence
Commit SHA, workflow/build run, APK checksum, Render deploy ID/status, device/Android version, screenshots, test results, known limitations ও rollback plan লিখুন.