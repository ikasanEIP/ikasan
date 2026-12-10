/*
 * The Errors page: a search over the errors the module's flows reported, a page of results at a time, and one error
 * with its stack trace and event (?error={uri}). The search is kept in the address bar.
 *   GET rest/error/?pageNumber&pageSize&orderBy&orderAscending&flow&componentName&fromDateTime&untilDateTime
 *   GET rest/error/{uri}
 *   GET rest/exclusion/{errorUri}          the exclusion of an error whose action excluded the event
 *   GET rest/exclusion/action/{errorUri}   what a user did with that exclusion, once it is no longer held
 * The exclusion and the action link to the Exclusions page.
 *   GET rest/metadata/module/{module}      flow and component names for the search form
 */
import { get, moduleName, showError } from '../api.js';
import { consoleUser } from '../user.js';
import { h, replace, details, table, formatTime, setLoaded, card, fold, breadcrumbs, simpleName, field as formField } from '../dom.js';
import { currentSearch, linkTo, formToParams, paging, pager, withSeconds, PAGE_SIZES } from '../search.js';
import { payloadView } from '../payload.js';

const root = document.getElementById('page-body');
const params = currentSearch();
const selectedError = params.get('error');

/** The action stored with an error whose event was excluded (ExcludeEventAction). */
const EXCLUDE_ACTION = 'ExcludeEvent';

/** How much of an error message the results show; the full message is in the tooltip and on the error's page. */
const SHORT_MESSAGE_LENGTH = 120;

/** The actions stored for an exclusion that was resubmitted or ignored, as the user reads them. */
const EXCLUSION_ACTIONS = { 're-submitted': 'resubmitted', ignored: 'ignored' };

function field(name, label, control) {
    return formField(`search-${name}`, label, control);
}

function searchForm(metadata) {
    const value = (name) => params.get(name) ?? '';
    const flows = metadata.flows.map((flow) => flow.name).sort();
    const components = [...new Set(metadata.flows.flatMap((flow) =>
        flow.flowElements.map((element) => element.componentName)))].sort();
    const size = h('select', { id: 'search-size', name: 'size' },
        PAGE_SIZES.map((number) => h('option', { value: String(number), selected: number === paging(params).size },
            String(number))));

    return h('form', {
        class: 'search-form',
        role: 'search',
        'aria-label': 'Search errors',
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
            field('flow', 'Flow', h('select', { id: 'search-flow', name: 'flow' },
                h('option', { value: '' }, 'Any flow'),
                flows.map((name) => h('option', { value: name, selected: name === value('flow') }, name)))),
            field('componentName', 'Component', h('input', { id: 'search-componentName', name: 'componentName',
                type: 'text', list: 'search-components', value: value('componentName') })),
            field('from', 'From', h('input', { id: 'search-from', name: 'from', type: 'datetime-local', step: '1',
                value: value('from') })),
            field('until', 'Until', h('input', { id: 'search-until', name: 'until', type: 'datetime-local', step: '1',
                value: value('until') })),
            field('size', 'Results per page', size)),
        h('div', { class: 'actions d-flex gap-2' },
            h('button', { type: 'submit', class: 'btn btn-primary' }, 'Search'),
            h('a', { class: 'btn btn-outline-secondary', href: window.location.pathname }, 'Clear')));
}

