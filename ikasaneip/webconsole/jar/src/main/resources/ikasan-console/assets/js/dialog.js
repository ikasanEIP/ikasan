/*
 * Questions asked in a modal dialog, for when the browser's own confirm box (OK or Cancel) cannot say what each answer
 * does. Built with h(), so text is set as text, and with no inline script or style, as the Content Security Policy needs.
 */
import { h } from './dom.js';

/**
 * Asks what to do after one of several changes, sent one after another, was refused. Resolves to 'skip' (go on to the
 * next), 'retry' (send it again) or 'stop' (send no more). Escape, or closing the dialog any other way, means stop.
 *
 * @param title the dialog's heading, for example "Resubmitting failed"
 * @param what what was refused, for example "Event 123 in Order Flow, excluded 2026-12-18 10:00:00, was not resubmitted."
 * @param reason why, as the module said
 * @param remaining how many changes come after this one
 */
export function askAfterFailure({ title, what, reason, remaining }) {
    return new Promise((resolve) => {
        let answer = 'stop';
        const choose = (value) => () => {
            answer = value;
            dialog.close();
        };
        const dialog = h('dialog', { id: 'failure-dialog', class: 'failure-dialog', 'aria-labelledby': 'failure-dialog-title' },
            h('h2', { id: 'failure-dialog-title' }, title),
            h('p', {}, what),
            h('p', { class: 'failure-reason' }, reason),
            h('p', { class: 'text-body-secondary' }, remaining
                ? `${remaining} more after this one. Skip it and go on, try it again, or stop here and leave the rest as they are.`
                : 'This was the last one. Skip it or try it again.'),
            h('div', { class: 'd-flex flex-wrap gap-2 justify-content-end' },
                h('button', { type: 'button', class: 'btn btn-primary', onclick: choose('skip') },
                    remaining ? 'Skip and continue' : 'Skip'),
                h('button', { type: 'button', class: 'btn btn-outline-secondary', onclick: choose('retry') }, 'Retry'),
                h('button', { type: 'button', class: 'btn btn-outline-danger', onclick: choose('stop') }, 'Stop')));
        dialog.addEventListener('close', () => {
            dialog.remove();
            resolve(answer);
        });
        document.body.append(dialog);
        dialog.showModal();
    });
}
