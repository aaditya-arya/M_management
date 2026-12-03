# IPO Ledger repository instructions

## Delivery preference

The user explicitly requested that all code be pushed to
`https://github.com/aaditya-arya/M_management` and that future work keep being pushed.

- Work in small, coherent changes. After each completed change and its appropriate
  validation, make a descriptive Git commit and push it to the configured upstream.
- Apply this preference throughout future work in this repository; do not wait for
  another request to push an already authorized change.
- Keep the repository runnable between commits. Run checks appropriate to the
  change; do not claim checks passed if they were not executed.
- Check the remote before the first push of a session. Preserve other contributors'
  work. Never force-push, discard remote commits or rewrite shared history.
- If authentication, permissions or connectivity block a push, retain the local
  commit and report the exact blocker without exposing credentials.
- Never commit real financial records, database files, receipts, environment
  secrets, Android signing keys, access tokens or generated dependency/build trees.

## Product invariants

- Financial calculations use exact paise/Decimal; never floating-point amounts.
- Every accounting operation must balance and commit atomically with its audit.
- Blocks/unblocks are separate from actual acquisition debits and capital returns.
- Profit agreements and separate loss agreements retain their original history.
- Enforce professional-review gates and participant-level data isolation.
- Keep demo and production data visibly and operationally separate.
