// Dialog for creating, reading and editing one task.
import {api} from "./api.js";
import {attempt, field, form, formatTime, h, options, PRIORITY, STATUS, toast} from "./ui.js";

function openDialog(label, onClose) {
    const dialog = h("dialog", {"aria-label": label, onclose: () => {
        document.body.append(document.getElementById("toast"));   // the message must survive the dialog
        dialog.remove();
        onClose?.();
    }});
    document.body.append(dialog);
    return dialog;
}

function taskFields(app, task = {priority: "MEDIUM", estimateHours: 4}) {
    const people = app.state.members.filter(m => m.role !== "VIEWER").map(m => [m.userId, m.displayName]);
    return [
        field("Title", h("input", {name: "title", required: true, maxlength: 160, value: task.title})),
        field("Description", h("textarea", {name: "description", maxlength: 4000, value: task.description})),
        h("div.cols", {},
            field("Priority", h("select", {name: "priority", value: task.priority}, ...options(Object.entries(PRIORITY)))),
            field("Estimate, hours", h("input", {name: "estimateHours", type: "number", min: 1, max: 500, required: true, value: task.estimateHours})),
            field("Due date", h("input", {name: "dueDate", type: "date", value: task.dueDate})),
            field("Assignee", h("select", {name: "assigneeId", value: task.assigneeId ?? ""}, ...options([["", "Nobody"], ...people])))),
    ];
}

const toRequest = (data, version) => ({
    ...data,
    estimateHours: Number(data.estimateHours),
    dueDate: data.dueDate || null,
    assigneeId: data.assigneeId ? Number(data.assigneeId) : null,
    version,
});

export function openNewTask(app) {
    const dialog = openDialog("New task");
    dialog.append(h("div.sheet", {},
        h("div.row.spread", {}, h("h2", {}, "New task"), h("button.btn.link", {onclick: () => dialog.close()}, "Close")),
        form(taskFields(app), "Create task", async data => {
            await api.post(`${app.projectUrl}/tasks`, toRequest(data));
            dialog.close();
            await app.refresh();
            toast("Task created");
        })));
    dialog.showModal();
}

export async function openTask(app, taskId) {
    let changed = false;
    const dialog = openDialog("Task", () => { if (changed) app.refresh(); });

    /** Loads the task again and redraws the dialog, so it always shows what the server has. */
    async function show() {
        const [details, comments, all] = await Promise.all([
            api.get(`/tasks/${taskId}`),
            api.get(`/tasks/${taskId}/comments`),
            api.get(`${app.projectUrl}/tasks?size=200`),
        ]);
        dialog.replaceChildren(content(details, comments, all.items));
    }

    const run = async (action, message) => {
        const ok = await attempt(action);
        changed ||= ok;
        await attempt(show);
        if (ok && message) toast(message);
    };

    function content({task, blockedBy, blocks}, comments, allTasks) {
        const editable = app.canEdit();
        const statusPicker = h("select", {"aria-label": "Status", disabled: !editable, style: {width: "auto"},
            onchange: e => run(() => api.patch(`/tasks/${task.id}/status`, {status: e.target.value, version: task.version}), "Status changed")},
            ...options(Object.entries(STATUS)));
        statusPicker.value = task.status;

        return h("div.sheet", {},
            h("div.row.spread", {}, h("div.row", {}, statusPicker, h("span.muted", {}, `Task ${task.id}`)),
                h("button.btn.link", {onclick: () => dialog.close()}, "Close")),
            editable
                ? form(taskFields(app, task), "Save changes", async data => {
                    await api.put(`/tasks/${task.id}`, toRequest(data, task.version));
                    changed = true;
                    await show();
                    toast("Changes saved");
                })
                : h("div", {}, h("h2", {}, task.title), h("p.muted", {}, task.description || "No description")),
            dependencies(task, blockedBy, blocks, allTasks, editable),
            commentList(task, comments, editable),
            editable && h("div.section", {}, h("div", {}, h("button.btn.danger", {onclick: remove(task)}, "Delete task"))));
    }

    function dependencies(task, blockedBy, blocks, allTasks, editable) {
        const linked = new Set([task.id, ...blockedBy.map(t => t.id)]);
        const candidates = allTasks.filter(t => !linked.has(t.id)).map(t => [t.id, t.title]);
        const picker = h("select", {"aria-label": "Task to wait for", style: {flex: "1"}}, ...options([["", "Choose a task to wait for"], ...candidates]));
        const row = (t, remove) => h("li", {}, h("span", {}, `${t.title} `, h("span.muted", {}, `(${STATUS[t.status].toLowerCase()})`)), remove);
        return h("div.section", {},
            h("h3", {}, "Waits for"),
            blockedBy.length ? h("ul.links", {}, blockedBy.map(t => row(t, editable && h("button.btn.link", {
                "aria-label": `Stop waiting for ${t.title}`,
                onclick: () => run(() => api.delete(`/tasks/${task.id}/dependencies/${t.id}`)),
            }, "Remove")))) : h("p.muted", {}, "Nothing. This task can start any time."),
            editable && candidates.length > 0 && h("div.row", {}, picker, h("button.btn", {
                onclick: () => picker.value && run(() => api.put(`/tasks/${task.id}/dependencies/${picker.value}`)),
            }, "Add")),
            blocks.length > 0 && [h("h3", {}, "Holds up"), h("ul.links", {}, blocks.map(t => row(t)))]);
    }

    function commentList(task, comments, editable) {
        return h("div.section", {},
            h("h3", {}, "Comments"),
            comments.length === 0 && h("p.muted", {}, "No comments yet."),
            h("div", {}, comments.map(c => h("div.comment", {},
                h("div.row.spread", {}, h("span", {}, h("b", {}, c.authorName), " ", h("span.muted", {}, formatTime(c.createdAt))),
                    editable && c.authorId === app.state.user.id && h("button.btn.link", {onclick: () => run(() => api.delete(`/tasks/${task.id}/comments/${c.id}`))}, "Delete")),
                h("p", {}, c.body)))),
            editable && form([h("label", {}, h("textarea", {name: "body", required: true, maxlength: 2000, placeholder: "Write a comment", "aria-label": "Comment"}))],
                "Add comment", async data => {
                    await api.post(`/tasks/${task.id}/comments`, data);
                    changed = true;
                    await show();
                }));
    }

    const remove = task => async () => {
        if (!confirm(`Delete "${task.title}" with its comments? This cannot be undone.`)) return;
        if (await attempt(() => api.delete(`/tasks/${task.id}`))) {
            changed = true;
            dialog.close();
        }
    };

    if (await attempt(show)) dialog.showModal(); else dialog.remove();
}
