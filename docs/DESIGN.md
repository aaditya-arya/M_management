# Capital at a glance

The dashboard reference informs the visual language: light continuous surfaces,
soft corners, muted dividers, restrained lime highlights and compact information
groups. IPO Ledger keeps its own financial model. Capital cards are ledger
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
- The grid adapts to tablet width; navigation stays native with five bottom
  destinations. Existing entry, receipt upload, biometric and offline flows are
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

The web production build, six exact-paise presentation tests and nine browser
tests cover source navigation, responsive overflow, entry/reversal, exports,
live refresh, ledger filters, debit/credit expansion, account drill-down,
widget preferences and workspace search. Android debug assembly and eight JVM
tests cover currency formatting and the matching exact-decimal ledger model.
Physical-device UI, biometric hardware and large-font/rotation checks still need
an Android device or emulator; compile/JVM tests are not a device-UI claim.
