/*
 * The Modules page: the module and its flows, one flow and its components, or one component, chosen by the query string
 * (?flow=..., ?flow=...&element=...). Everything comes from the REST API:
 *   GET  rest/metadata/module/{module}                     flows, elements, transitions, startup types
 *   GET  rest/moduleControl/{module}                       flow states and when each flow entered its state
 *   PUT  rest/moduleControl                                start, start paused, pause, resume, stop (write)
 *   PUT  rest/moduleControl/startupMode                    startup type and comment (write)
 *   GET/PUT  rest/moduleControl/isActivated, /activator    module activation (admin)
 *   rest/configuration/...                                 configurations, see configuration.js
 *   GET/PUT/DELETE rest/wiretap/trigger(s)                 wiretap triggers (changes need write)
 */
import { get, put, del, moduleName, showError } from '../api.js';
import { act } from '../actions.js';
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

async function moduleView(user) {
    const canWrite = hasLevel(user, 'write');
    const { metadata, states, changes } = await loadModule();
    const rows = metadata.flows.map((flow) => [
        h('a', { href: pageLink(flow.name) }, flow.name),
        flow.consumer ? simpleName(flow.consumer.implementingClass) : '',
        stateLabel(states.get(flow.name)),
        stateSince(changes.get(flow.name)),
        flow.flowStartupType ? flow.flowStartupType.toLowerCase() : '',
        canWrite ? flowActions(flow.name, states.get(flow.name), canWrite, user) : null
    ].filter((cell) => cell !== null));
    const headings = ['Flow', 'Consumer', 'State', 'Since', 'Startup'].concat(canWrite ? ['Actions'] : []);
    return [
        card({ label: 'Module', title: metadata.name },
            details([
                ['Description', metadata.description],
                ['Version', metadata.version],
                ['Ikasan version', metadata.ikasanVersion]
            ]),
            await activationPanel(user)),
        card({ label: 'Flows', title: 'Flows' },
            table(headings, rows, 'This module has no flows.', { id: 'flows' })),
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
        return [breadcrumbs(['Modules', pageLink()], [selectedFlow]),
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
        breadcrumbs(['Modules', pageLink()], [flow.name]),
        card({ label: 'Flow', title: flow.name, headerExtra: stateLabel(state) },
            flow.description ? h('p', { class: 'text-body-secondary' }, flow.description) : null,
            changes.get(flow.name) != null
                ? h('p', { class: 'state-change text-body-secondary' }, 'In this state since ',
                    stateSince(changes.get(flow.name)), '.')
                : null,
            flowActions(flow.name, state, canWrite, user)
                || h('p', { class: 'mb-0 text-body-secondary' }, `Starts ${startupType === 'automatic'
                    ? 'automatically with the module' : startupType === 'disabled' ? 'never: it is disabled' : 'when a user starts it'}.`)),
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
        return [breadcrumbs(['Modules', pageLink()], [selectedFlow, pageLink(selectedFlow)], [selectedElement]),
            h('p', { class: 'alert alert-warning banner banner-warning' },
                `There is no component called ${selectedElement} in this flow.`)];
    }
    const componentPath = `rest/configuration/${segment(moduleName)}/${segment(flow.name)}/${segment(element.componentName)}`;
    const mine = triggersOn(triggers, flow.name, element.componentName);
    return [
        breadcrumbs(['Modules', pageLink()], [flow.name, pageLink(flow.name)], [element.componentName]),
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
        configurationSection('Invoker configuration', `${componentPath}/invoker`, canWrite, {
            folded: true,
            note: 'How the flow calls this component. Every component has one, whether or not it has a configuration of its own.'
        }),
        element.configurable
            ? configurationSection('Component configuration', componentPath, canWrite)
            : card({ label: 'Component configuration', title: 'Component configuration' },
                h('p', { class: 'note text-body-secondary mb-0' }, 'This component has no configuration of its own.')),
        triggerPanel(flow, element, mine, canWrite)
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
