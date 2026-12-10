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

/** Reloads the page and shows message on it; section is the aria-label of the section to open and show. */
export function reloadWithMessage(message, section) {
    window.sessionStorage.setItem(FLASH_KEY, JSON.stringify({ message, section, page: here() }));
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
    const root = document.getElementById('page-body');
    const buttons = [...root.querySelectorAll('button:not([disabled])')];
    root.dataset.loaded = 'false';
    root.setAttribute('aria-busy', 'true');
    buttons.forEach((button) => { button.disabled = true; });
    clearError();
    hideKeptMessage();
    try {
        await operation();
    } catch (error) {
        showError(error);
        buttons.forEach((button) => { button.disabled = false; });
        root.dataset.loaded = 'true';
        root.setAttribute('aria-busy', 'false');
        return false;
    }
    if (goTo) {
        navigateWithMessage(goTo, successMessage);
    } else {
        reloadWithMessage(successMessage, section);
    }
    return true;
}
