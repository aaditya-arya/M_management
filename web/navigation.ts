export const pages = ['Overview', 'People', 'IPOs', 'Applications', 'Capital Management', 'Investments & Shares', 'Profit & Loss', 'Settlements', 'Transactions', 'Reports', 'Settings', 'Reconciliation', 'Workflow guide'] as const;
export type Page = typeof pages[number];

export const pageHash = (page: Page) => '#' + page.toLowerCase().replaceAll(' & ', '-').replaceAll(' ', '-');
export const pageFromHash = () => pages.find(page => pageHash(page) === window.location.hash) || 'Overview';
