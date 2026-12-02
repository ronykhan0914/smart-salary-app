# Smart Salary App — Stable Change Codes

Use these exact IDs in future requests. Each ID maps to one isolated requirement in the main branch.

| Code | Area | Required behavior |
|---|---|---|
| **SS-HOME-01** | Homepage summary | Do not show salary breakdown panels on the homepage. Show each recorded day's total and the existing month-to-date total income. Show final take-home pay only after month-end and after every working-day duty entry is present. |
| **SS-PAY-01** | Month-end net salary | Final pay = monthly salary + formula-based attendance bonus + formula-based shift bonus + total OT bill − transport deduction − provident-fund deduction. No early display. |
| **SS-DAILY-01** | Daily income | A saved day displays one total: attendance/day wage + OT bill + night/tiffin bill. Existing per-day calculation rules remain authoritative. |
| **SS-VERSION-01** | Version display | Build run number is stamped consistently into the app-version meta, splash version and in-app version label. Do not hardcode a fixed release number in the visible labels. |
| **SS-SPLASH-01** | Startup overflow | While splash is visible, it occupies the viewport and other app screens remain hidden; no login/dashboard content may overlap it. |
| **SS-PLAY-01** | Startup play button | Keep the play button compact and proportionate; do not change the other splash text or portrait layout. |
| **SS-WEATHER-01** | Live weather design | Full-screen dynamic weather scenes animate from side to side behind the app surfaces, cycling through scenes while the main app is open. |
| **SS-HOLIDAY-01** | Working-day calendar | Working days = calendar days − Fridays − official holidays − other holidays. A Friday holiday is not deducted twice; holiday dates are stored separately by account and month. |

## Regression guardrails
- Keep all source changes on main; do not create another branch.
- Preserve the existing package identity and Android signing configuration.
- Do not redesign unrelated screens.
- Do not claim phone/device validation unless it was actually performed.
- For a future correction, quote the relevant code (for example, SS-HOME-01) and describe the observed mismatch.
