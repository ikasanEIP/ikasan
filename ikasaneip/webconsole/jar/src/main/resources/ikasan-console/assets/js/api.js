/*
 * Calls the module's REST API with the user's login session.
 *
 * - Every request says it comes from the console (X-Requested-With), so the server answers 401
 *   without a Basic login prompt.
 * - Requests that change state send the CSRF token from the page.
 * - A 401 means the session has ended: the user is sent to the login page.
 */

function meta(name) {
    const element = document.querySelector(`meta[name="${name}"]`);
    return element ? element.content : null;
}

/** The name of the module this console belongs to. */
export const moduleName = meta('ikasan-module');

/** The module's context path, always ending with "/". */
export const contextPath = meta('ikasan-context-path') || '/';

/** Turns a path relative to the module, such as "rest/user/current", into a URL. */
export function url(path) {
    return contextPath + path.replace(/^\/+/, '');
}

export class ApiError extends Error {
    constructor(status, message) {
        super(message);
        this.name = 'ApiError';
        this.status = status;
    }
}

const SAFE_METHODS = ['GET', 'HEAD'];

function headersFor(method, hasBody) {
    const headers = {
        'Accept': 'application/json',
        'X-Requested-With': 'XMLHttpRequest'
    };
    if (!SAFE_METHODS.includes(method)) {
        const headerName = meta('_csrf_header');
        const token = meta('_csrf');
        if (headerName && token) {
            headers[headerName] = token;
        }
    }
    if (hasBody) {
        headers['Content-Type'] = 'application/json';
    }
    return headers;
}

async function errorMessage(response) {
    let body = null;
    try {
        body = await response.clone().json();
    } catch (ignored) {
        // not a JSON error body
    }
    // Some endpoints answer 403 with their own message when an action fails, for example a flow that cannot start.
    if (body && body.errorMessage) {
        return body.errorMessage;
    }
    if (response.status === 403) {
        return 'You are not allowed to do this.';
    }
    if (body && body.message) {
        return body.message;
    }
    return `The request failed (HTTP ${response.status}).`;
}

export function goToLogin() {
    window.location.assign(url('console/login'));
}

/**
 * Sends a request and returns the JSON (or text) body, or null when there is none.
 * Throws an ApiError when the server refuses the request.
 */
export async function request(method, path, body) {
    const hasBody = body !== undefined;
    const response = await fetch(url(path), {
        method,
        headers: headersFor(method, hasBody),
        body: hasBody ? JSON.stringify(body) : undefined,
        credentials: 'same-origin'
    });
    if (response.status === 401) {
        goToLogin();
        throw new ApiError(401, 'Your session has ended. Please log in again.');
    }
    if (!response.ok) {
        throw new ApiError(response.status, await errorMessage(response));
    }
    if (response.status === 204) {
        return null;
    }
    const text = await response.text();
    if (!text) {
        return null;
    }
    const type = response.headers.get('Content-Type') || '';
    if (!type.includes('json')) {
        return text;
    }
    try {
        return JSON.parse(text);
    } catch (ignored) {
        // some endpoints return a plain word, such as "activated", labelled as JSON
        return text;
    }
}

export const get = (path) => request('GET', path);
export const post = (path, body) => request('POST', path, body);
export const put = (path, body) => request('PUT', path, body);
export const del = (path) => request('DELETE', path);

/** Ends the session and shows the login page. */
export async function logout() {
    const response = await fetch(url('j_spring_security_logout'), {
        method: 'POST',
        headers: headersFor('POST', false),
        credentials: 'same-origin'
    });
    if (!response.ok) {
        throw new ApiError(response.status, 'Logging out failed. Reload the page and try again.');
    }
    window.location.assign(url('console/login?logout'));
}

/** Shows an error in the page's error banner. */
export function showError(error) {
    const banner = document.getElementById('error-banner');
    const message = error instanceof Error ? error.message : String(error);
    if (banner) {
        banner.textContent = message;
        banner.hidden = false;
    }
}

export function clearError() {
    const banner = document.getElementById('error-banner');
    if (banner) {
        banner.textContent = '';
        banner.hidden = true;
    }
}
