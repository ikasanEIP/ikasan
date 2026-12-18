/*
 * How every change in the console behaves: the change is sent to the REST API and, when it succeeds, the whole page
 * is reloaded, so that everything on it is read again from the module. A short message ("Saved.") is kept in the
 * browser's session storage over the reload and shown at the top of the reloaded page, and the section the user was
 * working in is opened and scrolled to again. When the change is refused, the page is not reloaded: what the user
 * entered stays, and the error is shown. A change that removes what the page shows, such as resubmitting an exclusion,
 * opens another page instead of reloading this one.
 */
import { showError, clearError } from './api.js';

const FLASH_KEY = 'ikasan-console-flash';

function here() {
    return window.location.pathname + window.location.search;
}

/** Opens href (relative to this page) and shows message on it. */
export function navigateWithMessage(href, message) {
    const target = new URL(href, window.location.href);
    window.sessionStorage.setItem(FLASH_KEY, JSON.stringify({ message, page: target.pathname + target.search }));
    window.location.assign(target.href);
}

/**
 * Reloads the page and shows message on it; section is the aria-label of the section to open and show. error, when
 * given, is shown in the error banner of the reloaded page, for a change that only partly worked.
 */
export function reloadWithMessage(message, section, error) {
    window.sessionStorage.setItem(FLASH_KEY, JSON.stringify({ message, section, error, page: here() }));
    window.location.reload();
}

/** Called once the page has drawn itself: shows the message kept over a reload, if there is one for this page. */
export function showKeptMessage() {
    const raw = window.sessionStorage.getItem(FLASH_KEY);
    window.sessionStorage.removeItem(FLASH_KEY);
    if (!raw) {
        return;
    }
    let flash;
    try {
        flash = JSON.parse(raw);
    } catch (ignored) {
        return;
    }
    if (flash.page !== here()) {
        return;
    }
    const banner = document.getElementById('flash-banner');
    if (banner && flash.message) {
        banner.textContent = flash.message;
        banner.hidden = false;
    }
    if (flash.error) {
        showError(flash.error);
    }
    if (flash.section) {
        const section = [...document.querySelectorAll('#page-body section[aria-label]')]
            .find((candidate) => candidate.getAttribute('aria-label') === flash.section);
        if (section) {
            const details = section.querySelector('details.fold');
            if (details) {
                details.open = true;
            }
            section.scrollIntoView({ block: 'start' });
        }
    }
}

function hideKeptMessage() {
    const banner = document.getElementById('flash-banner');
    if (banner) {
        banner.hidden = true;
        banner.textContent = '';
    }
}

/**
 * Sends a change and reloads the page when it succeeds. While the request runs the page is marked as loading and its
 * buttons are disabled, so nothing is sent twice. Returns false when the change was refused.
 *
 * @param operation an async function that sends the change
 * @param successMessage shown at the top of the reloaded page
 * @param section the aria-label of the section to open and show after the reload
 * @param goTo when given, the page (relative to this one) to open instead of reloading, for example because the change
 *             removed what this page shows
 */
export async function act(operation, { successMessage, section, goTo } = {}) {
    const done = markBusy();
    try {
        await operation();
    } catch (error) {
        showError(error);
        done();
        return false;
    }
    if (goTo) {
        navigateWithMessage(goTo, successMessage);
    } else {
        reloadWithMessage(successMessage, section);
    }
    return true;
}

/**
 * Marks the page as loading and disables its buttons, so nothing is sent twice. Returns a function that undoes it,
 * enabling again only the buttons it disabled.
 */
function markBusy() {
    const root = document.getElementById('page-body');
    const buttons = [...root.querySelectorAll('button:not([disabled])')];
    root.dataset.loaded = 'false';
    root.setAttribute('aria-busy', 'true');
    buttons.forEach((button) => { button.disabled = true; });
    clearError();
    hideKeptMessage();
    return () => {
        buttons.forEach((button) => { button.disabled = false; });
        root.dataset.loaded = 'true';
        root.setAttribute('aria-busy', 'false');
    };
}

/**
 * Sends the same change for each of several names, one after another in the order given, and keeps going when one is
 * refused. Then reloads the page and shows one message saying what was done; the changes that were refused are shown
 * in the error banner. When every change was refused, the page is not reloaded and only the errors are shown.
 * Returns false when nothing was changed.
 *
 * @param names what to change, for example flow names
 * @param operation an async function that sends the change for one name
 * @param describe a function given the names that were changed; returns the message for the reloaded page
 * @param beforeReload called, when something was changed, just before the page reloads
 */
export async function actMany(names, operation, { describe, beforeReload } = {}) {
    const done = markBusy();
    const changed = [];
    const failed = [];
    for (const name of names) {
        try {
            await operation(name);
            changed.push(name);
        } catch (error) {
            failed.push(`${name} (${error instanceof Error ? error.message : String(error)})`);
            if (error.status === 401) {
                // the session has ended and the login page is opening: sending the rest would fail too
                break;
            }
        }
    }
    const errors = failed.length ? `${failed.length} failed: ${failed.join('; ')}.` : undefined;
    if (!changed.length) {
        showError(errors);
        done();
        return false;
    }
    if (beforeReload) {
        beforeReload();
    }
    reloadWithMessage(describe(changed), undefined, errors);
    return true;
}
