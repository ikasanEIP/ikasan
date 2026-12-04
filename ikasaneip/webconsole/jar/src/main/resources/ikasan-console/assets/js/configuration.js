/*
 * Shows and edits a configuration from GET /rest/configuration/..., the module's, a flow's, a component's or an
 * invoker's. GET returns the default configuration when none is stored, so saving it creates the stored one.
 * Users with the write level can save and delete; others see the values read only.
 */
import { get, put, del, showError, clearError } from './api.js';
import { h, replace, status } from './dom.js';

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

function input(parameter, id, canWrite) {
    const type = typeOf(parameter);
    const common = { id, name: parameter.name, disabled: !canWrite };
    switch (type) {
        case 'boolean':
            return h('input', { ...common, type: 'checkbox', checked: parameter.value === true });
        case 'integer':
            return h('input', { ...common, type: 'number', step: '1', value: parameter.value ?? '' });
        case 'masked':
            return h('input', { ...common, type: 'password', autocomplete: 'off', value: parameter.value ?? '' });
        case 'list':
        case 'map':
            return h('textarea', { ...common, rows: '3', spellcheck: 'false',
                'aria-describedby': `${id}-hint` }, JSON.stringify(parameter.value ?? (type === 'list' ? [] : {}), null, 1));
        default:
            return h('input', { ...common, type: 'text', value: parameter.value ?? '' });
    }
}

function readValue(parameter, field) {
    const type = typeOf(parameter);
    switch (type) {
        case 'boolean':
            return field.checked;
        case 'integer': {
            if (field.value.trim() === '') {
                return null;
            }
            const number = Number(field.value);
            if (!Number.isInteger(number)) {
                throw new Error(`${parameter.name} must be a whole number.`);
            }
            return number;
        }
        case 'list':
        case 'map': {
            let value;
            try {
                value = JSON.parse(field.value || (type === 'list' ? '[]' : '{}'));
            } catch (error) {
                throw new Error(`${parameter.name} is not valid JSON.`);
            }
            if (type === 'list' ? !Array.isArray(value) : (value === null || typeof value !== 'object' || Array.isArray(value))) {
                throw new Error(`${parameter.name} must be a JSON ${type === 'list' ? 'list, such as ["a", "b"]' : 'object, such as {"key": "value"}'}.`);
            }
            return value;
        }
        default:
            return field.value === '' ? null : field.value;
    }
}

function form(configuration, canWrite, reload) {
    const prefix = `config-${nextId++}`;
    const fields = new Map();
    const description = h('input', { id: `${prefix}-description`, type: 'text', disabled: !canWrite,
        value: configuration.description ?? '' });

    const rows = configuration.parameters
        .slice()
        .sort((a, b) => a.name.localeCompare(b.name))
        .map((parameter) => {
            const id = `${prefix}-${parameter.name}`;
            const field = input(parameter, id, canWrite);
            fields.set(parameter, field);
            const type = typeOf(parameter);
            return h('div', { class: `field field-${type}` },
                h('label', { for: id }, parameter.name),
                field,
                type === 'list' || type === 'map'
                    ? h('span', { id: `${id}-hint`, class: 'hint' }, type === 'list' ? 'JSON list' : 'JSON object')
                    : null,
                parameter.description ? h('span', { class: 'hint' }, parameter.description) : null);
        });

    const formStatus = status('');
    const element = h('form', { class: 'configuration-form', novalidate: true },
        h('p', { class: 'note' }, 'Id ', h('code', {}, configuration.configurationId)),
        h('div', { class: 'field' }, h('label', { for: description.id }, 'Description'), description),
        rows.length ? rows : h('p', { class: 'note' }, 'This configuration has no parameters.'),
        canWrite ? h('div', { class: 'actions' },
            h('button', { type: 'submit', class: 'button primary' }, 'Save'),
            h('button', { type: 'button', class: 'button danger', onclick: () => remove() }, 'Delete stored configuration'),
            formStatus) : null);

    async function save(event) {
        event.preventDefault();
        clearError();
        formStatus.textContent = '';
        try {
            const updated = {
                ...configuration,
                description: description.value === '' ? null : description.value,
                parameters: configuration.parameters.map((parameter) =>
                    ({ ...parameter, value: readValue(parameter, fields.get(parameter)) }))
            };
            await put('rest/configuration', updated);
            formStatus.textContent = 'Saved.';
        } catch (error) {
            showError(error);
        }
    }

    async function remove() {
        if (!window.confirm(`Delete the stored configuration ${configuration.configurationId}? `
            + 'The component goes back to the configuration it was built with when the flow next starts.')) {
            return;
        }
        clearError();
        try {
            await del(`rest/configuration/${encodeURIComponent(configuration.configurationId)}`);
            await reload('Deleted.');
        } catch (error) {
            showError(error.status === 404 ? new Error('There is no stored configuration to delete.') : error);
        }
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
 */
export function configurationSection(title, path, canWrite) {
    const body = h('div', {}, h('p', { class: 'note' }, 'Loading…'));
    const section = h('section', { class: 'panel', 'aria-label': title }, h('h2', {}, title), body);

    async function load(message) {
        try {
            const configuration = await get(path);
            if (!configuration || !Array.isArray(configuration.parameters)) {
                replace(body, h('p', { class: 'note' }, 'There is no configuration.'));
                return;
            }
            const configurationForm = form(configuration, canWrite, load);
            replace(body, configurationForm);
            if (message) {
                configurationForm.querySelector('.form-status').textContent = message;
            }
        } catch (error) {
            replace(body, h('p', { class: 'note' }, 'The configuration could not be loaded.'));
            showError(error);
        }
    }

    section.loaded = load();
    return section;
}
