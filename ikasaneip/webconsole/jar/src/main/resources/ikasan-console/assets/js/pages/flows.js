/*
 * The Flows page: the module and its flows, one flow and its components, or one component, chosen by the query string
 * (?flow=..., ?flow=...&element=...). Everything comes from the REST API:
 *   GET  rest/metadata/module/{module}                     flows, elements, transitions, startup types
 *   GET  rest/moduleControl/{module}                       flow states and when each flow entered its state
 *   PUT  rest/moduleControl                                start, start paused, pause, resume, stop (write)
 *   PUT  rest/moduleControl/startupMode                    startup type and comment (write)
 * Group actions on the flows ticked in the flows table send the same one-flow requests, once for each flow.
 *   GET/PUT  rest/moduleControl/isActivated, /activator    module activation (admin)
 *   rest/configuration/...                                 configurations, see configuration.js
 *   GET/PUT/DELETE rest/wiretap/trigger(s)                 wiretap triggers (changes need write)
 */
import { get, put, del, moduleName, showError } from '../api.js';
import { act, actMany } from '../actions.js';
import { consoleUser } from '../user.js';
import { hasLevel } from '../roles.js';
import { h, replace, simpleName, details, table, stateLabel, setLoaded, card, fold, breadcrumbs, field, formatTime } from '../dom.js';
import { configurationSection } from '../configuration.js';

const root = document.getElementById('page-body');
const query = new URLSearchParams(window.location.search);
const selectedFlow = query.get('flow');
const selectedElement = query.get('element');

const segment = encodeURIComponent;

const FLOW_ACTIONS = {
    start: ['Start', 'btn-outline-success', 'started'],
    startPause: ['Start paused', 'btn-outline-secondary', 'started paused'],
    pause: ['Pause', 'btn-outline-warning', 'paused'],
    resume: ['Resume', 'btn-outline-success', 'resumed'],
    stop: ['Stop', 'btn-outline-danger', 'stopped']
};

const STARTUP_TYPES = [['MANUAL', 'Manual'], ['AUTOMATIC', 'Automatic'], ['DISABLED', 'Disabled']];

/** The flows ticked before a group action, kept over the reload that follows it so they stay ticked. */
const SELECTION_KEY = 'ikasan-console-selected-flows';

/** How long a wiretap trigger created here keeps the events it stores: 720 minutes is 12 hours. */
const DEFAULT_TIME_TO_LIVE = 720;

/** The four triggers a component can have: a log or a wiretap job, before or after it. */
const TRIGGER_KINDS = [
    { relationship: 'before', jobType: 'loggingJob', listed: 'LogWiretap', label: 'Log before' },
    { relationship: 'after', jobType: 'loggingJob', listed: 'LogWiretap', label: 'Log after' },
    { relationship: 'before', jobType: 'wiretapJob', listed: 'Wiretap', label: 'Wiretap before' },
    { relationship: 'after', jobType: 'wiretapJob', listed: 'Wiretap', label: 'Wiretap after' }
];

/** The actions offered for a flow state, as the JSP console offered them. */
function actionsFor(state) {
    switch (String(state).toLowerCase()) {
        case 'running':
        case 'recovering':
            return ['pause', 'stop'];
        case 'paused':
            return ['resume', 'stop'];
        default:
            return ['start', 'startPause'];
    }
}

function pageLink(flow, element) {
    const params = new URLSearchParams();
    if (flow) {
        params.set('flow', flow);
    }
    if (element) {
        params.set('element', element);
    }
    const search = params.toString();
    return search ? `?${search}` : window.location.pathname;
}

/**
 * A flow's components in the order events pass through them, starting with the consumer. After a router, each of
 * its routes is listed in full before the next one. Components that cannot be reached from the consumer come last.
 */
function orderedElements(flow) {
    const byName = new Map(flow.flowElements.map((element) => [element.componentName, element]));
    const ordered = [];
    const seen = new Set();
    const visit = (name) => {
        if (seen.has(name) || !byName.has(name)) {
            return;
        }
        seen.add(name);
        ordered.push(byName.get(name));
        transitionsFrom(flow, name).forEach((transition) => visit(transition.to));
    };
    if (flow.consumer) {
        visit(flow.consumer.componentName);
    }
    return ordered.concat(flow.flowElements.filter((element) => !seen.has(element.componentName)));
}

