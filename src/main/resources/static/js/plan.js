// Timeline of the remaining work. The server calculates it with the critical path method.
import {api} from "./api.js";
import {h, plural} from "./ui.js";
import {openTask} from "./task.js";

export async function planView(app) {
    const plan = await api.get(`${app.projectUrl}/plan`);
    if (plan.rows.length === 0) {
        return h("div.panel.empty", {}, h("p", {}, "There is no unfinished work to plan."));
    }
    const percent = hours => `${100 * hours / plan.totalHours}%`;
    const critical = plan.rows.filter(row => row.critical).length;
    const marks = [0, .25, .5, .75, 1].map(part => Math.round(plan.totalHours * part));

    return h("div.panel", {},
        h("div", {}, h("h2", {}, `At least ${plural(plan.totalHours, "working hour")} left`),
            h("p.muted", {}, `${plural(critical, "task")} on the critical path. A delay in any of them moves the finish of the whole project.`)),
        h("div.key", {},
            h("span", {}, h("i", {style: {background: "var(--critical)"}}), "Critical"),
            h("span", {}, h("i", {style: {background: "#7fa9a4"}}), "Not critical"),
            h("span", {}, h("i.free"), "Spare time")),
        h("div.plan", {tabindex: "0", role: "region", "aria-label": "Timeline"}, h("div.plan-grid", {},
            h("div.plan-row.head", {}, h("span", {}, "Task"), h("div.track", {}, [...new Set(marks)].map(hour => h("span", {style: {left: percent(hour)}}, `${hour} h`)))),
            plan.rows.map(row => h("div.plan-row", {},
                h("div", {}, h("button.btn.link", {onclick: () => openTask(app, row.id)}, row.title),
                    h("div.muted", {style: {fontSize: "13px", paddingBottom: "6px"}}, `${row.hours} h, ${row.assigneeName ?? "unassigned"}`)),
                h("div.track", {role: "img", "aria-label": `Hour ${row.earliestStart} to ${row.earliestFinish}, ${row.critical ? "critical" : `${row.slack} hours spare`}`},
                    h(`div.bar${row.critical ? ".critical" : ""}`, {style: {left: percent(row.earliestStart), width: percent(row.hours)}}),
                    row.slack > 0 && h("div.slack", {style: {left: percent(row.earliestFinish), width: percent(row.slack)}})))))),
        h("p.muted", {}, "The plan assumes that tasks without a dependency between them can be done at the same time."));
}
