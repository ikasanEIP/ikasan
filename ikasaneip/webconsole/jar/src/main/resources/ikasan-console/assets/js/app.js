/*
 * Runs on every console page except the login page: shows who is logged in, the navigation the user may use,
 * and the logout button. Page scripts can wait for the "ikasan:user" event to get the user.
 */
import { get, logout, showError } from './api.js';
import { hasLevel } from './roles.js';

function showNoAccess() {
    const noAccess = document.getElementById('no-access');
    if (noAccess) {
        noAccess.hidden = false;
    }
    document.querySelectorAll('main .content').forEach((content) => { content.hidden = true; });
}

function showUser(user) {
    document.getElementById('user-name').textContent = user.username;
    document.getElementById('read-only-badge').hidden = hasLevel(user, 'write');
    document.querySelectorAll('.console-nav a[data-level]').forEach((link) => {
        link.hidden = !hasLevel(user, link.dataset.level);
    });
    if (!hasLevel(user, 'read')) {
        showNoAccess();
    }
}

async function start() {
    document.getElementById('logout').addEventListener('click', () => logout().catch(showError));
    try {
        const user = await get('rest/user/current');
        showUser(user);
        document.dispatchEvent(new CustomEvent('ikasan:user', { detail: user }));
    } catch (error) {
        if (error.status === 403) {
            showNoAccess();
        } else if (error.status !== 401) {
            showError(error);
        }
    } finally {
        document.body.dataset.ready = 'true';
    }
}

start();