/** The class's simple name, or "lambda" for a component written as a lambda, whose class name means nothing. */
function implementationName(implementingClass) {
    return /\$\$Lambda/.test(implementingClass || '') ? 'lambda' : simpleName(implementingClass);
}

function transitionsFrom(flow, name) {
    return (flow.transitions || []).filter((transition) => transition.from === name);
}

function transitionsTo(flow, name) {
    return (flow.transitions || []).filter((transition) => transition.to === name);
}

/** Links to the components before or after one, with the route name when a router chooses between them. */
function componentLinks(flow, transitions, end, other) {
    if (!transitions.length) {
        return h('span', { class: 'text-body-secondary' }, end);
    }
    return h('ul', { class: 'plain-list' }, transitions.map((transition) => h('li', {},
        transition.name && transition.name !== 'default' ? `${transition.name}: ` : '',
        h('a', { href: pageLink(flow.name, transition[other]) }, transition[other]))));
}

/** The wiretap triggers on one component of a flow. */
function triggersOn(triggers, flowName, componentName) {
    return triggers.filter((trigger) => trigger.moduleName === moduleName && trigger.flowName === flowName
        && trigger.flowElementName === componentName);
}

/** The trigger listing names jobs Wiretap and LogWiretap; the create request uses the bean names. */
const isKind = (trigger, kind) => String(trigger.relationship).toLowerCase() === kind.relationship
    && trigger.jobType === kind.listed;

/** Triggers in the order of TRIGGER_KINDS: log before, log after, wiretap before, wiretap after. */
function inKindOrder(triggers) {
    return TRIGGER_KINDS.flatMap((kind) => triggers.filter((trigger) => isKind(trigger, kind)))
        .concat(triggers.filter((trigger) => !TRIGGER_KINDS.some((kind) => isKind(trigger, kind))));
}

const JOB_NAMES = { Wiretap: 'wiretap', LogWiretap: 'log', wiretapJob: 'wiretap', loggingJob: 'log' };

/** Small labels such as "before: wiretap", one for each trigger, or nothing. */
function triggerBadges(triggers) {
    if (!triggers.length) {
        return null;
    }
    return h('span', { class: 'd-inline-flex flex-wrap gap-1' }, inKindOrder(triggers).map((trigger) =>
        h('span', { class: 'badge rounded-pill bg-info-subtle text-info-emphasis border border-info-subtle wiretap-badge' },
            `${String(trigger.relationship).toLowerCase()}: ${JOB_NAMES[trigger.jobType] || trigger.jobType}`)));
}

async function loadModule() {
    const [metadata, control] = await Promise.all([
        get(`rest/metadata/module/${segment(moduleName)}`),
        get(`rest/moduleControl/${segment(moduleName)}`)
    ]);
    const states = new Map((control.flows || []).map((flow) => [flow.name, flow.state]));
    const changes = new Map((control.flows || []).map((flow) => [flow.name, flow.stateChangeTimestamp]));
    return { metadata, states, changes };
}

/** When a flow entered its state, as a time element, or '' when the module does not say. */
function stateSince(timestamp) {
    const text = formatTime(timestamp);
    return text ? h('time', { class: 'state-since nowrap', datetime: new Date(Number(timestamp)).toISOString() }, text) : '';
}

async function loadTriggers() {
    const triggers = await get('rest/wiretap/triggers');
    return Array.isArray(triggers) ? triggers : [];
}

/**
 * The flow's heading on one line: its name, its state, since when it has been in that state and, for write-level
 * users, the buttons that change the state, at the right. It wraps on narrow screens.
 */
function flowHeader(flow, state, since, canWrite, user) {
    return [
        h('h2', {}, flow.name),
        stateLabel(state),
        since != null
            ? h('span', { class: 'state-change text-body-secondary small' }, 'since ', stateSince(since))
            : null,
        canWrite ? h('div', { class: 'ms-auto' }, flowActions(flow.name, state, canWrite, user)) : null
    ];
}

