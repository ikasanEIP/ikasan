/*
 * Shared by the search pages: the search is kept in the address bar, so that reloading, the back button and
 * links to a result all keep it, and results are shown a page at a time from a PagedSearchResult.
 */
import { h } from './dom.js';

export const PAGE_SIZES = [20, 50, 100];

/** The current search: every query parameter except those named in exclude. */
export function currentSearch(exclude = []) {
    const params = new URLSearchParams(window.location.search);
    exclude.forEach((name) => params.delete(name));
    return params;
}

/** A link to this page with the given parameters. */
export function linkTo(params) {
    const search = params.toString();
    return search ? `?${search}` : window.location.pathname;
}

/** Copies a form's non-empty fields into query parameters. */
export function formToParams(form) {
    const params = new URLSearchParams();
    for (const [name, value] of new FormData(form).entries()) {
        if (typeof value === 'string' && value.trim() !== '') {
            params.set(name, value.trim());
        }
    }
    return params;
}

/** The page number (from 0) and page size of the current search. */
export function paging(params) {
    const size = PAGE_SIZES.includes(Number(params.get('size'))) ? Number(params.get('size')) : PAGE_SIZES[0];
    const page = Math.max(0, Number.parseInt(params.get('page') || '0', 10) || 0);
    return { page, size };
}

/**
 * "Showing 21 to 40 of 75" with Previous and Next links.
 *
 * @param result a PagedSearchResult
 * @param params the current search, used to build the links
 */
export function pager(result, params) {
    const { page } = paging(params);
    const total = Number(result.resultSize) || 0;
    const shown = (result.pagedResults || []).length;
    const linkFor = (number) => {
        const next = new URLSearchParams(params);
        if (number > 0) {
            next.set('page', String(number));
        } else {
            next.delete('page');
        }
        return linkTo(next);
    };
    const summary = total === 0 ? 'No results.'
        : `Showing ${Number(result.firstResultIndex) + 1} to ${Number(result.firstResultIndex) + shown} of ${total}`;
    return h('nav', { class: 'pager', 'aria-label': 'Pages' },
        h('span', { class: 'pager-summary', role: 'status' }, summary),
        page > 0 ? h('a', { class: 'btn btn-sm btn-outline-secondary', href: linkFor(page - 1), rel: 'prev' }, 'Previous') : null,
        result.lastPage === false
            ? h('a', { class: 'btn btn-sm btn-outline-secondary', href: linkFor(page + 1), rel: 'next' }, 'Next') : null);
}

/** "2026-12-04T10:15" or "2026-12-04T10:15:30", from a datetime-local field, with seconds. */
export function withSeconds(localDateTime) {
    return /T\d\d:\d\d$/.test(localDateTime) ? `${localDateTime}:00` : localDateTime;
}

/** Milliseconds since 1970 for a datetime-local value, read as the browser's local time. */
export function localDateTimeToMillis(localDateTime) {
    const time = new Date(withSeconds(localDateTime)).getTime();
    return Number.isNaN(time) ? null : time;
}
