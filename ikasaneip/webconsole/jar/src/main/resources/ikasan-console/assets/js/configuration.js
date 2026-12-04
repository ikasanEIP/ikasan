/*
 * Shows and edits a configuration from GET /rest/configuration/..., the module's, a flow's, a component's or an
 * invoker's. GET returns the default configuration when none is stored, so saving it creates the stored one.
 * Users with the write level can save and delete; others see the values read only.
 *
 * Each parameter gets a field of its own kind: a checkbox, a whole number, a password, text, a list of text items, or
 * a map of text keys to text values. What the user entered is checked in the browser and turned into the JSON the
 * REST API expects (lists and maps hold text only). Saving or deleting reloads the page (see actions.js).
 */
import { get, put, del, showError, clearError } from './api.js';
import { h, replace, card, fold, field, FieldProblem, clearInvalid, reportProblems } from './dom.js';
import { act } from './actions.js';

const PARAMETER = 'org.ikasan.configurationService.model.ConfigurationParameter';

const TYPES = {
    [`${PARAMETER}BooleanImpl`]: 'boolean',
    [`${PARAMETER}IntegerImpl`]: 'integer',
    [`${PARAMETER}LongImpl`]: 'integer',
    [`${PARAMETER}MaskedStringImpl`]: 'masked',
    [`${PARAMETER}ListImpl`]: 'list',
    [`${PARAMETER}MapImpl`]: 'map'
};

function typeOf(parameter) {
    return TYPES[parameter.implementingClass] || 'string';
}

let nextId = 0;

const asText = (value) => (value === null || value === undefined ? '' : String(value));

/**
 * The rows of a list or map editor, with Add and Remove buttons for users who may write. Each row is a group of
 * text inputs; labels for screen readers are numbered and renumbered when a row is removed.
 */
function rowsEditor({ id, name, canWrite, columns, rows, addLabel, emptyText, hint }) {
    const list = h('div', { class: 'editor-rows' });
    const empty = h('p', { class: 'note small text-body-secondary mb-2' }, emptyText);

    const renumber = () => {
        [...list.children].forEach((row, index) => {
            row.querySelectorAll('input').forEach((input, column) => {
                input.setAttribute('aria-label', `${name} ${columns[column]} ${index + 1}`);
                input.id = `${id}-${index}-${column}`;
            });
            const remove = row.querySelector('button');
            if (remove) {
                remove.setAttribute('aria-label', `Remove ${name} ${columns.length === 1 ? 'item' : 'entry'} ${index + 1}`);
            }
        });
        empty.hidden = list.children.length > 0;
    };

    const addRow = (values) => {
        const inputs = columns.map((column, index) => h('input', {
            type: 'text',
            class: 'form-control',
            placeholder: columns.length > 1 ? column : null,
            disabled: !canWrite,
            value: asText(values[index])
        }));
        const row = h('div', { class: 'input-group mb-2 editor-row' },
            columns.length > 1 ? [inputs[0], h('span', { class: 'input-group-text' }, '='), inputs[1]] : inputs,
            canWrite ? h('button', {
                type: 'button',
                class: 'btn btn-outline-secondary',
                onclick: () => { row.remove(); renumber(); }
            }, 'Remove') : null);
        list.append(row);
        renumber();
        return inputs[0];
    };

    rows.forEach(addRow);
    renumber();

    const editor = h('fieldset', { class: `field editor mb-3`, id },
        h('legend', { class: 'form-label fs-6 mb-2' }, name),
        list,
        empty,
        canWrite ? h('button', {
            type: 'button',
            class: 'btn btn-sm btn-outline-primary',
            onclick: () => addRow(columns.map(() => '')).focus()
        }, addLabel) : null,
        h('div', { class: 'form-text hint' }, hint));
    editor.rowInputs = () => [...list.children].map((row) => [...row.querySelectorAll('input')]);
    return editor;
}

function listEditor(parameter, id, canWrite) {
    const items = Array.isArray(parameter.value) ? parameter.value : [];
    const editor = rowsEditor({ id, name: parameter.name, canWrite, columns: ['item'], rows: items.map((item) => [item]),
        addLabel: 'Add item', emptyText: 'No items.', hint: parameter.description || 'Each item is text.' });
    editor.readValue = () => {
        const problems = [];
        const value = editor.rowInputs().map(([input], index) => {
            if (input.value.trim() === '') {
                problems.push(new FieldProblem(input, `${parameter.name} item ${index + 1} is empty: fill it in or remove it.`));
            }
            return input.value;
        });
        if (problems.length) {
            throw problems;
        }
        return value;
    };
    return editor;
}

