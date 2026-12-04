/*
 * The Modules page: the module and its flows, one flow and its components, or one component, chosen by the query string
 * (?flow=..., ?flow=...&element=...). Everything comes from the REST API:
 *   GET  rest/metadata/module/{module}                     flows, elements, transitions, startup types
 *   GET  rest/moduleControl/{module}                       flow states
 *   PUT  rest/moduleControl                                start, start paused, pause, resume, stop (write)
 *   PUT  rest/moduleControl/startupMode                    startup type and comment (write)
 *   GET/PUT  rest/moduleControl/isActivated, /activator    module activation (admin)
 *   rest/configuration/...                                 configurations, see configuration.js
 *   GET/PUT/DELETE rest/wiretap/trigger(s)                 wiretap triggers (changes need write)
 */
import { get, put, del, moduleName, showError, clearError } from '../api.js';
import { consoleUser } from '../user.js';
import { hasLevel } from '../roles.js';
import { h, replace, simpleName, details, table, stateLabel, status, setLoaded } from '../dom.js';
import { configurationSection } from '../configuration.js';

const root = document.getElementById('page-body');
const query = new URLSearchParams(window.location.search);
const selectedFlow = query.get('flow');
const selectedElement = query.get('element');

const segment = encodeURIComponent;

const FLOW_ACTIONS = {
    start: 'Start',
    startPause: 'Start paused',
    pause: 'Pause',
    resume: 'Resume',
    stop: 'Stop'
};

const STARTUP_TYPES = [['MANUAL', 'Manual'], ['AUTOMATIC', 'Automatic'], ['DISABLED', 'Disabled']];

const TRIGGER_JOBS = [['wiretapJob', 'Wiretap (store events)'], ['loggingJob', 'Log (write events to the log)']];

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

function breadcrumbs(...items) {
    return h('nav', { class: 'breadcrumbs', 'aria-label': 'Breadcrumbs' },
        h('ol', {}, items.map(([label, href], index) => h('li', {},
            index === items.length - 1 ? h('span', { 'aria-current': 'page' }, label) : h('a', { href }, label)))));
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
        return end;
    }
    return h('ul', { class: 'plain-list' }, transitions.map((transition) => h('li', {},
        transition.name && transition.name !== 'default' ? `${transition.name}: ` : '',
        h('a', { href: pageLink(flow.name, transition[other]) }, transition[other]))));
}

async function loadModule() {
    const [metadata, control] = await Promise.all([
        get(`rest/metadata/module/${segment(moduleName)}`),
        get(`rest/moduleControl/${segment(moduleName)}`)
    ]);
    const states = new Map((control.flows || []).map((flow) => [flow.name, flow.state]));
    return { metadata, states };
}

/**
 * Runs an action that changes the module, then shows the page again. The page is marked as loading before the
 * request is sent, so that nothing can be clicked twice while it runs. When a form is refused, the form keeps what
 * the user entered (keepFormOnError) instead of being shown again from the module.
 */
async function act(user, operation, { successMessage, keepFormOnError = false } = {}) {
    setLoaded(root, false);
    clearError();
    let message;
    try {
        await operation();
        message = successMessage;
    } catch (error) {
        showError(error);
        if (keepFormOnError) {
            setLoaded(root, true);
            return;
        }
    }
    await render(user, message);
}

function flowActions(flowName, state, canWrite, user) {
    if (!canWrite) {
        return null;
    }
    return h('div', { class: 'button-group', role: 'group', 'aria-label': `Control ${flowName}` },
        actionsFor(state).map((action) => h('button', {
            type: 'button',
            class: 'button small',
            'data-action': action,
            onclick: (event) => {
                event.currentTarget.disabled = true;
                return act(user, () => put('rest/moduleControl', { moduleName, flowName, action }));
            }
        }, FLOW_ACTIONS[action])));
}

// ---- module view ----

async function activationPanel(user) {
    if (!hasLevel(user, 'admin')) {
        return null;
    }
    const activated = String(await get(`rest/moduleControl/isActivated/${segment(moduleName)}`)).trim() === 'activated';
    const action = activated ? 'deactivate' : 'activate';
    return h('div', { class: 'activation' },
        h('span', {}, 'The module is ', h('strong', {}, activated ? 'activated' : 'deactivated'), '.'),
        h('button', {
            type: 'button',
            class: `button small${activated ? ' danger' : ''}`,
            onclick: () => {
                if (activated && !window.confirm('Deactivate the module? Its flows stop until it is activated again.')) {
                    return null;
                }
                return act(user, () => put('rest/moduleControl/activator', { action }));
            }
        }, activated ? 'Deactivate' : 'Activate'));
}

