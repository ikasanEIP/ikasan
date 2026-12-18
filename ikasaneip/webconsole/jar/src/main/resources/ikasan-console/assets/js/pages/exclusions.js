/*
 * The Exclusions page. Two tabs, each a search kept in the address bar:
 * - Exclusions: the events the flows excluded, waiting to be resubmitted or ignored (?exclusion={errorUri} for one);
 * - Actioned (?tab=actioned): what users resubmitted or ignored, by whom and when (?tab=actioned&exclusion={errorUri}
 *   for what was done with one exclusion; "action" is the Actioned tab's search filter).
 * A write-level user can resubmit or ignore an exclusion that has not been harvested to the Dashboard. Both delete the
 * exclusion, so after either the page opens what was done instead of reloading. They can also tick several exclusions
 * in the search results and resubmit or ignore them together: one request each, oldest first, asking after a failure
 * whether to skip it, retry it or stop; then the search reloads.
 *   GET rest/exclusion/?pageNumber&pageSize&orderBy&orderAscending&flow&identifier&fromDateTime&untilDateTime
 *   GET rest/exclusion/{errorUri}
 *   GET rest/error/uris?uri=..&uri=..    the component and message of each exclusion's error, one request a page
 *   GET rest/exclusion/action/?pageNumber&pageSize&orderBy&orderAscending&flow&action&actionedBy&fromDateTime&untilDateTime
 *   GET rest/exclusion/action/{errorUri}
 *   PUT rest/resubmission                { moduleName, flowName, errorUri, action: resubmit | ignore }
 *   GET rest/metadata/module/{module}    flow names for the search forms
 */
import { get, put, moduleName, showError } from '../api.js';
import { act, actInOrder } from '../actions.js';
import { askAfterFailure } from '../dialog.js';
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

const plural = (count, word) => `${count} ${word}${count === 1 ? '' : 's'}`;

/** An exclusion as the group actions name it: its event id and when it was excluded. */
const exclusionName = (exclusion) => `${exclusion.identifier} (${formatTime(exclusion.timestamp)})`;

/** The group actions: what each one sends, asks and says. */
const GROUP_ACTIONS = {
    resubmit: {
        label: 'Resubmit',
        style: 'btn-primary',
        question: (count) => `Resubmit ${plural(count, 'event')}, oldest first? Each is sent back into its flow, one at a time.`,
        failed: 'Resubmitting failed',
        notDone: 'was not resubmitted',
        done: (count) => `Resubmitted ${plural(count, 'event')}, oldest first`
    },
    ignore: {
        label: 'Ignore',
        style: 'btn-outline-danger',
        question: (count) => `Ignore ${plural(count, 'event')}? They are dropped and are not processed.`,
        failed: 'Ignoring failed',
        notDone: 'was not ignored',
        done: (count) => `Ignored ${plural(count, 'event')}`
    }
};

/**
 * The selected exclusions in the order to action them: oldest first, by when each was excluded. Two excluded at the
 * same time keep the module's order, which is newest first, reversed.
 */
function oldestFirst(exclusions) {
    return exclusions.map((exclusion, index) => ({ exclusion, index }))
        .sort((a, b) => (Number(a.exclusion.timestamp) - Number(b.exclusion.timestamp)) || (b.index - a.index))
        .map(({ exclusion }) => exclusion);
}

/**
 * Checkboxes to tick exclusions in the results, and a bar to resubmit or ignore the ticked ones together. Shown only
 * to write-level users. Harvested exclusions cannot be ticked: the Dashboard actions them.
 */
