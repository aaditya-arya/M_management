# Capital at a glance

The dashboard reference informs the visual language: light continuous surfaces,
soft corners, muted dividers, restrained lime highlights and compact information
groups. Ledger keeps its own financial model. Capital cards are ledger
summaries; they are not debit/credit cards or bank/payment integrations.

## Shared priorities

1. Capital contributed, confirmed cash, participant advances and remaining share
   cost are distinct. Reported mandate blocks are labelled as part of advances.
2. Realized returns, unrealized manual estimates and participant payable are
   separate, with links to the records behind them.
3. People, application outcomes, upcoming dates and unresolved evidence/receipts
   sit close to the balances they explain.
4. Quick actions lead to the existing validated workflows; they do not automate
   transfers, applications, mandates or trading.

## Web workspace

- The workspace fills the browser viewport edge to edge, without an outer margin,
  border, shadow or rounded frame. Records and
  sidebar destinations scroll independently; the header and account controls stay
  reachable. The Ledger logo returns to Overview. Ctrl+B (Command+B on Mac)
  toggles the sidebar and remembers its state after refresh.
- Page and dashboard labels use short screen names. Repeated captions are removed;
  accounting definitions remain available through the metric help controls.
- Applications starts with one IPO's applicants, money summary (applied, blocked in bank, unblocked, allotted), and outcomes together. Group setup asks only who applied, lots, price, and optional mandate-block confirmation, with automatic references. Group block/unblock and zero-share results save together without requiring profit terms or approval and never change cash. Batch cash advances/returns commit atomically across multiple participants. Only actual financial operations require review. A missing profit/loss split is confirmed at the first sale and saved atomically with it; existing agreements remain unchanged. Notes and dates are expandable.
- The capital overview switches between realized returns and posted cash flow;
  chart periods change the plotted source months. The full current capital
  position remains visible alongside the plot.
- A capital desk places advance, return, sale and settlement entry next to the
  available-cash balance. Participant initials open their individual profiles.
- Financial highlights and the expandable live ledger follow the capital
  overview immediately. Supporting analysis widgets come afterwards and reflow
  to use the available width when other widgets are hidden.
- Allocation segments and capital figures open the matching ledger account.
  Application status counts open the corresponding filtered application list.
- Supporting widgets can be hidden/shown with Customize view. Preferences are
  saved per browser. Required operational records remain in navigation.
- Workspace search opens people, IPOs, applications and journals. Ctrl/Cmd+K
  focuses it. The layout adapts to phone/tablet widths and supports dark mode.

## Native Android workspace

- A lime capital summary and compact metric tiles keep current cash, advances,
  invested cost, realized P&L, blocks and payable near the top of Home.
- The grid adapts to tablet width; navigation uses five bottom destinations on narrow windows and a side rail
  on tablets and short landscape windows. Existing entry, receipt upload, biometric and offline flows are
  retained.
- Application status rows and allocation balances drill into their source views.
  Monthly realized-return bars can be tapped to inspect a particular month. The
  period's total is computed with BigDecimal from the selected source months.
- Person summaries show outstanding capital and payable without opening a full
  profile. The home ledger expands into the full Transactions destination.
- Return/advance shortcuts preselect their actual movement type. All financial
  writes still require the same server-side checks and connectivity.

## Interactive ledger in both clients

Search by person, IPO, reference or account name, then combine person, IPO,
account, movement type, date and cash-direction filters. Expand a journal to see
its actual debit/credit lines, source reference and audit-detail link. The full
ledger can also show debit/credit rows directly.

Transaction value is separate from administrator cash movement. An allotment or
share sale can have a substantial transaction value while moving no administrator
cash. Cash-in/out summaries refer to the postings in the current view, including
corrections. Reversed sources are visibly marked and retained.

Running cash uses all available journals in posting-date order, including
corrections, and does not restart when a filter is applied. Only administrators
see that administrator-wide balance. Participant clients continue to receive only
their authorized source records; filtering is not an authorization mechanism.

Web computations use integer paise, and Android uses BigDecimal. Charts convert
already computed values to display coordinates only. No accounting records,
agreements, journals or API money calculations changed in this design update.

## Validation

The web production build, six exact-paise presentation tests and 16 browser
checks cover source navigation, responsive overflow, entry/reversal, exports,
live refresh, ledger filters, debit/credit expansion, account drill-down,
widget preferences, workspace search and keyboard-constrained dialog actions.
Android debug assembly, eight calculation/formatting tests and eight local Compose
UI tests cover the native presentation and interactions. See
[ADAPTIVE_UI.md](ADAPTIVE_UI.md) for sizes, state restoration checks and the
remaining physical-device acceptance scope.
