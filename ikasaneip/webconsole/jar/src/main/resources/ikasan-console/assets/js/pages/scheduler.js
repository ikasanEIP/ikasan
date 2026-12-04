/*
 * The Scheduler page: the state of the module's Quartz scheduler and its triggers. Write-level users can put the
 * scheduler in standby, which stops every scheduled job until it is resumed.
 *   GET  rest/scheduler/status     running, standby or shutdown
 *   GET  rest/scheduler/           the triggers
 *   POST rest/scheduler/standby, rest/scheduler/resume (write)
 */
import { get, post, showError } from '../api.js';
import { act } from '../actions.js';
import { consoleUser } from '../user.js';
import { hasLevel } from '../roles.js';
import { h, replace, table, formatTime, stateLabel, setLoaded, card } from '../dom.js';

const root = document.getElementById('page-body');

function controls(user, state) {
    if (!hasLevel(user, 'write') || state === 'shutdown') {
        return null;
    }
    if (state === 'standby') {
        return h('button', { type: 'button', class: 'btn btn-primary', onclick: () => act(() => post('rest/scheduler/resume'), { successMessage: 'The scheduler is running again.' }) },
            'Resume scheduler');
    }
    return h('button', {
        type: 'button',
        class: 'btn btn-outline-danger',
        onclick: () => {
            if (!window.confirm('Put the scheduler in standby? No scheduled job runs until it is resumed.')) {
                return null;
            }
            return act(() => post('rest/scheduler/standby'), { successMessage: 'The scheduler is in standby.' });
        }
    }, 'Put scheduler in standby');
}

function schedule(trigger) {
    if (trigger.cronExpression) {
        return h('code', {}, trigger.cronExpression);
    }
    if (trigger.repeatInterval !== undefined && trigger.repeatInterval !== null) {
        return `every ${Number(trigger.repeatInterval) / 1000} s`;
    }
    return '';
}

async function render(user) {
    setLoaded(root, false);
    try {
        const status = await get('rest/scheduler/status');
        const state = status.state;
        let triggers = [];
        if (state !== 'shutdown') {
            triggers = await get('rest/scheduler/');
        }
        const rows = (Array.isArray(triggers) ? triggers : [])
            .slice()
            .sort((a, b) => `${a.group}.${a.name}`.localeCompare(`${b.group}.${b.name}`))
            .map((trigger) => [
                h('span', {}, trigger.name, h('br'), h('span', { class: 'note small text-body-secondary' }, trigger.group)),
                trigger.jobName,
                schedule(trigger),
                h('span', { class: 'nowrap' }, formatTime(trigger.nextFireTime)),
                h('span', { class: 'nowrap' }, formatTime(trigger.previousFireTime)),
                trigger.timeZone || ''
            ]);
        replace(root,
            card({ label: 'Scheduler', title: 'State' },
                h('div', { class: 'flow-state' }, stateLabel(state), controls(user, state)),
                state === 'standby'
                    ? h('p', { class: 'note text-body-secondary mt-3 mb-0' }, 'No scheduled job runs while the scheduler is in standby.') : null),
            card({ label: 'Triggers', title: 'Triggers' },
                table(['Trigger', 'Job', 'Schedule', 'Next run', 'Previous run', 'Time zone'], rows,
                    state === 'shutdown' ? 'The scheduler has shut down.' : 'There are no triggers.', { id: 'triggers' })));
    } catch (error) {
        replace(root, h('p', { class: 'note text-body-secondary' }, 'The scheduler could not be loaded.'));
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
