// Numbers of the project. PostgreSQL calculates them, this file only draws.
import {api} from "./api.js";
import {formatDate, formatTime, h, plural, svg} from "./ui.js";

export async function overviewView(app) {
    const [stats, log] = await Promise.all([api.get(`${app.projectUrl}/stats`), api.get(`${app.projectUrl}/activity`)]);
    const s = stats.summary;
    const number = (value, label, alert) => h("div", {}, h(`b${alert ? ".alert" : ""}`, {}, value), h("span.muted", {}, label));
    return h("div", {style: {display: "grid", gap: "18px"}},
        h("div.panel", {}, h("div.numbers", {},
            number(s.total, "tasks in total"), number(s.inProgress, "in progress"), number(s.done, "done"),
            number(s.overdue, "overdue", s.overdue > 0), number(`${s.remainingHours} h`, "of work left"))),
        h("div.two", {},
            h("div", {style: {display: "grid", gap: "18px"}},
                h("div.panel", {}, h("h2", {}, "Created and completed per week"),
                    h("div.key", {}, h("span", {}, h("i", {style: {background: "#a9c4c0"}}), "Created"), h("span", {}, h("i", {style: {background: "#0f5c56"}}), "Completed")),
                    weekChart(stats.weeks)),
                h("div.panel", {}, h("h2", {}, "Open work per person"),
                    stats.workload.length === 0 ? h("p.muted", {}, "No open tasks.") : stats.workload.map(w => h("div.work", {},
                        h("div.row.spread", {}, h("span", {}, w.name), h("span.muted", {}, `${plural(w.openTasks, "task")}, ${w.openHours} h (${w.sharePercent}%)`)),
                        h("div.meter", {}, h("div", {style: {width: `${w.sharePercent}%`}})))))),
            h("div.panel", {}, h("h2", {}, "Recent activity"),
                h("ul.log", {}, log.slice(0, 15).map(e => h("li", {}, h("b", {}, e.userName), ` ${e.message}`, h("time", {datetime: e.createdAt}, formatTime(e.createdAt))))))));
}

function weekChart(weeks) {
    const height = 150, step = 72;
    const max = Math.max(1, ...weeks.flatMap(w => [w.created, w.completed]));
    const parts = [svg("line", {x1: 0, x2: weeks.length * step, y1: height + 20, y2: height + 20, stroke: "#a9b6b3"})];
    weeks.forEach((week, i) => {
        const bar = (value, offset, fill) => {
            if (value === 0) return;
            const size = value / max * height;
            const x = i * step + offset;
            const label = svg("text", {x: x + 11, y: height + 14 - size, "text-anchor": "middle"});
            label.textContent = value;
            parts.push(svg("rect", {x, y: height + 20 - size, width: 22, height: size, rx: 3, fill}), label);
        };
        bar(week.created, 12, "#a9c4c0");
        bar(week.completed, 37, "#0f5c56");
        const label = svg("text", {x: i * step + 36, y: height + 38, "text-anchor": "middle"});
        label.textContent = formatDate(week.weekStart);
        parts.push(label);
    });
    const summary = weeks.map(w => `${formatDate(w.weekStart)}: ${w.created} created, ${w.completed} completed`).join("; ");
    return svg("svg", {class: "chart", viewBox: `0 0 ${weeks.length * step} ${height + 44}`, role: "img", "aria-label": summary}, ...parts);
}
