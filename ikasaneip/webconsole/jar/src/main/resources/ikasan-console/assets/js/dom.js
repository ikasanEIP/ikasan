/*
 * Small helpers for building the page. Text is always set as text, never as HTML, so data from the module cannot
 * inject markup.
 */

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
    return h('dl', { class: 'details' },
        pairs.filter(([, value]) => value !== null && value !== undefined && value !== '')
            .map(([term, value]) => [h('dt', {}, term), h('dd', {}, value)]));
}

/**
 * A table with a header row, in a box that scrolls sideways on narrow screens.
 * Rows are arrays of cells; a cell may be a node or text.
 */
export function table(headings, rows, emptyText, attributes) {
    return h('div', { class: 'table-scroll' }, h('table', { class: 'data-table', ...attributes },
        h('thead', {}, h('tr', {}, headings.map((heading) => h('th', { scope: 'col' }, heading)))),
        h('tbody', {}, rows.length === 0
            ? h('tr', {}, h('td', { colspan: headings.length, class: 'empty' }, emptyText))
            : rows.map((row) => h('tr', {}, row.map((cell) => h('td', {}, cell)))))));
}

/** A coloured label for a flow or job state. */
export function stateLabel(state) {
    const value = String(state || 'unknown');
    return h('span', { class: `state state-${value.toLowerCase().replace(/[^a-z]+/g, '-')}` }, value);
}

/** A short message next to a form, such as "Saved.", that screen readers announce. */
export function status(text) {
    return h('span', { class: 'form-status', role: 'status' }, text);
}

/** Marks the page body as loading or loaded. Browser tests wait for data-loaded. */
export function setLoaded(element, loaded) {
    element.dataset.loaded = loaded ? 'true' : 'false';
    element.setAttribute('aria-busy', loaded ? 'false' : 'true');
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