function mapEditor(parameter, id, canWrite) {
    const entries = parameter.value && typeof parameter.value === 'object' ? Object.entries(parameter.value) : [];
    const editor = rowsEditor({ id, name: parameter.name, canWrite, columns: ['key', 'value'], rows: entries,
        addLabel: 'Add entry', emptyText: 'No entries.', hint: parameter.description || 'Each key and value is text.' });
    editor.readValue = () => {
        const problems = [];
        const value = {};
        editor.rowInputs().forEach(([key, entry], index) => {
            const name = key.value.trim();
            if (name === '') {
                problems.push(new FieldProblem(key, `${parameter.name} entry ${index + 1} has no key.`));
            } else if (Object.hasOwn(value, name)) {
                problems.push(new FieldProblem(key, `${parameter.name} has the key "${name}" more than once.`));
            } else {
                value[name] = entry.value;
            }
        });
        if (problems.length) {
            throw problems;
        }
        return value;
    };
    return editor;
}

const isStored = (parameter) => parameter.id !== null && parameter.id !== undefined;

/**
 * Whether the configuration is stored in the module's database. The REST API returns the same configuration either
 * way; only a stored parameter has a database id.
 */
function storage(configuration) {
    const stored = configuration.parameters.filter(isStored).length;
    if (stored === 0) {
        return { label: 'not stored', className: 'bg-secondary-subtle text-secondary-emphasis border border-secondary-subtle',
            text: 'Not stored: these are the values the component was built with. Saving stores them in the database.' };
    }
    if (stored < configuration.parameters.length) {
        return { label: 'partly stored', className: 'bg-warning-subtle text-warning-emphasis border border-warning-subtle',
            text: 'Partly stored: some settings use the value the component was built with.' };
    }
    return { label: 'stored', className: 'bg-success-subtle text-success-emphasis border border-success-subtle',
        text: 'Stored in the database, overriding the values the component was built with.' };
}

/** The field for one parameter. The returned element has readValue(), which throws FieldProblems. */
function parameterField(parameter, id, canWrite) {
    const type = typeOf(parameter);
    if (type === 'list') {
        return listEditor(parameter, id, canWrite);
    }
    if (type === 'map') {
        return mapEditor(parameter, id, canWrite);
    }
    const common = { id, name: parameter.name, disabled: !canWrite };
    let control;
    let readValue;
    switch (type) {
        case 'boolean':
            control = h('input', { ...common, type: 'checkbox', checked: parameter.value === true });
            readValue = () => control.checked;
            break;
        case 'integer':
            control = h('input', { ...common, type: 'number', step: '1', value: asText(parameter.value) });
            readValue = () => {
                const text = control.value.trim();
                if (text === '' && control.validity.badInput) {
                    throw [new FieldProblem(control, `${parameter.name} must be a whole number.`)];
                }
                if (text === '') {
                    return null;
                }
                const number = Number(text);
                if (!Number.isSafeInteger(number)) {
                    throw [new FieldProblem(control, `${parameter.name} must be a whole number.`)];
                }
                return number;
            };
            break;
        case 'masked':
            control = h('input', { ...common, type: 'password', autocomplete: 'off', value: asText(parameter.value) });
            readValue = () => (control.value === '' ? null : control.value);
            break;
        default:
            control = h('input', { ...common, type: 'text', value: asText(parameter.value) });
            readValue = () => (control.value === '' ? null : control.value);
    }
    const element = field(id, parameter.name, control, parameter.description || null, `field-${type}`);
    element.readValue = readValue;
    return element;
}