function flowActions(flowName, state, canWrite, user) {
    if (!canWrite) {
        return null;
    }
    return h('div', { class: 'btn-group btn-group-sm button-group', role: 'group', 'aria-label': `Control ${flowName}` },
        actionsFor(state).map((action) => h('button', {
            type: 'button',
            class: `btn ${FLOW_ACTIONS[action][1]}`,
            'data-action': action,
            onclick: () => act(() => put('rest/moduleControl', { moduleName, flowName, action }),
                { successMessage: `${flowName} ${FLOW_ACTIONS[action][2]}.` })
        }, FLOW_ACTIONS[action][0])));
}

// ---- module view ----

async function activationPanel(user) {
    if (!hasLevel(user, 'admin')) {
        return null;
    }
    const activated = String(await get(`rest/moduleControl/isActivated/${segment(moduleName)}`)).trim() === 'activated';
    const action = activated ? 'deactivate' : 'activate';
    return h('div', { class: 'activation d-flex flex-wrap align-items-center gap-3 mt-3 pt-3 border-top' },
        h('span', {}, 'The module is ', h('strong', {}, activated ? 'activated' : 'deactivated'), '.'),
        h('button', {
            type: 'button',
            class: `btn btn-sm ${activated ? 'btn-outline-danger' : 'btn-outline-success'}`,
            onclick: () => {
                if (activated && !window.confirm('Deactivate the module? Its flows stop until it is activated again.')) {
                    return null;
                }
                return act(() => put('rest/moduleControl/activator', { action }),
                    { successMessage: `The module is ${activated ? 'deactivated' : 'activated'}.` });
            }
        }, activated ? 'Deactivate' : 'Activate'));
}

/** The flow names kept by a group action before the page reloaded, or none; reading them forgets them. */
function keptSelection() {
    const raw = window.sessionStorage.getItem(SELECTION_KEY);
    window.sessionStorage.removeItem(SELECTION_KEY);
    try {
        const kept = JSON.parse(raw);
        return kept && kept.module === moduleName && Array.isArray(kept.flows) ? kept.flows : [];
    } catch (ignored) {
        return [];
    }
}

const plural = (count, word) => `${count} ${word}${count === 1 ? '' : 's'}`;

/**
 * Checkboxes to tick flows in the flows table, and a toolbar to act on the ticked flows together: change their state,
 * or set their startup type. Shown only to write-level users. Each group action sends the one-flow request for each
 * ticked flow in turn, in the order of the table. A state change is sent only to the flows whose state allows it, by
 * the same rules as each row's buttons; the others are skipped and named in the message.
 */