async function moduleView(user) {
    const canWrite = hasLevel(user, 'write');
    const { metadata, states } = await loadModule();
    const rows = metadata.flows.map((flow) => [
        h('a', { href: pageLink(flow.name) }, flow.name),
        flow.consumer ? simpleName(flow.consumer.implementingClass) : '',
        stateLabel(states.get(flow.name)),
        flow.flowStartupType ? flow.flowStartupType.toLowerCase() : '',
        canWrite ? flowActions(flow.name, states.get(flow.name), canWrite, user) : null
    ].filter((cell) => cell !== null));
    const headings = ['Flow', 'Consumer', 'State', 'Startup'].concat(canWrite ? ['Actions'] : []);
    return [
        h('section', { class: 'panel', 'aria-label': 'Module' },
            h('h2', {}, metadata.name),
            details([
                ['Description', metadata.description],
                ['Version', metadata.version],
                ['Ikasan version', metadata.ikasanVersion]
            ]),
            await activationPanel(user)),
        h('section', { class: 'panel', 'aria-label': 'Flows' },
            h('h2', {}, 'Flows'),
            table(headings, rows, 'This module has no flows.', { id: 'flows' })),
        metadata.configuredResourceId
            ? configurationSection('Module configuration', 'rest/configuration/module', canWrite)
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
        value: flow.flowStartupComment ?? '', 'aria-describedby': 'startup-comment-hint' });
    const formStatus = status('');
    return h('form', {
        class: 'inline-form',
        onsubmit: (event) => {
            event.preventDefault();
            return act(user, () => put('rest/moduleControl/startupMode', {
                moduleName, flowName: flow.name, startupType: type.value, comment: comment.value
            }), { successMessage: 'Saved.', keepFormOnError: true });
        }
    },
        h('div', { class: 'field' }, h('label', { for: type.id }, 'Startup type'), type),
        h('div', { class: 'field grow' }, h('label', { for: comment.id }, 'Comment'), comment,
            h('span', { id: 'startup-comment-hint', class: 'hint' }, 'Needed when the startup type is Disabled.')),
        h('div', { class: 'actions' }, h('button', { type: 'submit', class: 'button primary' }, 'Save'), formStatus));
}

async function flowView(user, message) {
    const canWrite = hasLevel(user, 'write');
    const { metadata, states } = await loadModule();
    const flow = metadata.flows.find((candidate) => candidate.name === selectedFlow);
    if (!flow) {
        return [breadcrumbs(['Modules', pageLink()], [selectedFlow]),
            h('p', { class: 'banner banner-warning' }, `There is no flow called ${selectedFlow}.`)];
    }
    const state = states.get(flow.name);
    const startup = startupForm(flow, canWrite, user);
    if (message) {
        const formStatus = startup.querySelector('.form-status');
        if (formStatus) {
            formStatus.textContent = message;
        }
    }
    const rows = orderedElements(flow).map((element, index) => [
        String(index + 1),
        h('a', { href: pageLink(flow.name, element.componentName) }, element.componentName),
        simpleName(element.componentType),
        h('span', { title: element.implementingClass }, implementationName(element.implementingClass)),
        componentLinks(flow, transitionsFrom(flow, element.componentName), 'end of flow', 'to'),
        element.configurable ? 'yes' : 'no'
    ]);
    return [
        breadcrumbs(['Modules', pageLink()], [flow.name]),
        h('section', { class: 'panel', 'aria-label': 'Flow' },
            h('h2', {}, flow.name),
            flow.description ? h('p', {}, flow.description) : null,
            h('div', { class: 'flow-state' }, stateLabel(state),
                flowActions(flow.name, state, canWrite, user)),
            startup),
        h('section', { class: 'panel', 'aria-label': 'Components' },
            h('h2', {}, 'Components'),
            h('p', { class: 'note' }, 'In the order events pass through them, starting with the consumer. '
                + 'Open a component to see its configuration and its invoker configuration.'),
            table(['Step', 'Component', 'Type', 'Implementation', 'Next', 'Own configuration'], rows,
                'This flow has no components.', { id: 'flow-elements' })),
        configurationSection('Flow configuration',
            `rest/configuration/${segment(moduleName)}/${segment(flow.name)}/flow`, canWrite)
    ];
}

// ---- component view ----

/** The invoker configuration: how the flow calls the component. Every component has one. */
function invokerSection(componentPath, canWrite) {
    const section = configurationSection('Invoker configuration', `${componentPath}/invoker`, canWrite);
    section.querySelector('h2').after(h('p', { class: 'note' },
        'How the flow calls this component. It is set for each component, whether or not the component has a configuration of its own.'));
    return section;
}

