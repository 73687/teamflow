// Small helpers for building the page.

/** Creates an element. Text always becomes a text node, so user input can never turn into HTML (no XSS). */
export function h(tag, props = {}, ...children) {
    const [name, ...classes] = tag.split(".");
    const element = document.createElement(name || "div");
    if (classes.length) element.className = classes.join(" ");
    for (const [key, value] of Object.entries(props ?? {})) {
        if (value === undefined || value === null || value === false) continue;
        if (key.startsWith("on")) element.addEventListener(key.slice(2), value);
        else if (key === "style") Object.assign(element.style, value);
        else if (key === "value") continue;
        else element.setAttribute(key, value === true ? "" : value);
    }
    element.append(...children.flat().filter(child => child !== null && child !== undefined && child !== false));
    if (props?.value !== undefined && props.value !== null) element.value = props.value;   // after <option>s exist
    return element;
}

export function svg(tag, attributes = {}, ...children) {
    const element = document.createElementNS("http://www.w3.org/2000/svg", tag);
    for (const [key, value] of Object.entries(attributes)) element.setAttribute(key, value);
    element.append(...children);
    return element;
}

let timer;
export function toast(message, isError = false) {
    const box = document.getElementById("toast");
    // An open <dialog> covers the page, so the message has to be inside it.
    (document.querySelector("dialog[open]") ?? document.body).append(box);
    box.className = isError ? "error" : "";
    box.textContent = message;
    clearTimeout(timer);
    timer = setTimeout(() => { box.textContent = ""; }, isError ? 6000 : 3000);
}

/** Runs an action and shows its error instead of losing it. Returns true on success. */
export async function attempt(action) {
    try {
        await action();
        return true;
    } catch (error) {
        toast(error.message, true);
        return false;
    }
}

export function field(label, control) {
    return h("label.field", {}, label, control);
}

/** A form that blocks double clicks and shows the server's validation messages next to the fields. */
export function form(children, submitLabel, onSubmit) {
    const button = h("button.btn.primary", {type: "submit"}, submitLabel);
    const problem = h("p.form-error.field-error", {role: "alert"});
    const element = h("form", {}, ...children, problem, h("div", {}, button));
    element.addEventListener("submit", async event => {
        event.preventDefault();
        element.querySelectorAll("label .field-error").forEach(e => e.remove());
        problem.textContent = "";
        button.disabled = true;
        try {
            await onSubmit(Object.fromEntries(new FormData(element)));
        } catch (error) {
            let shown = false;
            for (const [name, message] of Object.entries(error.fields ?? {})) {
                const control = element.elements[name];
                if (control) {
                    control.closest("label").append(h("span.field-error", {}, message));
                    shown = true;
                }
            }
            if (!shown) problem.textContent = error.message;
        } finally {
            button.disabled = false;
        }
    });
    return element;
}

export function options(entries) {
    return entries.map(([value, label]) => {
        const option = h("option", {}, label);
        option.value = value;   // h() skips empty values, but "" is a real choice here
        return option;
    });
}

export const plural = (n, word) => `${n} ${word}${n === 1 ? "" : "s"}`;

export const formatDate = iso => new Date(`${iso}T00:00:00`).toLocaleDateString("en-GB", {day: "numeric", month: "short"});

export const formatTime = iso => new Date(iso).toLocaleString("en-GB", {day: "numeric", month: "short", hour: "2-digit", minute: "2-digit"});

export const STATUS = {TODO: "To do", IN_PROGRESS: "In progress", DONE: "Done"};
export const PRIORITY = {HIGH: "High", MEDIUM: "Medium", LOW: "Low"};
export const ROLE = {VIEWER: "Viewer", MEMBER: "Member", OWNER: "Owner"};