function flowSelection(flows, states) {
    const names = flows.map((flow) => flow.name);
    const kept = new Set(keptSelection());
    const boxes = new Map(names.map((name) => [name, h('input', {
        type: 'checkbox',
        class: 'form-check-input flow-select',
        'aria-label': `Select ${name}`,
        checked: kept.has(name),
        onchange: () => update()
    })]));
    const all = h('input', {
        type: 'checkbox',
        id: 'select-all-flows',
        class: 'form-check-input',
        'aria-label': 'Select all flows',
        onchange: () => {
            boxes.forEach((box) => { box.checked = all.checked; });
            update();
        }
    });
    const selected = () => names.filter((name) => boxes.get(name).checked);
    const keepSelection = () => window.sessionStorage.setItem(SELECTION_KEY,
        JSON.stringify({ module: moduleName, flows: selected() }));

    const count = h('span', { id: 'flow-group-count', class: 'fw-semibold', role: 'status', 'aria-live': 'polite' });

    const allows = (action, name) => actionsFor(states.get(name)).includes(action);
    const runAction = (action) => {
        const chosen = selected();
        const allowed = chosen.filter((name) => allows(action, name));
        const skipped = chosen.filter((name) => !allows(action, name));
        const [, , done] = FLOW_ACTIONS[action];
        return actMany(allowed, (flowName) => put('rest/moduleControl', { moduleName, flowName, action }), {
            beforeReload: keepSelection,
            describe: (changed) => `${plural(changed.length, 'flow')} ${done}: ${changed.join(', ')}.`
                + (skipped.length ? ` Skipped ${skipped.length}, whose state does not allow it: `
                    + `${skipped.map((name) => `${name} (${states.get(name) || 'unknown'})`).join(', ')}.` : '')
        });
    };
    const actionButtons = new Map(Object.keys(FLOW_ACTIONS).map((action) => [action, h('button', {
        type: 'button',
        class: `btn ${FLOW_ACTIONS[action][1]}`,
        'data-action': action,
        onclick: () => runAction(action)
    }, FLOW_ACTIONS[action][0])]));

    const type = h('select', { id: 'group-startup-type', class: 'form-select form-select-sm', 'aria-label': 'Startup type',
        onchange: () => update() },
        STARTUP_TYPES.map(([value, label]) => h('option', { value }, label)));
    const comment = h('input', { id: 'group-startup-comment', type: 'text', class: 'form-control form-control-sm',
        'aria-label': 'Comment', 'aria-describedby': 'group-startup-hint', oninput: () => update() });
    const setType = h('button', { type: 'submit', class: 'btn btn-sm btn-primary' }, 'Set startup type');
    const hint = h('div', { id: 'group-startup-hint', class: 'form-text mt-0' });
    const startupForm = h('form', {
        class: 'group-startup d-flex flex-wrap align-items-center gap-2',
        'aria-label': 'Startup type of the selected flows',
        onsubmit: (event) => {
            event.preventDefault();
            const chosen = selected();
            const startupType = type.value;
            const label = STARTUP_TYPES.find(([value]) => value === startupType)[1].toLowerCase();
            if (startupType === 'DISABLED' && !window.confirm(`Disable ${plural(chosen.length, 'flow')}? `
                + 'They cannot be started until their startup type is changed.')) {
                return null;
            }
            return actMany(chosen, (flowName) => put('rest/moduleControl/startupMode',
                { moduleName, flowName, startupType, comment: comment.value }), {
                beforeReload: keepSelection,
                describe: (changed) => `Startup type set to ${label} on ${plural(changed.length, 'flow')}: `
                    + `${changed.join(', ')}.`
            });
        }
    },
        h('span', { class: 'group-label' }, 'Startup type'), type, comment, setType, hint);

    const toolbar = h('div', { id: 'flow-group', class: 'flow-group d-flex flex-wrap align-items-start gap-3 mb-3',
        role: 'group', 'aria-label': 'Selected flows', hidden: true },
        count,
        h('div', { class: 'btn-group btn-group-sm button-group', role: 'group', 'aria-label': 'Control the selected flows' },
            [...actionButtons.values()]),
        startupForm);

    function update() {
        const chosen = selected();
        toolbar.hidden = chosen.length === 0;
        all.checked = chosen.length > 0 && chosen.length === names.length;
        all.indeterminate = chosen.length > 0 && chosen.length < names.length;
        boxes.forEach((box) => {
            const row = box.closest('tr');
            if (row) {
                row.classList.toggle('table-active', box.checked);
            }
        });
        count.textContent = `${chosen.length} of ${plural(names.length, 'flow')} selected`;
        actionButtons.forEach((button, action) => {
            const allowed = chosen.filter((name) => allows(action, name)).length;
            button.disabled = allowed === 0;
            button.title = allowed === 0
                ? 'None of the selected flows is in a state that allows this.'
                : `${FLOW_ACTIONS[action][0]} ${allowed} of the ${chosen.length} selected flows.`;
        });
        const needsComment = type.value === 'DISABLED';
        comment.required = needsComment;
        comment.placeholder = needsComment ? 'Required for Disabled' : 'Optional';
        setType.disabled = chosen.length === 0 || (needsComment && !comment.value.trim());
        hint.textContent = needsComment && !comment.value.trim()
            ? 'Give a comment to disable flows, so others can see why.'
            : 'The comment is saved on every selected flow, replacing its comment.';
    }

    return {
        heading: all,
        box: (name) => boxes.get(name),
        toolbar,
        update
    };
}