function triggerPanel(flow, element, triggers, canWrite, user) {
    const mine = triggers.filter((trigger) =>
        trigger.moduleName === moduleName && trigger.flowName === flow.name
        && trigger.flowElementName === element.componentName);
    const rows = mine.map((trigger) => [
        String(trigger.relationship).toLowerCase(),
        trigger.jobType,
        trigger.timeToLive ? `${trigger.timeToLive} min` : '',
        canWrite ? h('button', {
            type: 'button',
            class: 'button small danger',
            'aria-label': `Delete ${String(trigger.relationship).toLowerCase()} trigger ${trigger.id}`,
            onclick: () => act(user, () => del(`rest/wiretap/trigger/${segment(trigger.id)}`))
        }, 'Delete') : null
    ].filter((cell) => cell !== null));

    const panel = h('section', { class: 'panel', 'aria-label': 'Wiretap triggers' },
        h('h2', {}, 'Wiretap triggers'),
        table(['When', 'Job', 'Time to live'].concat(canWrite ? ['Actions'] : []), rows, 'There are no triggers on this component.', { id: 'triggers' }));

    if (canWrite) {
        const relationship = h('select', { id: 'trigger-relationship' },
            h('option', { value: 'before' }, 'Before the component'),
            h('option', { value: 'after' }, 'After the component'));
        const job = h('select', { id: 'trigger-job' },
            TRIGGER_JOBS.map(([value, label]) => h('option', { value }, label)));
        const timeToLive = h('input', { id: 'trigger-ttl', type: 'number', min: '1', step: '1', value: '60' });
        const ttlField = h('div', { class: 'field' }, h('label', { for: timeToLive.id }, 'Time to live (minutes)'), timeToLive);
        job.addEventListener('change', () => { ttlField.hidden = job.value !== 'wiretapJob'; });
        panel.append(h('form', {
            class: 'inline-form',
            'aria-label': 'Create trigger',
            onsubmit: (event) => {
                event.preventDefault();
                return act(user, () => put('rest/wiretap/trigger', {
                    moduleName,
                    flowName: flow.name,
                    flowElementName: element.componentName,
                    relationship: relationship.value,
                    jobType: job.value,
                    timeToLive: job.value === 'wiretapJob' ? timeToLive.value : null
                }), { keepFormOnError: true });
            }
        },
            h('div', { class: 'field' }, h('label', { for: relationship.id }, 'When'), relationship),
            h('div', { class: 'field' }, h('label', { for: job.id }, 'Job'), job),
            ttlField,
            h('div', { class: 'actions' }, h('button', { type: 'submit', class: 'button primary' }, 'Create trigger'))));
    }
    return panel;
}

async function elementView(user) {
    const canWrite = hasLevel(user, 'write');
    const [{ metadata }, triggers] = await Promise.all([loadModule(), get('rest/wiretap/triggers')]);
    const flow = metadata.flows.find((candidate) => candidate.name === selectedFlow);
    const element = flow && flow.flowElements.find((candidate) => candidate.componentName === selectedElement);
    if (!element) {
        return [breadcrumbs(['Modules', pageLink()], [selectedFlow, pageLink(selectedFlow)], [selectedElement]),
            h('p', { class: 'banner banner-warning' }, `There is no component called ${selectedElement} in this flow.`)];
    }
    const componentPath = `rest/configuration/${segment(moduleName)}/${segment(flow.name)}/${segment(element.componentName)}`;
    return [
        breadcrumbs(['Modules', pageLink()], [flow.name, pageLink(flow.name)], [element.componentName]),
        h('section', { class: 'panel', 'aria-label': 'Component' },
            h('h2', {}, element.componentName),
            details([
                ['Step', `${orderedElements(flow).indexOf(element) + 1} of ${flow.flowElements.length}`],
                ['Type', simpleName(element.componentType)],
                ['Implementation', h('code', {}, element.implementingClass)],
                ['Description', element.description],
                ['Previous', componentLinks(flow, transitionsTo(flow, element.componentName),
                    'nothing: this is the consumer', 'from')],
                ['Next', componentLinks(flow, transitionsFrom(flow, element.componentName),
                    'nothing: this is the last component', 'to')]
            ])),
        element.configurable
            ? configurationSection('Component configuration', componentPath, canWrite)
            : h('section', { class: 'panel', 'aria-label': 'Component configuration' },
                h('h2', {}, 'Component configuration'),
                h('p', { class: 'note' }, 'This component has no configuration of its own.')),
        invokerSection(componentPath, canWrite),
        triggerPanel(flow, element, Array.isArray(triggers) ? triggers : [], canWrite, user)
    ];
}

// ---- page ----

async function render(user, message) {
    setLoaded(root, false);
    try {
        let content;
        if (selectedFlow && selectedElement) {
            content = await elementView(user);
        } else if (selectedFlow) {
            content = await flowView(user, message);
        } else {
            content = await moduleView(user);
        }
        replace(root, content);
        await Promise.all([...root.querySelectorAll('section')].map((section) => section.loaded).filter(Boolean));
    } catch (error) {
        replace(root, h('p', { class: 'note' }, 'The module could not be loaded.'));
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
