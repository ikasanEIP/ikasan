/*
 * Small helpers for building the page. Text is always set as text, never as HTML, so data from the module cannot
 * inject markup.
 */
import { showKeptMessage } from './actions.js';

/**
 * Creates an element. Attributes that are null, undefined or false are left out; true sets an empty attribute.
 * Attributes starting with "on" add event listeners. Children may be nodes, strings, numbers or nested arrays.
 */
export function h(tag, attributes, ...children) {
    const element = document.createElement(tag);
    for (const [name, value] of Object.entries(attributes || {})) {
        if (value === null || value === undefined || value === false) {
            continue;
        }
        if (name.startsWith('on') && typeof value === 'function') {
            element.addEventListener(name.slice(2), value);
        } else if (name === 'class') {
            element.className = value;
        } else if (name === 'value' && 'value' in element) {
            element.value = value;
        } else if (name === 'checked' || name === 'selected') {
            element[name] = Boolean(value);
        } else {
            element.setAttribute(name, value === true ? '' : String(value));
        }
    }
    append(element, children);
    return element;
}

function append(element, children) {
    for (const child of children) {
        if (Array.isArray(child)) {
            append(element, child);
        } else if (child !== null && child !== undefined && child !== false) {
            element.append(child instanceof Node ? child : String(child));
        }
    }
}

/** Replaces the content of an element. */
export function replace(element, ...children) {
    element.replaceChildren();
    append(element, children);
}

/** "org.ikasan.spec.component.endpoint.Consumer" becomes "Consumer"; nested classes keep their own name. */
export function simpleName(className) {
    if (!className) {
        return '';
    }
    const name = className.substring(className.lastIndexOf('.') + 1);
    return name.substring(name.lastIndexOf('$') + 1);
}

/** A definition list from [term, description] pairs, leaving out pairs with no description. */
export function details(pairs) {
    return h('dl', { class: 'details mb-0' },
        pairs.filter(([, value]) => value !== null && value !== undefined && value !== '')
            .map(([term, value]) => [h('dt', {}, term), h('dd', {}, value)]));
}

/**
 * A table with a header row, in a box that scrolls sideways on narrow screens.
 * Rows are arrays of cells; a cell may be a node or text.
 */
export function table(headings, rows, emptyText, attributes) {
    return h('div', { class: 'table-scroll' }, h('table', { class: 'table table-sm table-hover align-middle data-table', ...attributes },
        h('thead', {}, h('tr', {}, headings.map((heading) => h('th', { scope: 'col' }, heading)))),
        h('tbody', {}, rows.length === 0
            ? h('tr', {}, h('td', { colspan: headings.length, class: 'empty' }, emptyText))
            : rows.map((row) => h('tr', {}, row.map((cell) => h('td', {}, cell)))))));
}

const STATE_COLOURS = {
    running: 'text-bg-success',
    paused: 'text-bg-warning',
    recovering: 'text-bg-warning',
    standby: 'text-bg-warning',
    stoppedinerror: 'text-bg-danger',
    'stopped-in-error': 'text-bg-danger',
    error: 'text-bg-danger',
    shutdown: 'text-bg-dark'
};

/** A coloured label for a flow or job state. */
export function stateLabel(state) {
    const value = String(state || 'unknown');
    const key = value.toLowerCase().replace(/[^a-z]+/g, '-');
    const colour = STATE_COLOURS[key] || STATE_COLOURS[key.replace(/-/g, '')] || 'text-bg-secondary';
    return h('span', { class: `state state-${key} badge rounded-pill ${colour}` }, value);
}

/**
 * A page section: a card with a heading. label names the section for screen readers (and browser tests);
 * headerExtra is shown at the right of the heading. headerContent, when given, replaces the heading and must include
 * its own h2; the header then wraps on narrow screens. The body is left out when it has nothing in it.
 */
export function card({ label, title, id, headerExtra, headerContent }, ...body) {
    const header = headerContent
        ? h('div', { class: 'card-header d-flex flex-wrap align-items-center gap-2' }, headerContent)
        : h('div', { class: 'card-header d-flex align-items-center gap-2' }, h('h2', {}, title),
            headerExtra ? h('div', { class: 'ms-auto' }, headerExtra) : null);
    const content = body.flat(Infinity).filter((part) => part !== null && part !== undefined && part !== false && part !== '');
    return h('section', { class: 'card', 'aria-label': label, id },
        header,
        content.length ? h('div', { class: 'card-body' }, content) : null);
}

/**
 * A section that is folded away until the user opens it, for forms that are not the point of the page.
 * summaryValue is shown in the closed heading, so the user can see the current value without opening it.
 */
export function fold({ label, title, id, open = false, summaryValue }, ...body) {
    return h('section', { class: 'fold-section', 'aria-label': label, id },
        h('details', { class: 'card fold', open },
            h('summary', { class: 'card-header' }, h('h2', {}, title),
                summaryValue ? h('span', { class: 'summary-value' }, summaryValue) : null),
            h('div', { class: 'card-body' }, body)));
}

