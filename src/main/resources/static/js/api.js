// Talks to the REST API. Every request goes through request().
const TOKEN = "teamflow.token";

export const session = {
    get token() { return localStorage.getItem(TOKEN); },
    save(token) { localStorage.setItem(TOKEN, token); },
    clear() { localStorage.removeItem(TOKEN); },
};

export class ApiError extends Error {
    constructor(status, message, fields = {}) {
        super(message);
        this.status = status;
        this.fields = fields;
    }
}

async function request(method, path, body) {
    const headers = {};
    if (session.token) headers.Authorization = `Bearer ${session.token}`;
    if (body !== undefined) headers["Content-Type"] = "application/json";
    let response;
    try {
        response = await fetch(`/api${path}`, {method, headers, body: body === undefined ? undefined : JSON.stringify(body)});
    } catch {
        throw new ApiError(0, "The server cannot be reached. Check your connection and try again.");
    }
    if (response.status === 401 && session.token) {
        session.clear();
        window.dispatchEvent(new Event("signed-out"));
    }
    const text = await response.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch { /* not JSON, e.g. an error page of the hosting */ }
    if (!response.ok) {
        const fallback = response.status === 401 ? "Please sign in again." : `The server answered with an error (${response.status}).`;
        throw new ApiError(response.status, data?.detail ?? fallback, data?.errors);
    }
    return data;
}

export const api = {
    get: path => request("GET", path),
    post: (path, body) => request("POST", path, body),
    put: (path, body) => request("PUT", path, body),
    patch: (path, body) => request("PATCH", path, body),
    delete: path => request("DELETE", path),
};