async function moduleView(user) {
    const canWrite = hasLevel(user, 'write');
    const { metadata, states, changes } = await loadModule();
    const selection = canWrite && metadata.flows.length ? flowSelection(metadata.flows, states) : null;
    const rows = metadata.flows.map((flow) => [
        selection ? selection.box(flow.name) : null,
        h('a', { href: pageLink(flow.name) }, flow.name),
        flow.consumer ? simpleName(flow.consumer.implementingClass) : '',
        stateLabel(states.get(flow.name)),
        stateSince(changes.get(flow.name)),
        flow.flowStartupType ? flow.flowStartupType.toLowerCase() : '',
        canWrite ? flowActions(flow.name, states.get(flow.name), canWrite, user) : null
    ].filter((cell) => cell !== null));
    const headings = (selection ? [selection.heading] : [])
        .concat(['Flow', 'Consumer', 'State', 'Since', 'Startup'], canWrite ? ['Actions'] : []);
    const flowsTable = table(headings, rows, 'This module has no flows.', { id: 'flows', class:
        `table table-sm table-hover align-middle data-table${selection ? ' selectable' : ''}` });
    if (selection) {
        // the row classes need the rows to exist, so the selection is drawn once the table is built
        selection.update();
    }
    return [
        card({ label: 'Module', title: metadata.name },
            details([
                ['Description', metadata.description],
                ['Version', metadata.version],
                ['Ikasan version', metadata.ikasanVersion]
            ]),
            await activationPanel(user)),
        card({ label: 'Flows', title: 'Flows' },
            selection ? selection.toolbar : null,
            flowsTable),
        metadata.configuredResourceId
            ? configurationSection('Module configuration', 'rest/configuration/module', canWrite, { folded: true })
            : null
    ];
}

// ---- flow view ----

function startupForm(flow, canWrite, user) {
    if (!canWrite) {
        return details([
            ['Startup type', (flow.flowStartupType || 'MANUAL').toLowerCase()],
            ['Comment', flow.flowStartupComment]
        ]);
    }
    const type = h('select', { id: 'startup-type', name: 'startupType' },
        STARTUP_TYPES.map(([value, label]) =>
            h('option', { value, selected: value === (flow.flowStartupType || 'MANUAL') }, label)));
    const comment = h('input', { id: 'startup-comment', name: 'comment', type: 'text',
        value: flow.flowStartupComment ?? '' });
    return h('form', {
        class: 'row g-3 align-items-start',
        onsubmit: (event) => {
            event.preventDefault();
            return act(() => put('rest/moduleControl/startupMode', {
                moduleName, flowName: flow.name, startupType: type.value, comment: comment.value
            }), { successMessage: 'Startup type saved.', section: 'Startup type' });
        }
    },
        h('div', { class: 'col-sm-4 col-lg-3' }, field(type.id, 'Startup type', type, null, 'mb-0')),
        h('div', { class: 'col-sm-8 col-lg-6' },
            field(comment.id, 'Comment', comment, 'Needed when the startup type is Disabled.', 'mb-0')),
        h('div', { class: 'col-12 actions d-flex align-items-center gap-2' },
            h('button', { type: 'submit', class: 'btn btn-primary' }, 'Save')));
}

