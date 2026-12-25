// Members, roles and project settings.
import {api} from "./api.js";
import {attempt, field, form, h, options, ROLE, toast} from "./ui.js";

export async function teamView(app) {
    const {members, user, project} = app.state;
    const owner = app.isOwner();

    const change = async (action, message) => {
        const ok = await attempt(action);
        await app.refresh();
        if (ok) toast(message);
    };
    const rows = members.map(member => {
        const me = member.userId === user.id;
        const picker = h("select", {"aria-label": `Role of ${member.displayName}`,
            onchange: e => change(() => api.put(`${app.projectUrl}/members/${member.userId}`, {role: e.target.value}), "Role changed")},
            ...options(Object.entries(ROLE)));
        picker.value = member.role;
        return h("div.member", {},
            h("div", {}, h("b", {}, member.displayName), me && " (you)", !(me && user.guest) && h("div.muted", {}, member.email)),
            owner ? picker : h("span", {}, ROLE[member.role]),
            (owner || me) && h("button.btn.link", {onclick: () => {
                if (confirm(me ? "Leave this project?" : `Remove ${member.displayName} from the project?`)) {
                    change(() => api.delete(`${app.projectUrl}/members/${member.userId}`), me ? "You left the project" : "Member removed");
                }
            }}, me ? "Leave" : "Remove"));
    });

    return h("div.two", {},
        h("div.panel", {}, h("h2", {}, "Members"), h("div", {}, rows)),
        h("div", {style: {display: "grid", gap: "18px"}},
            owner && h("div.panel", {}, h("h2", {}, "Add a teammate"),
                form([
                    field("Email of a registered user", h("input", {name: "email", type: "email", required: true})),
                    field("Role", h("select", {name: "role", value: "MEMBER"}, ...options(Object.entries(ROLE)))),
                    h("p.muted", {}, "Viewers can only read. Members work with tasks. Owners also manage the team and the project."),
                ], "Add to project", async data => {
                    await api.post(`${app.projectUrl}/members`, data);
                    await app.refresh();
                    toast("Teammate added");
                })),
            owner && h("div.panel", {}, h("h2", {}, "Project settings"),
                form([
                    field("Name", h("input", {name: "name", required: true, maxlength: 100, value: project.name})),
                    field("Description", h("textarea", {name: "description", maxlength: 1000, value: project.description})),
                ], "Save", async data => {
                    await api.put(app.projectUrl, data);
                    await app.refresh();
                    toast("Project saved");
                }),
                h("div.section", {}, h("div", {}, h("button.btn.danger", {onclick: () => {
                    if (confirm(`Delete "${project.name}" with all its tasks? This cannot be undone.`)) {
                        change(() => api.delete(app.projectUrl), "Project deleted");
                    }
                }}, "Delete project")))),
            !owner && h("div.panel", {}, h("p.muted", {}, "Only owners can change the team and the project settings."))));
}
