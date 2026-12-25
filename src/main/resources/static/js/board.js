// Kanban board with filters. Cards move by drag and drop or from the task dialog.
import {api} from "./api.js";
import {attempt, formatDate, h, options, plural, PRIORITY, STATUS} from "./ui.js";
import {openNewTask, openTask} from "./task.js";

const filters = {projectId: null, q: "", priority: "", assigneeId: "", overdue: false};

export async function boardView(app) {
    if (filters.projectId !== app.state.project.id) {
        Object.assign(filters, {projectId: app.state.project.id, q: "", priority: "", assigneeId: "", overdue: false});
    }
    const board = h("div");
    let requestNumber = 0;

    async function load() {
        const current = ++requestNumber;
        const query = new URLSearchParams({size: 200});
        for (const key of ["q", "priority", "assigneeId"]) if (filters[key]) query.set(key, filters[key]);
        if (filters.overdue) query.set("overdue", "true");
        const page = await api.get(`${app.projectUrl}/tasks?${query}`);
        if (current === requestNumber) board.replaceChildren(...columns(app, page, load));   // ignore late answers
    }

    let timer;
    const change = (key, value, delay = 0) => {
        filters[key] = value;
        clearTimeout(timer);
        timer = setTimeout(() => attempt(load), delay);
    };
    const people = app.state.members.map(m => [m.userId, m.displayName]);
    const toolbar = h("div.filters", {},
        h("input", {type: "search", placeholder: "Search tasks", "aria-label": "Search tasks", value: filters.q, oninput: e => change("q", e.target.value, 250)}),
        h("select", {"aria-label": "Priority", value: filters.priority, onchange: e => change("priority", e.target.value)},
            ...options([["", "Any priority"], ...Object.entries(PRIORITY)])),
        h("select", {"aria-label": "Assignee", value: filters.assigneeId, onchange: e => change("assigneeId", e.target.value)},
            ...options([["", "Anyone"], ...people])),
        h("label.check", {}, h("input", {type: "checkbox", checked: filters.overdue, onchange: e => change("overdue", e.target.checked)}), "Overdue only"),
        app.canEdit() && h("button.btn.primary", {onclick: () => openNewTask(app)}, "New task"));

    await load();
    return h("div", {style: {display: "grid", gap: "16px"}}, toolbar, board);
}

function columns(app, page, reload) {
    const filtered = filters.q || filters.priority || filters.assigneeId || filters.overdue;
    if (page.total === 0) {
        return [h("div.panel.empty", {}, h("p", {}, filtered ? "No tasks match these filters." : "This project has no tasks yet."),
            !filtered && app.canEdit() && h("button.btn.primary", {onclick: () => openNewTask(app)}, "Add the first task"))];
    }
    const result = [h("div.board", {}, Object.keys(STATUS).map(status => column(app, status, page.items.filter(t => t.status === status), page.items, reload)))];
    if (page.total > page.items.length) {
        result.push(h("p.muted", {}, `Showing the first ${page.items.length} of ${page.total} tasks. Use the filters to find the rest.`));
    }
    return result;
}

function column(app, status, tasks, all, reload) {
    const element = h("section.column", {"aria-label": STATUS[status]},
        h("h2", {}, STATUS[status], h("span.muted", {}, tasks.length)),
        tasks.map(task => card(app, task)));
    if (app.canEdit()) {
        element.addEventListener("dragover", event => { event.preventDefault(); element.classList.add("over"); });
        element.addEventListener("dragleave", event => { if (!element.contains(event.relatedTarget)) element.classList.remove("over"); });
        element.addEventListener("drop", async event => {
            event.preventDefault();
            element.classList.remove("over");
            const task = all.find(t => t.id === Number(event.dataTransfer.getData("text/plain")));
            if (!task || task.status === status) return;
            await attempt(() => api.patch(`/tasks/${task.id}/status`, {status, version: task.version}));
            await attempt(reload);   // also after an error: somebody else may have changed the board
        });
    }
    return element;
}

function card(app, task) {
    return h(`button.card${task.status === "DONE" ? ".done" : ""}`, {
        draggable: app.canEdit() ? "true" : null,
        ondragstart: event => event.dataTransfer.setData("text/plain", task.id),
        onclick: () => openTask(app, task.id),
    },
        h("strong", {}, task.title),
        task.openBlockers > 0 && h("span.meta.alert", {}, `Waits for ${plural(task.openBlockers, "task")}`),
        h("span.meta", {},
            h(`span${task.priority === "HIGH" ? ".high" : ""}`, {}, `${PRIORITY[task.priority]} priority`),
            h("span", {}, `${task.estimateHours} h`),
            task.dueDate && h(`span${task.overdue ? ".alert" : ""}`, {}, `${task.overdue ? "Overdue since" : "Due"} ${formatDate(task.dueDate)}`),
            h("span", {}, task.assigneeName ?? "Unassigned"),
            task.commentCount > 0 && h("span", {}, plural(task.commentCount, "comment"))));
}