async function flowView(user) {
    const canWrite = hasLevel(user, 'write');
    const [{ metadata, states, changes }, triggers] = await Promise.all([loadModule(), loadTriggers()]);
    const flow = metadata.flows.find((candidate) => candidate.name === selectedFlow);
    if (!flow) {
        return [breadcrumbs(['Flows', pageLink()], [selectedFlow]),
            h('p', { class: 'alert alert-warning banner banner-warning' }, `There is no flow called ${selectedFlow}.`)];
    }
    const state = states.get(flow.name);
    const startupType = (flow.flowStartupType || 'MANUAL').toLowerCase();
    const startup = startupForm(flow, canWrite, user);
    const startupSection = fold({ label: 'Startup type', title: 'Startup type', summaryValue: startupType }, startup);
    const rows = orderedElements(flow).map((element, index) => [
        String(index + 1),
        h('a', { href: pageLink(flow.name, element.componentName), title: element.implementingClass },
            element.componentName),
        simpleName(element.componentType),
        componentLinks(flow, transitionsFrom(flow, element.componentName), 'end of flow', 'to'),
        triggerBadges(triggersOn(triggers, flow.name, element.componentName)) || '',
        element.configurable ? 'yes' : 'no'
    ]);
    return [
        breadcrumbs(['Flows', pageLink()], [flow.name]),
        card({ label: 'Flow', headerContent: flowHeader(flow, state, changes.get(flow.name), canWrite, user) },
            flow.description ? h('p', { class: 'flow-description text-body-secondary mb-0' }, flow.description) : null),
        startupSection,
        card({ label: 'Components', title: 'Components' },
            h('p', { class: 'note text-body-secondary small' }, 'In the order events pass through them, starting with the '
                + 'consumer. Open a component to see where it sits in the flow, its wiretaps and its configuration.'),
            table(['Step', 'Component', 'Type', 'Next', 'Wiretap', 'Own configuration'], rows,
                'This flow has no components.', { id: 'flow-elements' })),
        configurationSection('Flow configuration',
            `rest/configuration/${segment(moduleName)}/${segment(flow.name)}/flow`, canWrite, { folded: true })
    ];
}

// ---- component view ----

const JOB_LABELS = { Wiretap: 'Wiretap: stores events', LogWiretap: 'Log: writes events to the log' };


/**
 * The component's triggers, from GET rest/wiretap/triggers, and for write-level users one button for each of the
 * four triggers it may have that it does not have yet. Wiretap triggers keep events for
 * DEFAULT_TIME_TO_LIVE minutes; log triggers need nothing more.
 */
function triggerPanel(flow, element, mine, canWrite) {
    const rows = inKindOrder(mine).map((trigger) => {
        const when = String(trigger.relationship).toLowerCase();
        const job = JOB_NAMES[trigger.jobType] || trigger.jobType;
        return [
            `${when === 'before' ? 'Before' : 'After'} the component`,
            JOB_LABELS[trigger.jobType] || trigger.jobType,
            trigger.timeToLive ? `${trigger.timeToLive} min` : '',
            canWrite ? h('button', {
                type: 'button',
                class: 'btn btn-sm btn-outline-danger',
                'aria-label': `Delete ${job} trigger ${when} the component`,
                onclick: () => {
                    if (!window.confirm(`Delete the ${job} trigger ${when} ${element.componentName}?`)) {
                        return null;
                    }
                    return act(() => del(`rest/wiretap/trigger/${segment(trigger.id)}`),
                        { successMessage: 'Trigger deleted.', section: 'Wiretap triggers' });
                }
            }, 'Delete') : null
        ].filter((cell) => cell !== null);
    });

    const create = (kind) => act(() => put('rest/wiretap/trigger', {
        moduleName,
        flowName: flow.name,
        flowElementName: element.componentName,
        relationship: kind.relationship,
        jobType: kind.jobType,
        timeToLive: kind.jobType === 'wiretapJob' ? String(DEFAULT_TIME_TO_LIVE) : null
    }), { successMessage: `${kind.label} ${element.componentName} created.`, section: 'Wiretap triggers' });

    // The REST API would create a second trigger of the same kind in the same place; the console offers only the
    // kinds the component does not have yet.
    const missing = TRIGGER_KINDS.filter((kind) => !mine.some((trigger) => isKind(trigger, kind)));
    const buttons = canWrite ? h('div', { class: 'add-triggers mt-3' },
        missing.length
            ? h('div', { class: 'd-flex flex-wrap gap-2', role: 'group', 'aria-label': 'Add a trigger' },
                missing.map((kind) => h('button', {
                    type: 'button',
                    class: `btn btn-sm ${kind.jobType === 'wiretapJob' ? 'btn-outline-primary' : 'btn-outline-secondary'}`,
                    onclick: () => create(kind)
                }, `Add ${kind.label.toLowerCase()}`)))
            : h('p', { class: 'note text-body-secondary mb-1' }, 'All four triggers are set up on this component.'),
        h('p', { class: 'form-text mb-0' }, 'A component can have one of each: a log trigger before and after it, and a '
            + 'wiretap trigger before and after it. A log trigger writes each event to the module log. A wiretap trigger '
            + `stores each event for ${DEFAULT_TIME_TO_LIVE} minutes (12 hours), to be found under Wiretap events.`))
        : null;

    return card({ label: 'Wiretap triggers', title: 'Wiretap triggers', id: 'wiretap-triggers' },
        table(['Location', 'Type', 'Time to live'].concat(canWrite ? ['Actions'] : []), rows,
            'There are no triggers on this component.', { id: 'triggers' }),
        buttons);
}

