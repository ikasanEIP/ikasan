/*
 * The REST authorisation levels, as the server defines them with @IkasanRead, @IkasanWrite and @IkasanAdmin.
 * The console uses them only to hide what a user cannot use; the server still checks every request.
 */
export const LEVELS = Object.freeze({
    read: ['ALL', 'WebServiceAdmin', 'WriteBlueConsole', 'ReadBlueConsole'],
    write: ['ALL', 'WebServiceAdmin', 'WriteBlueConsole'],
    admin: ['ALL', 'WebServiceAdmin']
});

/** Whether the user, as returned by GET /rest/user/current, has the given level. */
export function hasLevel(user, level) {
    const allowed = LEVELS[level];
    return Boolean(user && allowed && user.authorities.some((authority) => allowed.includes(authority)));
}
