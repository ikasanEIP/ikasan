/*
 * The System events page: who changed what in the module, such as flow starts and stops, configuration changes and
 * wiretap triggers, newest first, a page at a time. The search is kept in the address bar.
 *   GET rest/systemEvent/?pageNumber&pageSize&orderBy&orderAscending&subject&action&actor&fromDateTime&untilDateTime
 *   (times in milliseconds; subject, action and actor must match exactly)
 */
import { get, showError, clearError } from '../api.js';
import { consoleUser } from '../user.js';
import { h, replace, table, formatTime, setLoaded } from '../dom.js';
import { currentSearch, linkTo, formToParams, paging, pager, localDateTimeToMillis, PAGE_SIZES } from '../search.js';

const root = document.getElementById('page-body');
const params = currentSearch();

function field(name, label, control, hint) {
    return h('div', { class: 'field' },
        h('label', { for: `search-${name}` }, label),
        control,
        hint ? h('span', { class: 'hint', id: `search-${name}-hint` }, hint) : null);
}

function textInput(name, hint) {
    return h('input', { id: `search-${name}`, name, type: 'text', value: params.get(name) ?? '',
        'aria-describedby': hint ? `search-${name}-hint` : null });
}

function searchForm() {
    const size = h('select', { id: 'search-size', name: 'size' },
        PAGE_SIZES.map((number) => h('option', { value: String(number), selected: number === paging(params).size },
            String(number))));
    return h('form', {
        class: 'search-form',
        role: 'search',
        'aria-label': 'Search system events',
        onsubmit: (event) => {
            event.preventDefault();
            const search = formToParams(event.currentTarget);
            if (search.get('size') === String(PAGE_SIZES[0])) {
                search.delete('size');
            }
            window.location.assign(linkTo(search));
        }
    },
        h('div', { class: 'search-fields' },
            field('subject', 'Subject', textInput('subject', 'exact match'), 'exact match'),
            field('action', 'Action', textInput('action', 'exact match'), 'exact match'),
            field('actor', 'User', textInput('actor', 'exact match'), 'exact match'),
            field('from', 'From', h('input', { id: 'search-from', name: 'from', type: 'datetime-local', step: '1',
                value: params.get('from') ?? '' })),
            field('until', 'Until', h('input', { id: 'search-until', name: 'until', type: 'datetime-local', step: '1',
                value: params.get('until') ?? '' })),
            field('size', 'Results per page', size)),
        h('div', { class: 'actions' },
            h('button', { type: 'submit', class: 'button primary' }, 'Search'),
            h('a', { class: 'button', href: window.location.pathname }, 'Clear')));
}

function resultsQuery() {
    const { page, size } = paging(params);
    const query = new URLSearchParams({
        pageNumber: String(page),
        pageSize: String(size),
        orderBy: 'timestamp',
        orderAscending: 'false'
    });
    ['subject', 'action', 'actor'].forEach((name) => {
        if (params.get(name)) {
            query.set(name, params.get(name));
        }
    });
    [['from', 'fromDateTime'], ['until', 'untilDateTime']].forEach(([name, parameter]) => {
        const time = params.get(name) ? localDateTimeToMillis(params.get(name)) : null;
        if (time !== null) {
            query.set(parameter, String(time));
        }
    });
    return query;
}

async function render() {
    setLoaded(root, false);
    clearError();
    try {
        const result = await get(`rest/systemEvent/?${resultsQuery()}`);
        const rows = (result.pagedResults || []).map((event) => [
            String(event.id),
            h('span', { class: 'nowrap' }, formatTime(event.timestamp)),
            h('span', { class: 'subject' }, event.subject),
            event.action,
            event.actor
        ]);
        replace(root,
            h('section', { class: 'panel', 'aria-label': 'Search' }, searchForm()),
            h('section', { class: 'panel', 'aria-label': 'Results' },
                h('h2', {}, 'Results'),
                h('p', { class: 'note' }, 'Newest first.'),
                table(['Id', 'Time', 'Subject', 'Action', 'User'], rows, 'No system events match the search.',
                    { id: 'results' }),
                pager(result, currentSearch())));
    } catch (error) {
        replace(root, h('p', { class: 'note' }, 'The system events could not be loaded.'));
        showError(error);
    } finally {
        setLoaded(root, true);
    }
}

consoleUser.then((user) => {
    if (user) {
        render();
    } else {
        replace(root);
        setLoaded(root, true);
    }
});