async function elementView(user) {
    const canWrite = hasLevel(user, 'write');
    const [{ metadata }, triggers] = await Promise.all([loadModule(), loadTriggers()]);
    const flow = metadata.flows.find((candidate) => candidate.name === selectedFlow);
    const element = flow && flow.flowElements.find((candidate) => candidate.componentName === selectedElement);
    if (!element) {
        return [breadcrumbs(['Flows', pageLink()], [selectedFlow, pageLink(selectedFlow)], [selectedElement]),
            h('p', { class: 'alert alert-warning banner banner-warning' },
                `There is no component called ${selectedElement} in this flow.`)];
    }
    const componentPath = `rest/configuration/${segment(moduleName)}/${segment(flow.name)}/${segment(element.componentName)}`;
    const mine = triggersOn(triggers, flow.name, element.componentName);
    return [
        breadcrumbs(['Flows', pageLink()], [flow.name, pageLink(flow.name)], [element.componentName]),
        card({ label: 'Component', title: element.componentName,
            headerExtra: h('span', { class: 'badge text-bg-light border' }, simpleName(element.componentType)) },
            h('div', { class: 'row g-3' },
                h('div', { class: 'col-lg-6' }, details([
                    ['Step', `${orderedElements(flow).indexOf(element) + 1} of ${flow.flowElements.length}`],
                    ['Implementation', h('code', {}, implementationName(element.implementingClass) === 'lambda'
                        ? 'lambda' : element.implementingClass)],
                    ['Description', element.description]
                ])),
                h('div', { class: 'col-lg-6' }, details([
                    ['Previous', componentLinks(flow, transitionsTo(flow, element.componentName),
                        'nothing: this is the consumer', 'from')],
                    ['Next', componentLinks(flow, transitionsFrom(flow, element.componentName),
                        'nothing: this is the last component', 'to')],
                    ['Wiretap', mine.length
                        ? h('a', { href: '#wiretap-triggers', class: 'text-decoration-none' }, triggerBadges(mine))
                        : h('span', { class: 'text-body-secondary' }, 'none')]
                ])))),
        triggerPanel(flow, element, mine, canWrite),
        configurationSection('Invoker configuration', `${componentPath}/invoker`, canWrite, {
            folded: true,
            note: 'How the flow calls this component. Every component has one, whether or not it has a configuration of its own.'
        }),
        element.configurable
            ? configurationSection('Component configuration', componentPath, canWrite)
            : card({ label: 'Component configuration', title: 'Component configuration' },
                h('p', { class: 'note text-body-secondary mb-0' }, 'This component has no configuration of its own.'))
    ];
}

// ---- page ----

async function render(user) {
    setLoaded(root, false);
    try {
        let content;
        if (selectedFlow && selectedElement) {
            content = await elementView(user);
        } else if (selectedFlow) {
            content = await flowView(user);
        } else {
            content = await moduleView(user);
        }
        replace(root, content);
        await Promise.all([...root.querySelectorAll('section')].map((section) => section.loaded).filter(Boolean));
    } catch (error) {
        replace(root, h('p', { class: 'note text-body-secondary' }, 'The module could not be loaded.'));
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
