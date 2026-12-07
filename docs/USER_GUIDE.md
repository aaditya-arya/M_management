# Using Ledger

## Navigate the workspace

After signing in, select **Workflow guide** in the sidebar or the **?** icon in the top bar. You can also open `/#workflow-guide` directly. The guide has numbered steps, Previous/Next controls and an **Open** button for the relevant screen. Returning to the guide keeps your selected step during the session. These are instructions, not completion indicators.

Start with **People and IPO → Applicants and results**. If nobody received shares, no profit setup is needed. Use **Shares and profit** only for actual allotments and sales, and **Money and statements** for actual transfers and reports. Participant logins have a read-only guide.

Click the **Ledger logo** to return to Overview. Press **Ctrl+B** (or Command+B on Mac) to collapse or expand the sidebar; its state is remembered after refresh. On shorter screens, scroll the navigation list to reach more destinations. The app fills the browser viewport; records scroll within it while the header stays visible.

Use the sidebar to switch screens; on a phone, use the **Go to page** selector above the heading to see every screen name. Browser Back/Forward returns between screens, and refreshing keeps the selected screen. Opening an application row shows its details and the actions currently allowed by its status and review. Use the dialog's close button or Escape to return to the list.

## Start with the source records

Create participant profiles under People. Record the IPO's official dates, lot size and price band under IPOs; cite the source in its notes/URL. Current IPO status is manually maintained, not represented as a live feed. Demo issues are all fictional.

In **Add record → IPO issue**, paste an IPOji detail-page link into **IPOji page link**, then select **Fill from link** (or press Enter). The form fills company, category, dates, price band, shares per lot and registrar where the source provides them. Review the imported values and suggested issue status, correct anything needed, then select **Save record**. Fetching alone creates no record. Missing information stays blank, and an unavailable source leaves manual entry usable. The source link and fetch timestamp are retained in the saved issue's URL/notes. The importer currently supports IPOji detail pages; it does not fetch account information or apply for an issue.

No exchange symbol is required; a short display label is generated automatically. IPO dates start blank for manual entry. Type dates as **DD/MM/YYYY**, or use the calendar button to switch to a date picker. The keyboard button switches back to typing. Invalid dates are rejected, and the saved dates must remain chronological.

Use **Add record → Capital movement** to record opening/additional capital, then verified advances to each participant. The transfer needs a reference. Contributions belong to the capital provider; choose no participant for those. Advances and returns require a participant. Link an application when a movement is specifically attributable to it; general participant advances can remain unlinked.

## Application and professional review

Open **Applications → Choose IPO → Add applicants**. Select everyone who applied, check the prefilled lots and per-person/total amount, optionally mark if the UPI/ASBA mandates are already blocked, and save. There are no profit percentages, agreement references, effective dates or ownership confirmations in this setup. Application references are generated automatically. The application date is editable under its compact date line; **Different account details** opens an individual form for exceptions. Selected people are initially recorded as applying in their own accounts; individual holder/owner details can be specified in that form before any financial operation.

Applications await their result. A verified **Not Allotted** result requires neither a profit agreement nor professional approval. It leaves the review state unapproved and never creates an investment, cash movement or profit entitlement. These applications do not produce irrelevant review reminders. Use **Mark blocked** to record bank mandate blocks for one or more applicants (before or after a non-allotment result) and **Money unblocked** once the bank releases those mandates.

For actual share purchases and sales, professional-review gates remain in force. Selecting **Got shares** on any waiting applicant row opens either the prefilled allotment form (when ready) or a short checklist guiding you through the professional review, bank block, and cash advance. The system never invents a review or intermediate bank history.

## Allotment and capital returns

For zero allotments, choose **Nobody allotted**, check the names, confirm the result and **Save for everyone**. For a mixed result, select only the people who received no shares and choose **Not allotted**. All selected outcomes and individual audits commit together; an invalid selection leaves everyone unchanged. Once all outcomes are recorded, an inline prompt lets you update the IPO status to **Completed** or **Allotted** in one click. **Got shares** opens the verified positive-allotment form for a reviewed application with its mandate block recorded. This creates a holding and reduces the participant's outstanding advance by cost; it does not debit administrator cash twice.

