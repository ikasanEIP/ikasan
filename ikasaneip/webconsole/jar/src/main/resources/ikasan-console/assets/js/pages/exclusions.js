/*
 * The Exclusions page. Two tabs, each a search kept in the address bar:
 * - Exclusions: the events the flows excluded, waiting to be resubmitted or ignored (?exclusion={errorUri} for one);
 * - Actioned (?tab=actioned): what users resubmitted or ignored, by whom and when (?tab=actioned&exclusion={errorUri}
 *   for what was done with one exclusion; "action" is the Actioned tab's search filter).
 * A write-level user can resubmit or ignore an exclusion that has not been harvested to the Dashboard. Both delete the
 * exclusion, so after either the page opens what was done instead of reloading.
 *   GET rest/exclusion/?pageNumber&pageSize&orderBy&orderAscending&flow&identifier&fromDateTime&untilDateTime
 *   GET rest/exclusion/{errorUri}
 *   GET rest/error/uris?uri=..&uri=..    the component and message of each exclusion's error, one request a page
 *   GET rest/exclusion/action/?pageNumber&pageSize&orderBy&orderAscending&flow&action&actionedBy&fromDateTime&untilDateTime
 *   GET rest/exclusion/action/{errorUri}
 *   PUT rest/resubmission                { moduleName, flowName, errorUri, action: resubmit | ignore }
 *   GET rest/metadata/module/{module}    flow names for the search forms
 */
import { get, put, moduleName, showError } from '../api.js';
import { act } from '../actions.js';
import { consoleUser } from '../user.js';
import { hasLevel } from '../roles.js';
import { h, replace, details, table, formatTime, setLoaded, card, breadcrumbs, simpleName, field as formField } from '../dom.js';
import { currentSearch, linkTo, formToParams, paging, pager, withSeconds, PAGE_SIZES } from '../search.js';

const root = document.getElementById('page-body');
const params = currentSearch();
const actioned = params.get('tab') === 'actioned';
const selectedExclusion = params.get('exclusion');

/** The actions the hospital stores, as the user reads them. */
const ACTIONS = { 're-submitted': 'Resubmitted', ignored: 'Ignored' };

/** The hospital keeps actions for this many days (HibernateHospitalDao.housekeep). */
const ACTION_DAYS_KEPT = 30;

const actionName = (action) => ACTIONS[action] || action;

function field(name, label, control, hint) {
    return formField(`search-${name}`, label, control, hint);
}

function value(name) {
    return params.get(name) ?? '';
}

function flowSelect(metadata) {
    const flows = metadata.flows.map((flow) => flow.name).sort();
    return h('select', { id: 'search-flow', name: 'flow' },
        h('option', { value: '' }, 'Any flow'),
        flows.map((name) => h('option', { value: name, selected: name === value('flow') }, name)));
}

function timeInput(name) {
    return h('input', { id: `search-${name}`, name, type: 'datetime-local', step: '1', value: value(name) });
}

function searchForm(label, fields) {
    const size = h('select', { id: 'search-size', name: 'size' },
        PAGE_SIZES.map((number) => h('option', { value: String(number), selected: number === paging(params).size },
            String(number))));
    return h('form', {
        class: 'search-form',
        role: 'search',
        'aria-label': label,
        onsubmit: (event) => {
            event.preventDefault();
            const search = formToParams(event.currentTarget);
            if (search.get('size') === String(PAGE_SIZES[0])) {
                search.delete('size');
            }
            window.location.assign(linkTo(search));
        }
    },
        actioned ? h('input', { type: 'hidden', name: 'tab', value: 'actioned' }) : null,
        h('div', { class: 'search-fields' }, fields, field('size', 'Results per page', size)),
        h('div', { class: 'actions d-flex gap-2' },
            h('button', { type: 'submit', class: 'btn btn-primary' }, 'Search'),
            h('a', { class: 'btn btn-outline-secondary', href: actioned ? '?tab=actioned' : window.location.pathname }, 'Clear')));
}