function resultsQuery() {
    const { page, size } = paging(params);
    const query = new URLSearchParams({
        pageNumber: String(page),
        pageSize: String(size),
        orderBy: 'timestamp',
        orderAscending: 'false'
    });
    ['flow', 'componentName'].forEach((name) => {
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

function errorLink(uri) {
    const next = currentSearch(['error']);
    next.set('error', String(uri));
    return linkTo(next);
}

/** A link to a flow, or one of its components, on the Modules page. */
function modulesLink(flow, component, text) {
    const query = new URLSearchParams({ flow });
    if (component) {
        query.set('element', component);
    }
    return h('a', { href: `modules?${query}` }, text);
}

function shortMessage(message) {
    const text = message || '';
    if (text.length <= SHORT_MESSAGE_LENGTH) {
        return text;
    }
    return h('span', { title: text }, `${text.substring(0, SHORT_MESSAGE_LENGTH)}…`);
}

/** "Yes, 2026-12-04 10:15:30", or "No". */
function harvested(item) {
    if (!item.harvested) {
        return 'No';
    }
    return item.harvestedDateTime ? `Yes, ${formatTime(item.harvestedDateTime)}` : 'Yes';
}

async function searchView() {
    const [metadata, result] = await Promise.all([
        get(`rest/metadata/module/${encodeURIComponent(moduleName)}`),
        get(`rest/error/?${resultsQuery()}`)
    ]);
    const rows = (result.pagedResults || []).map((error) => [
        h('a', { href: errorLink(error.uri), class: 'nowrap' }, formatTime(error.timestamp)),
        error.flowName,
        error.flowElementName,
        shortMessage(error.errorMessage),
        h('span', { title: error.exceptionClass }, simpleName(error.exceptionClass)),
        error.action,
        error.harvested ? 'Yes' : 'No'
    ]);
    return [
        card({ label: 'Search', title: 'Search' }, searchForm(metadata)),
        card({ label: 'Results', title: 'Results', headerExtra: h('span', { class: 'note small text-body-secondary' }, 'Newest first') },
            table(['Time', 'Flow', 'Component', 'Error', 'Exception', 'Action', 'Harvested'], rows,
                'No errors match the search.', { id: 'results' }),
            pager(result, currentSearch(['error'])))
    ];
}

/** null when the resource does not exist. */
async function getIfFound(path) {
    try {
        return await get(path);
    } catch (error) {
        if (error.status === 404) {
            return null;
        }
        throw error;
    }
}

/**
 * What became of the excluded event: still excluded, or resubmitted or ignored by a user. The exclusion is looked up
 * first, so the common case needs one request; it is deleted once it is actioned.
 */
async function exclusionView(uri) {
    const path = encodeURIComponent(uri);
    const exclusion = await getIfFound(`rest/exclusion/${path}`);
    if (exclusion) {
        return card({ label: 'Exclusion', title: 'Exclusion' },
            h('p', {}, 'The event was excluded from the flow. It waits to be resubmitted or ignored.'),
            details([
                ['Excluded', formatTime(exclusion.timestamp)],
                ['Event id', exclusion.identifier],
                ['Harvested', harvested(exclusion)]
            ]),
            h('p', { class: 'mt-3 mb-0' }, h('a', { href: `exclusions?${new URLSearchParams({ exclusion: uri })}` },
                'Open the exclusion, to resubmit or ignore it')));
    }
    const action = await getIfFound(`rest/exclusion/action/${path}`);
    if (action) {
        return card({ label: 'Exclusion', title: 'Exclusion' },
            h('p', {}, `The excluded event was ${EXCLUSION_ACTIONS[action.action] || action.action}.`),
            details([
                ['Action', EXCLUSION_ACTIONS[action.action] || action.action],
                ['Actioned by', action.actionedBy],
                ['Actioned', formatTime(action.timestamp)]
            ]),
            h('p', { class: 'mt-3 mb-0' },
                h('a', { href: `exclusions?${new URLSearchParams({ tab: 'actioned', exclusion: uri })}` }, 'Open the action')));
    }
    return card({ label: 'Exclusion', title: 'Exclusion' },
        h('p', { class: 'note text-body-secondary mb-0' },
            'The event was excluded, but the module no longer holds the exclusion or what was done with it.'));
}

async function errorView() {
    const back = linkTo(currentSearch(['error']));
    const crumbs = (label) => breadcrumbs(['Search results', back], [label]);
    let error;
    try {
        error = await get(`rest/error/${encodeURIComponent(selectedError)}`);
    } catch (problem) {
        if (problem.status === 404 || problem.status === 400) {
            return [crumbs(`Error ${selectedError}`),
                h('p', { class: 'alert alert-warning banner banner-warning' }, `There is no error ${selectedError} in this module.`)];
        }
        throw problem;
    }
    return [
        crumbs(`Error ${error.uri}`),
        card({ label: 'Error', title: `Error ${error.uri}` },
            details([
                ['Message', error.errorMessage],
                ['Exception', error.exceptionClass],
                ['Flow', modulesLink(error.flowName, null, error.flowName)],
                ['Component', modulesLink(error.flowName, error.flowElementName, error.flowElementName)],
                ['Time', formatTime(error.timestamp)],
                ['Expires', formatTime(error.expiry)],
                ['Action', error.action],
                ['Event id', error.eventLifeIdentifier],
                ['Related event id', error.eventRelatedIdentifier],
                ['User action', error.userAction],
                ['Actioned by', error.actionedBy],
                ['Actioned', error.userAction ? formatTime(error.userActionTimestamp) : null],
                ['Harvested', harvested(error)]
            ])),
        error.action === EXCLUDE_ACTION ? await exclusionView(error.uri) : null,
        fold({ label: 'Stack trace', title: 'Stack trace' },
            h('pre', { class: 'payload', id: 'stack-trace', tabindex: '0' }, error.errorDetail || '')),
        card({ label: 'Event', title: 'Event' },
            error.eventAsString
                ? payloadView(error.eventAsString)
                : h('p', { class: 'note text-body-secondary mb-0' }, 'No event was recorded with this error.'))
    ];
}

async function render() {
    setLoaded(root, false);
    try {
        replace(root, selectedError ? await errorView() : await searchView());
    } catch (error) {
        replace(root, h('p', { class: 'note text-body-secondary' }, 'The errors could not be loaded.'));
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