Select applications (or use all eligible ones) and choose **Money unblocked** to record bank release together. This does **not** reduce the advance or record money received by you. Use **Send / return money** in Applications or Capital Management (or **Capital movement → Unused Funds Returned / Capital Returned**) after an actual verified transfer to move administrator cash and update participant advances atomically. The return cannot exceed the outstanding advance.

Optional notes are under **More details**. Sale entry defaults **Sold on** to today, with the date shown in a compact expandable line so historical sales can still use their real date.

Attach PDF/PNG/JPEG evidence from an application's detail view. Evidence downloads require access to that application. Avoid sensitive credentials in all notes and attachments.

## Shares, sales and receipts

Open Investments & Shares. A holding shows original and remaining acquisition cost, shares, and a manually entered market-price timestamp. An unpriced holding has unknown estimated P&L; it is not valued as zero. Update estimates from checked sources; no live price feed is included.

At the **first share sale**, if no split exists yet, **Split the sale result** asks what percentage the participant gets and what loss percentage they cover. Confirm the actual agreed shares. Document references and a different effective date are optional under **Agreement details**; otherwise the app records clearly labelled internal references and the sale date. The split is saved atomically with the sale before entitlement is calculated. Later sales reuse it. Existing profit/loss terms and their original references are never overwritten, and a split cannot be added retroactively to rewrite earlier allocations.

Record each full or partial sale with its actual price and all charges/taxes from the contract note. Average cost is allocated proportionally to the remaining shares; the last exit consumes residual rounding paise. Realized P&L and participant entitlement are posted immediately. Unsold shares never create realized entitlement.

The sale initially creates a receivable. Open the recorded sale and select **Confirm proceeds received** after checking the actual administrator bank receipt. This changes cash and receivables, without recognizing a second profit. If proceeds remain in the participant's account, do not confirm an administrator receipt prematurely.

## Entitlements and settlements

Profit & Loss shows net realized returns, recorded charges, provider share, estimated unrealized exposure and IPO results. Entitlement is accrued from each sale using the frozen agreement. Agreed losses may reduce entitlement. Negative balances remain visible; the system does not generate an automatic recovery or payment.

Settlements shows entitlement, already paid and remaining payable per person. **Add record → Profit settlement** requires an application, verified payment, date, amount and reference. The amount cannot exceed positive payable for either the application or the participant overall. It also cannot exceed administrator cash. A capital return is not a profit settlement.

## Reconciliation and corrections

Open Capital Management → Review reconciliation. Resolve missing professional reviews/evidence, pending outcomes, unconfirmed sale receipts, unreturned advances, unpaid profit and suspense entries. Journal balance and investment-cost reconciliation are computed independently.

Transactions opens the debit/credit lines and audit reference for each journal. To correct a capital contribution, advance, return, charge or suspense movement, open the original and select **Post correction / reversal**. The original is preserved and the inverse journal has its own reason, reference and date. Then enter the correct transaction. A reversal cannot make cash/advances negative.

Linked corrections follow dependency order: reverse a verified profit settlement and sale receipt before reversing the trade, then reverse all dependent trades before reversing an allotment. Each reversal requires a new source reference, date and explanation. Never use a correction to invent a receipt or payment; verify that the original posting was wrong or that an actual compensating movement occurred. The service restores shares/cost and entitlements transactionally, retains original trades/payments as reversed, and records the prior state in the protected audit log. A reversed acquisition can be entered again with the corrected quantity and debit; the original journal and acquisition state remain in history. Duplicate reversals and corrections preceding the original date are rejected. Legacy receipt journals without a unique source match remain blocked for reviewed reconciliation.

An application can be marked Reconciled after the final outcome, zero remaining holding/block, resolved participant advances, received proceeds and zero payable. The check is conservative: all advances for that participant must be resolved before final reconciliation.

## Statements and access

Reports supports capital, IPO, participant, profit, settlement and complete-ledger outputs in XLSX, CSV and PDF. Select participant/IPO and date filters. Period summaries distinguish movements from balances: an unfiltered ledger gives inception-to-date balances; a date-filtered report gives movement in that period. Current market estimates are explicitly labelled as export-time estimates, not historical values. Participant profiles offer direct PDF/XLSX statements.

Create an optional participant login under Settings. Participants have read-only access to their own applications, financial records, holdings, evidence and statements. They cannot edit accounting records or read another person's information. Default demo credentials are valid only in the demo environment.