function exclusionSelection(exclusions) {
    const actionable = exclusions.filter((exclusion) => !exclusion.harvested);
    const boxes = new Map(exclusions.map((exclusion) => [exclusion, h('input', {
        type: 'checkbox',
        class: 'form-check-input exclusion-select',
        'aria-label': `Select event ${exclusionName(exclusion)}`,
        disabled: Boolean(exclusion.harvested),
        title: exclusion.harvested ? 'Harvested to the Dashboard: resubmit or ignore it from the Dashboard.' : null,
        onchange: () => update()
    })]));
    const all = h('input', {
        type: 'checkbox',
        id: 'select-all-exclusions',
        class: 'form-check-input',
        'aria-label': 'Select all exclusions',
        disabled: actionable.length === 0,
        onchange: () => {
            actionable.forEach((exclusion) => { boxes.get(exclusion).checked = all.checked; });
            update();
        }
    });
    const selected = () => actionable.filter((exclusion) => boxes.get(exclusion).checked);
    const count = h('span', { id: 'exclusion-group-count', class: 'fw-semibold', role: 'status', 'aria-live': 'polite' });

    const run = (action) => {
        const chosen = oldestFirst(selected());
        const words = GROUP_ACTIONS[action];
        if (!chosen.length || !window.confirm(words.question(chosen.length))) {
            return null;
        }
        return actInOrder(chosen, (exclusion) => resubmission(exclusion, action), {
            name: exclusionName,
            onFailure: (exclusion, error, remaining) => askAfterFailure({
                title: words.failed,
                what: `Event ${exclusion.identifier} in ${exclusion.flowName}, excluded `
                    + `${formatTime(exclusion.timestamp)}, ${words.notDone}.`,
                reason: error instanceof Error ? error.message : String(error),
                remaining
            }),
            describe: (changed, skipped, stopped) => `${words.done(changed.length)}: ${changed.join(', ')}.`
                + (skipped.length ? ` Skipped ${skipped.length}: ${skipped.map(({ name }) => name).join(', ')}.` : '')
                + (stopped ? ` Stopped at ${stopped.name}: ${plural(stopped.count, 'event')} left as `
                    + `${stopped.count === 1 ? 'it was' : 'they were'}.` : '')
        });
    };
    const buttons = Object.entries(GROUP_ACTIONS).map(([action, words]) => h('button', {
        type: 'button',
        class: `btn btn-sm ${words.style}`,
        'data-action': action,
        onclick: () => run(action)
    }, words.label));

    const bar = h('div', { id: 'exclusion-group', class: 'selection-bar d-flex flex-wrap align-items-center gap-3 mb-3',
        role: 'group', 'aria-label': 'Selected exclusions', hidden: true },
        count,
        h('span', { class: 'note small text-body-secondary' }, 'Processed oldest first, one at a time.'),
        h('div', { class: 'd-flex gap-2 ms-auto' }, buttons));

    function update() {
        const chosen = selected();
        bar.hidden = chosen.length === 0;
        all.checked = chosen.length > 0 && chosen.length === actionable.length;
        all.indeterminate = chosen.length > 0 && chosen.length < actionable.length;
        boxes.forEach((box) => {
            const row = box.closest('tr');
            if (row) {
                row.classList.toggle('table-active', box.checked);
            }
        });
        count.textContent = `${chosen.length} of ${plural(actionable.length, 'exclusion')} selected`;
    }

    return { heading: all, box: (exclusion) => boxes.get(exclusion), bar, update };
}

async function exclusionsSearchView(user) {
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
    const selection = hasLevel(user, 'write') && exclusions.length ? exclusionSelection(exclusions) : null;
    const rows = exclusions.map((exclusion) => {
        const error = errors.get(exclusion.errorUri);
        return [
            selection ? selection.box(exclusion) : null,
            h('a', { href: withSelected(exclusion.errorUri), class: 'nowrap' }, formatTime(exclusion.timestamp)),
            exclusion.flowName,
            error ? error.flowElementName : notHeld('Unknown'),
            error ? error.errorMessage : notHeld('The module no longer holds the error.'),
            exclusion.identifier,
            exclusion.harvested ? 'Yes' : 'No'
        ].filter((cell) => cell !== null);
    });
    const headings = (selection ? [selection.heading] : [])
        .concat(['Excluded', 'Flow', 'Component', 'Error', 'Event id', 'Harvested']);
    const resultsTable = table(headings, rows, 'No exclusions match the search.', { id: 'results',
        class: `table table-sm table-hover align-middle data-table${selection ? ' selectable' : ''}` });
    if (selection) {
        // the row classes need the rows to exist, so the selection is drawn once the table is built
        selection.update();
    }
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
            selection ? selection.bar : null,
            resultsTable,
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
            view = actioned ? await actionedSearchView() : await exclusionsSearchView(user);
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