/** Breadcrumbs from [label, href] pairs; the last one is the current page. */
export function breadcrumbs(...items) {
    return h('nav', { class: 'breadcrumbs', 'aria-label': 'Breadcrumbs' },
        h('ol', { class: 'breadcrumb mb-3' }, items.map(([label, href], index) =>
            h('li', { class: `breadcrumb-item${index === items.length - 1 ? ' active' : ''}` },
                index === items.length - 1 ? h('span', { 'aria-current': 'page' }, label) : h('a', { href }, label)))));
}

/** A labelled form field in Bootstrap's layout. Checkboxes get the label after the box. */
export function field(id, label, control, hint, extraClass = '') {
    const isCheckbox = control.type === 'checkbox';
    if (isCheckbox) {
        control.classList.add('form-check-input');
        return h('div', { class: `field form-check mb-3 ${extraClass}` },
            control, h('label', { class: 'form-check-label', for: id }, label),
            hint ? h('div', { class: 'form-text hint', id: `${id}-hint` }, hint) : null);
    }
    control.classList.add(control.tagName === 'SELECT' ? 'form-select' : 'form-control');
    if (hint) {
        control.setAttribute('aria-describedby', `${id}-hint`);
    }
    return h('div', { class: `field mb-3 ${extraClass}` },
        h('label', { class: 'form-label', for: id }, label),
        control,
        hint ? h('div', { class: 'form-text hint', id: `${id}-hint` }, hint) : null);
}

/** A short message next to a form, such as "Saved.", that screen readers announce. */
export function status(text) {
    return h('span', { class: 'form-status small', role: 'status' }, text);
}

let keptMessageShown = false;

/**
 * Marks the page body as loading or loaded. Browser tests wait for data-loaded. The first time the page has loaded,
 * the message kept over a reload (see actions.js) is shown.
 */
export function setLoaded(element, loaded) {
    element.dataset.loaded = loaded ? 'true' : 'false';
    element.setAttribute('aria-busy', loaded ? 'false' : 'true');
    if (loaded && !keptMessageShown) {
        keptMessageShown = true;
        showKeptMessage();
    }
}

/** A problem with what the user entered in one field. */
export class FieldProblem extends Error {
    constructor(control, message) {
        super(message);
        this.control = control;
    }
}

/** Marks a field as wrong, with the message under it, in Bootstrap's style. */
export function markInvalid(control, message) {
    control.classList.add('is-invalid');
    control.setAttribute('aria-invalid', 'true');
    const feedback = h('div', { class: 'invalid-feedback', 'data-generated': 'true', id: `${control.id || control.name}-problem` }, message);
    const group = control.closest('.input-group');
    if (group) {
        group.classList.add('has-validation');
        group.append(feedback);
    } else {
        control.after(feedback);
    }
    control.setAttribute('aria-describedby', [control.getAttribute('aria-describedby'), feedback.id].filter(Boolean).join(' '));
}

/** Removes the marks markInvalid added inside container. */
export function clearInvalid(container) {
    container.querySelectorAll('.invalid-feedback[data-generated]').forEach((feedback) => {
        const control = container.querySelector(`[aria-describedby~="${CSS.escape(feedback.id)}"]`);
        if (control) {
            const rest = control.getAttribute('aria-describedby').split(' ').filter((id) => id !== feedback.id);
            if (rest.length) {
                control.setAttribute('aria-describedby', rest.join(' '));
            } else {
                control.removeAttribute('aria-describedby');
            }
        }
        feedback.remove();
    });
    container.querySelectorAll('.is-invalid').forEach((control) => {
        control.classList.remove('is-invalid');
        control.removeAttribute('aria-invalid');
    });
}

/**
 * Marks every problem found in a form, moves focus to the first one and says in the error banner how many there are.
 * Returns true when there were problems.
 */
export function reportProblems(problems, showError) {
    if (!problems.length) {
        return false;
    }
    problems.forEach((problem) => markInvalid(problem.control, problem.message));
    problems[0].control.focus();
    showError(new Error(problems.length === 1 ? problems[0].message
        : `${problems.length} fields need correcting: ${problems.map((problem) => problem.message).join(' ')}`));
    return true;
}

const pad = (number) => String(number).padStart(2, '0');

/**
 * A time as local "yyyy-MM-dd HH:mm:ss", or '' when there is none. The REST API gives times either as
 * milliseconds or as ISO 8601 text, depending on the endpoint.
 */
export function formatTime(time) {
    if (time === null || time === undefined || time === '') {
        return '';
    }
    const date = new Date(typeof time === 'number' || /^\d+$/.test(String(time)) ? Number(time) : String(time));
    if (Number.isNaN(date.getTime())) {
        return '';
    }
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} `
        + `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}