function form(configuration, canWrite, sectionLabel) {
    const prefix = `config-${nextId++}`;
    const fields = new Map();
    const description = h('input', { id: `${prefix}-description`, type: 'text', disabled: !canWrite,
        value: configuration.description ?? '' });

    const rows = configuration.parameters
        .slice()
        .sort((a, b) => a.name.localeCompare(b.name))
        .map((parameter) => {
            const element = parameterField(parameter, `${prefix}-${parameter.name}`, canWrite);
            fields.set(parameter, element);
            return element;
        });

    const stored = storage(configuration);
    const element = h('form', { class: 'configuration-form', novalidate: true },
        h('dl', { class: 'details small mb-3 configuration-storage' },
            h('dt', {}, 'Configuration id'), h('dd', {}, h('code', {}, configuration.configurationId)),
            h('dt', {}, 'Database'), h('dd', {}, stored.text)),
        h('div', { class: 'config-fields' },
            field(description.id, 'Description', description),
            rows.length ? rows : h('p', { class: 'note text-body-secondary' }, 'This configuration has no parameters.')),
        canWrite ? h('div', { class: 'actions d-flex flex-wrap align-items-center gap-2' },
            h('button', { type: 'submit', class: 'btn btn-primary' }, 'Save'),
            configuration.parameters.some(isStored)
                ? h('button', { type: 'button', class: 'btn btn-outline-danger', onclick: () => remove() },
                    'Delete stored configuration')
                : null)
            : null);

    /** Reads every field; problems are marked on the form and nothing is sent. */
    function save(event) {
        event.preventDefault();
        clearError();
        clearInvalid(element);
        const problems = [];
        const parameters = configuration.parameters.map((parameter) => {
            try {
                return { ...parameter, value: fields.get(parameter).readValue() };
            } catch (thrown) {
                if (!Array.isArray(thrown)) {
                    throw thrown;
                }
                problems.push(...thrown);
                return parameter;
            }
        });
        if (reportProblems(problems, showError)) {
            return null;
        }
        // Each parameter keeps the database id the REST API returned with it: the server uses it to update the stored
        // row rather than insert a new one.
        const updated = { ...configuration, description: description.value === '' ? null : description.value, parameters };
        return act(() => put('rest/configuration', updated),
            { successMessage: `${sectionLabel} saved.`, section: sectionLabel });
    }

    function remove() {
        if (!window.confirm(`Delete the stored configuration ${configuration.configurationId}? `
            + 'The component goes back to the configuration it was built with when the flow next starts.')) {
            return null;
        }
        return act(async () => {
            try {
                await del(`rest/configuration/${encodeURIComponent(configuration.configurationId)}`);
            } catch (error) {
                throw error.status === 404 ? new Error('There is no stored configuration to delete.') : error;
            }
        }, { successMessage: `${sectionLabel} deleted: the default is shown.`, section: sectionLabel });
    }

    element.addEventListener('submit', save);
    return element;
}

/**
 * A section that loads and shows one configuration.
 *
 * @param title the section heading
 * @param path the REST path, for example "rest/configuration/my-module/my-flow/my-component"
 * @param canWrite whether the user may save and delete
 * @param options folded: show it closed until the user opens it; note: a line shown above the form
 */
export function configurationSection(title, path, canWrite, { folded = false, note } = {}) {
    const body = h('div', {}, h('p', { class: 'note text-body-secondary' }, 'Loading…'));
    const content = [note ? h('p', { class: 'note text-body-secondary small' }, note) : null, body];
    const section = folded
        ? fold({ label: title, title }, content)
        : card({ label: title, title }, content);
    const summary = section.querySelector('summary');

    async function load() {
        try {
            const configuration = await get(path);
            if (!configuration || !Array.isArray(configuration.parameters)) {
                replace(body, h('p', { class: 'note text-body-secondary' }, 'There is no configuration.'));
                return;
            }
            replace(body, form(configuration, canWrite, title));
            const stored = storage(configuration);
            const header = summary || section.querySelector('.card-header');
            header.querySelector('h2').after(h('span', { class: `badge rounded-pill storage-badge ${stored.className}` },
                stored.label));
            if (summary) {
                summary.append(h('span', { class: 'summary-value' }, summaryOf(configuration)));
            }
        } catch (error) {
            replace(body, h('p', { class: 'note text-body-secondary' }, 'The configuration could not be loaded.'));
            showError(error);
        }
    }

    section.loaded = load();
    return section;
}

/** For a folded configuration: the switches that are on, or how many settings there are. */
function summaryOf(configuration) {
    const booleans = configuration.parameters.filter((parameter) => typeOf(parameter) === 'boolean');
    if (booleans.length && booleans.length === configuration.parameters.length) {
        const on = booleans.filter((parameter) => parameter.value === true).map((parameter) => parameter.name).sort();
        return on.length ? `on: ${on.join(', ')}` : 'all off';
    }
    const count = configuration.parameters.length;
    return `${count} setting${count === 1 ? '' : 's'}`;
}