function tabs() {
    const tab = (label, href, current) => h('li', { class: 'nav-item' },
        h('a', { class: `nav-link${current ? ' active' : ''}`, href, 'aria-current': current ? 'page' : null }, label));
    return h('nav', { 'aria-label': 'Exclusions or actioned' },
        h('ul', { class: 'nav nav-tabs mb-3' },
            tab('Exclusions', window.location.pathname, !actioned),
            tab('Actioned', '?tab=actioned', actioned)));
}

function baseQuery() {
    const { page, size } = paging(params);
    const query = new URLSearchParams({
        pageNumber: String(page),
        pageSize: String(size),
        orderBy: 'timestamp',
        orderAscending: 'false'
    });
    if (params.get('from')) {
        query.set('fromDateTime', withSeconds(params.get('from')));
    }
    if (params.get('until')) {
        query.set('untilDateTime', withSeconds(params.get('until')));
    }
    return query;
}

/** This search with one exclusion opened; on the Actioned tab, what was done with it. */
function withSelected(uri) {
    const next = currentSearch(['exclusion']);
    next.set('exclusion', String(uri));
    return linkTo(next);
}

/** What was done with an exclusion, on the Actioned tab. */
function actionLink(uri) {
    return `?${new URLSearchParams({ tab: 'actioned', exclusion: uri })}`;
}

function errorLink(uri, text) {
    return h('a', { href: `errors?${new URLSearchParams({ error: uri })}` }, text);
}

function modulesLink(flow) {
    return h('a', { href: `modules?${new URLSearchParams({ flow })}` }, flow);
}

function notHeld(text) {
    return h('span', { class: 'note text-body-secondary' }, text);
}

/** The errors with the given uris that the module still holds, by uri. */
async function linkedErrors(uris) {
    if (uris.length === 0) {
        return new Map();
    }
    const query = new URLSearchParams();
    uris.forEach((uri) => query.append('uri', uri));
    const errors = await get(`rest/error/uris?${query}`);
    return new Map((errors || []).map((error) => [error.uri, error]));
}

// ---- Exclusions tab ----

async function exclusionsSearchView() {
    const query = baseQuery();
    ['flow', 'identifier'].forEach((name) => {
        if (params.get(name)) {
            query.set(name, params.get(name));
        }
    });
    const [metadata, result] = await Promise.all([
        get(`rest/metadata/module/${encodeURIComponent(moduleName)}`),
        get(`rest/exclusion/?${query}`)
    ]);
    const exclusions = result.pagedResults || [];
    const errors = await linkedErrors(exclusions.map((exclusion) => exclusion.errorUri));
    const rows = exclusions.map((exclusion) => {
        const error = errors.get(exclusion.errorUri);
        return [
            h('a', { href: withSelected(exclusion.errorUri), class: 'nowrap' }, formatTime(exclusion.timestamp)),
            exclusion.flowName,
            error ? error.flowElementName : notHeld('Unknown'),
            error ? error.errorMessage : notHeld('The module no longer holds the error.'),
            exclusion.identifier,
            exclusion.harvested ? 'Yes' : 'No'
        ];
    });
    return [
        tabs(),
        card({ label: 'Search', title: 'Search' }, searchForm('Search exclusions', [
            field('flow', 'Flow', flowSelect(metadata)),
            field('identifier', 'Event id', h('input', { id: 'search-identifier', name: 'identifier', type: 'text',
                value: value('identifier') }), 'exact match'),
            field('from', 'From', timeInput('from')),
            field('until', 'Until', timeInput('until'))
        ])),
        card({ label: 'Results', title: 'Excluded events', headerExtra: h('span', { class: 'note small text-body-secondary' }, 'Newest first') },
            table(['Excluded', 'Flow', 'Component', 'Error', 'Event id', 'Harvested'], rows,
                'No exclusions match the search.', { id: 'results' }),
            pager(result, currentSearch(['exclusion'])))
    ];
}

