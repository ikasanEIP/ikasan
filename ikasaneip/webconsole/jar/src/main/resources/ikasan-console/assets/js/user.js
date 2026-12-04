/*
 * The logged-in user, as returned by GET /rest/user/current. Modules are loaded once per page, so every script that
 * imports this shares one request.
 */
import { get } from './api.js';
import { hasLevel } from './roles.js';

export const currentUser = get('rest/user/current');

/**
 * Resolves to the user when they may use the console at the read level, and to null otherwise (app.js then shows
 * the "no access" message, or the login page for an ended session).
 */
export const consoleUser = currentUser.then(
    (user) => (hasLevel(user, 'read') ? user : null),
    () => null);
