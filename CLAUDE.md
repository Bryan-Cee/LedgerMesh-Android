# ArthOne

Personal finance app. Development starts the week of 21 Dec 2026.

## Rules
- Plan first; the owner approves the plan before any code.
- Never commit secrets, keys or real financial data (see `.gitignore`).
- Repo: private, `souminpatel/arthone`.

## ArthOne product rules (set 19 Dec 2026)
1. **SMS only.** Bank SMS is the only data source.
2. **No statement uploads.** No CSV, PDF or Excel import.
3. **No cloud.** All processing stays on the phone; no internet permission.
4. **No outside AI.** No external AI service or API; any suggestions are local.
5. **User decides duplicates.** The app may suggest a duplicate; only the user merges, keeps separate or splits.
6. **User confirms categories.** The app may suggest a category; it is saved only after the user confirms.
7. **Exact money maths.** Store and add money as whole paise (integers); never use decimal floating point (Double/Float) for money.
8. **Encrypted storage.** Database key from Android Keystore, never written in code; financial data excluded from backups.

## Notes
- LedgerMesh (`C:\Users\user\.copilot\repos\LedgerMesh-Android`) is a possible starting point. An audit (checked against the code, 19 Dec 2026) found: fixed database password in code, backups on, SMS scan capped at 5,000 messages, Double-based money parsing, duplicate merge counts one message twice, review Approve/Dismiss and "Mark duplicate" change nothing, categories not settable, placeholder tests only, CSV/PDF import present, and bank formats for Kenya only (no Indian bank/UPI/INR). Internet is blocked (good). Not yet decided whether to reuse it.
- Open question: Google Play restricts READ_SMS; decide early whether ArthOne is for personal install only or for Play Store.

## Decisions
- (none yet)