function resubmission(exclusion, action) {
    return put('rest/resubmission', {
        moduleName: exclusion.moduleName,
        flowName: exclusion.flowName,
        errorUri: exclusion.errorUri,
        action
    });
}

/** Resubmit and Ignore, each asking first, or why they are not offered. */
function decision(exclusion, user) {
    if (exclusion.harvested) {
        return h('p', { class: 'alert alert-info mb-0', id: 'harvested-note' },
            'This exclusion has been harvested to the Dashboard. Resubmit or ignore it from the Dashboard, so that '
            + 'the Dashboard knows what was done with it.');
    }
    if (!hasLevel(user, 'write')) {
        return h('p', { class: 'note text-body-secondary mb-0' },
            'Resubmitting or ignoring an exclusion needs the write level.');
    }
    const actionView = actionLink(exclusion.errorUri);
    const button = (label, question, action, message, style) => h('button', {
        type: 'button',
        class: `btn ${style}`,
        onclick: () => {
            if (!window.confirm(question)) {
                return;
            }
            act(() => resubmission(exclusion, action), { successMessage: message, goTo: actionView });
        }
    }, label);
    return h('div', {},
        h('p', {}, 'Resubmit sends the event back into the flow. Ignore drops it. Either way the exclusion moves to '
            + 'the Actioned tab, recorded under your name.'),
        h('div', { class: 'actions d-flex gap-2' },
            button('Resubmit', `Resubmit event ${exclusion.identifier} to ${exclusion.flowName}? `
                + 'The event is sent back into the flow.', 'resubmit', 'The event was resubmitted.', 'btn-primary'),
            button('Ignore', `Ignore event ${exclusion.identifier}? The event is dropped and is not processed.`,
                'ignore', 'The event was ignored.', 'btn-outline-danger')));
}

async function actionIfAny(uri) {
    try {
        return await get(`rest/exclusion/action/${encodeURIComponent(uri)}`);
    } catch (error) {
        if (error.status === 404) {
            return null;
        }
        throw error;
    }
}

async function exclusionView(user) {
    const crumbs = (label) => breadcrumbs(['Exclusions', linkTo(currentSearch(['exclusion']))], [label]);
    let exclusion;
    try {
        exclusion = await get(`rest/exclusion/${encodeURIComponent(selectedExclusion)}`);
    } catch (error) {
        if (error.status !== 404 && error.status !== 400) {
            throw error;
        }
        const action = await actionIfAny(selectedExclusion);
        return [crumbs(`Exclusion ${selectedExclusion}`), action
            ? h('p', { class: 'alert alert-info banner' },
                `This exclusion was ${actionName(action.action).toLowerCase()} by ${action.actionedBy} at `
                + `${formatTime(action.timestamp)}. `,
                h('a', { href: actionLink(selectedExclusion) }, 'See what was done.'))
            : h('p', { class: 'alert alert-warning banner banner-warning' }, `There is no exclusion ${selectedExclusion} in this module.`)];
    }
    const error = (await linkedErrors([exclusion.errorUri])).get(exclusion.errorUri);
    return [
        crumbs(`Exclusion ${exclusion.identifier}`),
        card({ label: 'Exclusion', title: `Excluded event ${exclusion.identifier}` },
            details([
                ['Flow', modulesLink(exclusion.flowName)],
                ['Event id', exclusion.identifier],
                ['Excluded', formatTime(exclusion.timestamp)],
                ['Harvested', exclusion.harvested
                    ? (exclusion.harvestedDateTime ? `Yes, ${formatTime(exclusion.harvestedDateTime)}` : 'Yes') : 'No']
            ])),
        card({ label: 'Error', title: 'Error' }, error
            ? [details([
                ['Component', error.flowElementName],
                ['Message', error.errorMessage],
                ['Exception', h('span', { title: error.exceptionClass }, simpleName(error.exceptionClass))],
                ['Time', formatTime(error.timestamp)]
            ]), h('p', { class: 'mt-3 mb-0' }, errorLink(exclusion.errorUri, 'Open the error, with its stack trace and event'))]
            : h('p', { class: 'note text-body-secondary mb-0' },
                'The module no longer holds the error that excluded this event: errors are housekept, and can be '
                + 'deleted once harvested.')),
        card({ label: 'Resubmit or ignore', title: 'Resubmit or ignore' }, decision(exclusion, user))
    ];
}

