/*
 * The Wiretap events page: a search over the events stored by wiretap triggers, a page of results at a time, and
 * one event with its payload (?event={identifier}). The search is kept in the address bar.
 *   GET rest/wiretap/?pageNumber&pageSize&orderBy&orderAscending&flow&componentName&eventId&payloadId
 *       &payloadContent&fromDateTime&untilDateTime
 *   GET rest/wiretap/event/{identifier}
 *   GET rest/metadata/module/{module}    flow and component names for the search form
 */
import { get, moduleName, showError } from '../api.js';
import { consoleUser } from '../user.js';
import { h, replace, details, table, formatTime, setLoaded } from '../dom.js';
import { currentSearch, linkTo, formToParams, paging, pager, withSeconds, PAGE_SIZES } from '../search.js';
import { payloadView } from '../payload.js';

const root = document.getElementById('page-body');
const params = currentSearch();
const selectedEvent = params.get('event');

const SEARCH_FIELDS = [
    ['flow', 'Flow'],
    ['componentName', 'Component'],
    ['eventId', 'Event id'],
    ['payloadId', 'Payload id'],
    ['payloadContent', 'Payload contains'],
    ['from', 'From'],
    ['until', 'Until']
];

function field(name, label, control) {
    return h('div', { class: 'field' }, h('label', { for: `search-${name}` }, label), control);
}

function searchForm(metadata) {
    const value = (name) => params.get(name) ?? '';
    const flows = metadata.flows.map((flow) => flow.name).sort();
    const components = [...new Set(metadata.flows.flatMap((flow) =>
        flow.flowElements.map((element) => element.componentName)))].sort();

    const controls = {
        flow: h('select', { id: 'search-flow', name: 'flow' },
            h('option', { value: '' }, 'Any flow'),
            flows.map((name) => h('option', { value: name, selected: name === value('flow') }, name))),
        componentName: h('input', { id: 'search-componentName', name: 'componentName', type: 'text',
            list: 'search-components', value: value('componentName') }),
        eventId: h('input', { id: 'search-eventId', name: 'eventId', type: 'text', value: value('eventId') }),
        payloadId: h('input', { id: 'search-payloadId', name: 'payloadId', type: 'text', value: value('payloadId') }),
        payloadContent: h('input', { id: 'search-payloadContent', name: 'payloadContent', type: 'text',
            value: value('payloadContent') }),
        from: h('input', { id: 'search-from', name: 'from', type: 'datetime-local', step: '1', value: value('from') }),
        until: h('input', { id: 'search-until', name: 'until', type: 'datetime-local', step: '1', value: value('until') })
    };
    const size = h('select', { id: 'search-size', name: 'size' },
        PAGE_SIZES.map((number) => h('option', { value: String(number), selected: number === paging(params).size },
            String(number))));

    return h('form', {
        class: 'search-form',
        role: 'search',
        'aria-label': 'Search wiretap events',
        onsubmit: (event) => {
            event.preventDefault();
            const search = formToParams(event.currentTarget);
            if (search.get('size') === String(PAGE_SIZES[0])) {
                search.delete('size');
            }
            window.location.assign(linkTo(search));
        }
    },
        h('datalist', { id: 'search-components' }, components.map((name) => h('option', { value: name }))),
        h('div', { class: 'search-fields' },
            SEARCH_FIELDS.map(([name, label]) => field(name, label, controls[name])),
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
        orderBy: 'identifier',
        orderAscending: 'false'
    });
    ['flow', 'componentName', 'eventId', 'payloadId', 'payloadContent'].forEach((name) => {
        if (params.get(name)) {
            query.set(name, params.get(name));
        }
    });
    if (params.get('from')) {
        query.set('fromDateTime', withSeconds(params.get('from')));
    }
    if (params.get('until')) {
        query.set('untilDateTime', withSeconds(params.get('until')));
    }
    return query;
}

function eventLink(identifier) {
    const next = currentSearch(['event']);
    next.set('event', String(identifier));
    return linkTo(next);
}

async function searchView() {
    const [metadata, result] = await Promise.all([
        get(`rest/metadata/module/${encodeURIComponent(moduleName)}`),
        get(`rest/wiretap/?${resultsQuery()}`)
    ]);
    const rows = (result.pagedResults || []).map((event) => [
        h('a', { href: eventLink(event.identifier) }, String(event.identifier)),
        h('span', { class: 'nowrap' }, formatTime(event.timestamp)),
        event.flowName,
        event.componentName,
        event.eventId
    ]);
    return [
        h('section', { class: 'panel', 'aria-label': 'Search' }, searchForm(metadata)),
        h('section', { class: 'panel', 'aria-label': 'Results' },
            h('h2', {}, 'Results'),
            h('p', { class: 'note' }, 'Newest first.'),
            table(['Id', 'Time', 'Flow', 'Component', 'Event id'], rows, 'No wiretap events match the search.',
                { id: 'results' }),
            pager(result, currentSearch(['event'])))
    ];
}

async function eventView() {
    const back = linkTo(currentSearch(['event']));
    const crumbs = (label) => h('nav', { class: 'breadcrumbs', 'aria-label': 'Breadcrumbs' },
        h('ol', {}, h('li', {}, h('a', { href: back }, 'Search results')),
            h('li', {}, h('span', { 'aria-current': 'page' }, label))));
    let event;
    try {
        event = await get(`rest/wiretap/event/${encodeURIComponent(selectedEvent)}`);
    } catch (error) {
        if (error.status === 404 || error.status === 400) {
            return [crumbs(`Event ${selectedEvent}`),
                h('p', { class: 'banner banner-warning' }, `There is no wiretap event ${selectedEvent} in this module.`)];
        }
        throw error;
    }
    const sibling = (identifier, label) => (identifier === null || identifier === undefined
        ? null : h('a', { href: eventLink(identifier) }, label));
    return [
        crumbs(`Event ${event.identifier}`),
        h('section', { class: 'panel', 'aria-label': 'Wiretap event' },
            h('h2', {}, `Wiretap event ${event.identifier}`),
            details([
                ['Flow', event.flowName],
                ['Component', event.componentName],
                ['Event id', event.eventId],
                ['Related event id', event.relatedEventId],
                ['Stored', formatTime(event.timestamp)],
                ['Expires', formatTime(event.expiry)]
            ]),
            h('div', { class: 'actions' },
                sibling(event.previousByEventId, 'Previous event with this event id'),
                sibling(event.nextByEventId, 'Next event with this event id'))),
        h('section', { class: 'panel', 'aria-label': 'Payload' },
            h('h2', {}, 'Payload'),
            payloadView(event.event))
    ];
}

async function render() {
    setLoaded(root, false);
    try {
        replace(root, selectedEvent ? await eventView() : await searchView());
    } catch (error) {
        replace(root, h('p', { class: 'note' }, 'The wiretap events could not be loaded.'));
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
