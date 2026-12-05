# Using Ledger

## Navigate the workspace

After signing in, select **Workflow guide** in the sidebar or the **?** icon in the top bar. You can also open `/#workflow-guide` directly. The guide has numbered steps, Previous/Next controls and an **Open** button for the relevant screen. Returning to the guide keeps your selected step during the session. These are instructions, not completion indicators.

Follow this order: **People and issue setup → Capital and advances → Application and agreements → Professional review and mandate → Allotment and capital returns → Sale and bank receipt → Profit settlement → Reconciliation → Reports**. Participant logins see a shorter guide for reviewing their own records and statements.

Click the **Ledger logo** to return to Overview. Press **Ctrl+B** (or Command+B on Mac) to collapse or expand the sidebar; its state is remembered after refresh. On shorter screens, scroll the navigation list to reach more destinations. The app fills the browser viewport; records scroll within it while the header stays visible.

Use the sidebar to switch screens; on a phone, use the **Go to page** selector above the heading to see every screen name. Browser Back/Forward returns between screens, and refreshing keeps the selected screen. Opening an application row shows its details and the actions currently allowed by its status and review. Use the dialog's close button or Escape to return to the list.

## Start with the source records

Create participant profiles under People. Record the IPO's official dates, lot size and price band under IPOs; cite the source in its notes/URL. Current IPO status is manually maintained, not represented as a live feed. Demo issues are all fictional.

In **Add record → IPO issue**, paste an IPOji detail-page link into **IPOji page link**, then select **Fill from link** (or press Enter). The form fills company, category, dates, price band, shares per lot and registrar where the source provides them. Review the imported values and suggested issue status, correct anything needed, then select **Save record**. Fetching alone creates no record. Missing information stays blank, and an unavailable source leaves manual entry usable. The source link and fetch timestamp are retained in the saved issue's URL/notes. The importer currently supports IPOji detail pages; it does not fetch account information or apply for an issue.

No exchange symbol is required; a short display label is generated automatically. IPO dates start blank for manual entry. Type dates as **DD/MM/YYYY**, or use the calendar button to switch to a date picker. The keyboard button switches back to typing. Invalid dates are rejected, and the saved dates must remain chronological.

Use **Add record → Capital movement** to record opening/additional capital, then verified advances to each participant. The transfer needs a reference. Contributions belong to the capital provider; choose no participant for those. Advances and returns require a participant. Link an application when a movement is specifically attributable to it; general participant advances can remain unlinked.

## Application and professional review

Open **Applications → Choose IPO → Add applicants**. Select everyone who applied, check the prefilled lot count, price and application date, and enter common profit/loss arrangements once. Confirm each selected person is the applicant, securities holder and beneficial owner and that the same agreements cover everyone selected. Save once for the group. Application references are generated automatically; the server saves separate records and frozen agreements for each person atomically. Already registered people are excluded. Use **Add individually** when ownership or agreements differ.

Applications begin in Draft. Select their checkboxes and choose **Record review** to record one genuine professional approval covering the selected arrangements, with its reference and date. The system never generates an approval. Individual review decisions remain available through **Details**. Existing agreements and reviews after submission cannot be rewritten through group actions.

For ongoing or successful applications, individual Details still supports submission and mandate updates. A confirmed mandate block must match the bid amount. A verified no-allotment result can be recorded directly after review without inventing intermediate submission or block records.

## Allotment and capital returns

For zero allotments, choose **Nobody allotted**, check the names, confirm the result and **Save for everyone**. For a mixed result, select only the people who received no shares and choose **Not allotted**. All selected outcomes and individual audits commit together; an invalid selection leaves everyone unchanged. **Got shares** opens the verified positive-allotment form for a reviewed application with its mandate block recorded. This creates a holding and reduces the participant's outstanding advance by cost; it does not debit administrator cash twice.

Select applications with a released bank block and choose **Money unblocked** to record release together. This does **not** reduce the advance or record money received by you. Only **Capital movement → Unused Funds Returned / Capital Returned**, after an actual verified administrator receipt, reduces advances and increases administrator cash. The return cannot exceed the outstanding advance.

Optional notes are under **More details**. Sale entry defaults **Sold on** to today, with the date shown in a compact expandable line so historical sales can still use their real date.

Attach PDF/PNG/JPEG evidence from an application's detail view. Evidence downloads require access to that application. Avoid sensitive credentials in all notes and attachments.

## Shares, sales and receipts

Open Investments & Shares. A holding shows original and remaining acquisition cost, shares, and a manually entered market-price timestamp. An unpriced holding has unknown estimated P&L; it is not valued as zero. Update estimates from checked sources; no live price feed is included.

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
