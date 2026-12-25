// Entry point: sign-in screen, page frame, switching between projects and tabs.
import {api, session} from "./api.js";
import {attempt, field, form, h, options, svg, toast} from "./ui.js";
import {boardView} from "./board.js";
import {planView} from "./plan.js";
import {overviewView} from "./overview.js";
import {teamView} from "./team.js";

const root = document.getElementById("app");
const TABS = {board: ["Board", boardView], plan: ["Plan", planView], overview: ["Overview", overviewView], team: ["Team", teamView]};

const state = {user: null, projects: [], project: null, members: [], tab: "board"};
let renderNumber = 0;

// ---- sign in ----

function showWelcome(mode = "login") {
    document.title = "TeamFlow";
    const enter = async result => {
        session.save(result.token);
        await start();
    };
    const register = mode === "register";
    const demo = h("button.btn.primary", {
        onclick: async () => {
            demo.disabled = true;
            await attempt(async () => enter(await api.post("/auth/demo")));
            demo.disabled = false;
        },
    }, "Try the demo project");
    const fields = [
        register && field("Your name", h("input", {name: "displayName", required: true, maxlength: 80, autocomplete: "name"})),
        field("Email", h("input", {name: "email", type: "email", required: true, autocomplete: "email"})),
        field("Password", h("input", {name: "password", type: "password", required: true, minlength: register ? 8 : null, autocomplete: register ? "new-password" : "current-password"})),
    ].filter(Boolean);

    root.replaceChildren(h("div.welcome", {},
        h("section.pitch", {},
            h("h1", {}, "See which task is holding up the whole project"),
            h("p", {}, "TeamFlow is a shared task board that knows what waits for what. It finds the chain of tasks that decides when you finish."),
            pitchPicture()),
        h("section.entry", {},
            h("div.brand", {}, h("img", {src: "favicon.svg", alt: ""}), "TeamFlow"),
            h("div", {}, demo, h("p.muted", {style: {marginTop: "8px"}}, "Opens a private sample project. No sign-up needed.")),
            h("div.divider"),
            h("h2", {}, register ? "Create an account" : "Sign in"),
            form(fields, register ? "Create account" : "Sign in",
                async data => enter(await api.post(register ? "/auth/register" : "/auth/login", data))),
            h("p", {}, register ? "Already registered? " : "New here? ",
                h("button.btn.link", {onclick: () => showWelcome(register ? "login" : "register")}, register ? "Sign in" : "Create an account")))));
}

function pitchPicture() {
    const bars = [["Catalogue", 0, 150, true], ["Texts", 0, 70, false], ["Cart", 158, 140, true], ["Payments", 306, 110, true], ["Launch", 424, 90, true]];
    return svg("svg", {viewBox: "0 0 520 190", "aria-hidden": "true"},
        ...bars.map(([label, x, width, critical], i) => {
            const text = svg("text", {x: x + 10, y: i * 38 + 19});
            text.textContent = label;
            return svg("g", {}, svg("rect", {x, y: i * 38, width, height: 28, rx: 5, fill: critical ? "#c9480f" : "#3b7670"}), text);
        }));
}

// ---- main frame ----

async function start() {
    root.replaceChildren(h("p.loading", {}, "Loading…"));
    try {
        state.user = await api.get("/auth/me");
        await loadProjects();
    } catch (error) {
        if (error.status === 401) return showWelcome();
        return root.replaceChildren(h("div.empty", {}, h("p", {}, error.message),
            h("button.btn", {onclick: start}, "Try again")));
    }
    await render();
}

/** Loads the project list and keeps the selected project if it still exists. */
async function loadProjects(selectId = state.project?.id) {
    state.projects = await api.get("/projects");
    state.project = state.projects.find(p => p.id === Number(selectId)) ?? state.projects[0] ?? null;
    state.members = state.project ? await api.get(`/projects/${state.project.id}/members`) : [];
}

const app = {
    state,
    get projectUrl() { return `/projects/${state.project.id}`; },
    canEdit: () => state.project.role !== "VIEWER",
    isOwner: () => state.project.role === "OWNER",
    async refresh(selectId) {
        await attempt(async () => {
            await loadProjects(selectId);
            await render();
        });
    },
};

async function render() {
    const current = ++renderNumber;
    const {project, projects, user} = state;
    document.title = project ? `${project.name} · TeamFlow` : "TeamFlow";
    const picker = h("select", {"aria-label": "Project", onchange: event => app.refresh(event.target.value)},
        ...options(projects.map(p => [p.id, p.name])));
    if (project) picker.value = project.id;

    const content = h("div", {}, h("p.loading", {}, "Loading…"));
    root.replaceChildren(
        h("header.top", {},
            h("div.brand", {}, h("img", {src: "favicon.svg", alt: ""}), "TeamFlow"),
            project && picker,
            h("button.btn", {onclick: openNewProject}, "New project"),
            h("div.grow"),
            h("span.muted.user", {}, user.displayName),
            h("button.btn.link", {onclick: signOut}, "Sign out")),
        h("main", {},
            project && h("div", {}, h("h1", {}, project.name), project.description && h("p.muted", {}, project.description)),
            project && h("nav.tabs", {"aria-label": "Project sections"}, Object.entries(TABS).map(([key, [label]]) =>
                h("button", {"aria-current": state.tab === key ? "page" : null, onclick: () => { state.tab = key; render(); }}, label))),
            content));

    if (!project) {
        return content.replaceChildren(h("div.panel.empty", {}, h("p", {}, "You have no projects yet. Create one, or ask a teammate to add you by email."),
            h("button.btn.primary", {onclick: openNewProject}, "Create a project")));
    }
    try {
        const view = await TABS[state.tab][1](app);
        if (current === renderNumber) content.replaceChildren(view);   // the user may have switched tabs meanwhile
    } catch (error) {
        if (current === renderNumber) content.replaceChildren(h("div.panel.empty", {}, h("p", {}, error.message),
            h("button.btn", {onclick: render}, "Try again")));
    }
}

function openNewProject() {
    const dialog = h("dialog", {"aria-label": "New project", onclose: () => { document.body.append(document.getElementById("toast")); dialog.remove(); }},
        h("div.sheet", {},
            h("div.row.spread", {}, h("h2", {}, "New project"), h("button.btn.link", {onclick: () => dialog.close()}, "Close")),
            form([
                field("Name", h("input", {name: "name", required: true, maxlength: 100})),
                field("Description", h("textarea", {name: "description", maxlength: 1000})),
            ], "Create project", async data => {
                const project = await api.post("/projects", data);
                dialog.close();
                state.tab = "board";
                await app.refresh(project.id);
                toast("Project created");
            })));
    document.body.append(dialog);
    dialog.showModal();
}

function signOut() {
    session.clear();
    Object.assign(state, {user: null, projects: [], project: null, members: [], tab: "board"});
    renderNumber++;
    showWelcome();
}

window.addEventListener("signed-out", () => {
    document.querySelector("dialog[open]")?.close();
    signOut();
});

if (session.token) start(); else showWelcome();