// ---- Actioned tab ----

async function actionedSearchView() {
    const query = baseQuery();
    ['flow', 'action', 'actionedBy'].forEach((name) => {
        if (params.get(name)) {
            query.set(name, params.get(name));
        }
    });
    const [metadata, result] = await Promise.all([
        get(`rest/metadata/module/${encodeURIComponent(moduleName)}`),
        get(`rest/exclusion/action/?${query}`)
    ]);
    const rows = (result.pagedResults || []).map((action) => [
        h('a', { href: withSelected(action.errorUri), class: 'nowrap' }, formatTime(action.timestamp)),
        action.flowName,
        actionName(action.action),
        action.actionedBy
    ]);
    return [
        tabs(),
        card({ label: 'Search', title: 'Search' }, searchForm('Search actioned exclusions', [
            field('flow', 'Flow', flowSelect(metadata)),
            field('action', 'Action', h('select', { id: 'search-action', name: 'action' },
                h('option', { value: '' }, 'Any action'),
                Object.entries(ACTIONS).map(([stored, label]) =>
                    h('option', { value: stored, selected: stored === value('action') }, label)))),
            field('actionedBy', 'Actioned by', h('input', { id: 'search-actionedBy', name: 'actionedBy', type: 'text',
                value: value('actionedBy') }), 'exact match'),
            field('from', 'From', timeInput('from')),
            field('until', 'Until', timeInput('until'))
        ])),
        card({ label: 'Results', title: 'Actioned exclusions',
            headerExtra: h('span', { class: 'note small text-body-secondary' },
                `Newest first. The module keeps actions for ${ACTION_DAYS_KEPT} days.`) },
            table(['Actioned', 'Flow', 'Action', 'Actioned by'], rows, 'No actioned exclusions match the search.',
                { id: 'results' }),
            pager(result, currentSearch(['exclusion'])))
    ];
}

async function actionView() {
    const crumbs = (label) => breadcrumbs(['Actioned', linkTo(currentSearch(['exclusion']))], [label]);
    const action = await actionIfAny(selectedExclusion);
    if (!action) {
        return [crumbs(`Action ${selectedExclusion}`),
            h('p', { class: 'alert alert-warning banner banner-warning' },
                `There is no action on exclusion ${selectedExclusion} in this module. Actions are kept for ${ACTION_DAYS_KEPT} days.`)];
    }
    return [
        crumbs(`Action on ${action.errorUri}`),
        card({ label: 'Action', title: `${actionName(action.action)} exclusion` },
            details([
                ['Action', actionName(action.action)],
                ['Actioned by', action.actionedBy],
                ['Actioned', formatTime(action.timestamp)],
                ['Flow', modulesLink(action.flowName)],
                ['Error', errorLink(action.errorUri, action.errorUri)]
            ]))
    ];
}

async function render(user) {
    setLoaded(root, false);
    try {
        let view;
        if (selectedExclusion) {
            view = actioned ? await actionView() : await exclusionView(user);
        } else {
            view = actioned ? await actionedSearchView() : await exclusionsSearchView();
        }
        replace(root, view);
    } catch (error) {
        replace(root, h('p', { class: 'note text-body-secondary' }, 'The exclusions could not be loaded.'));
        showError(error);
    } finally {
        setLoaded(root, true);
    }
}

consoleUser.then((user) => {
    if (user) {
        render(user);
    } else {
        replace(root);
        setLoaded(root, true);
    }
});
