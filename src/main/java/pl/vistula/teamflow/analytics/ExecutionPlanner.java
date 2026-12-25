package pl.vistula.teamflow.analytics;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import pl.vistula.teamflow.task.DependencyRepository.Edge;

/**
 * Critical path method. Plain Java without Spring or a database, so it is easy to unit test.
 *
 * 1. Kahn's algorithm puts the tasks in an order where every blocker comes first.
 * 2. Forward pass:  earliest start = the latest finish among the blockers.
 * 3. Backward pass: latest finish  = the smallest latest start among the tasks that wait for it.
 * 4. Slack = latest start - earliest start. Slack 0 means: any delay moves the end of the project.
 *
 * Every task and edge is visited a constant number of times: O(tasks + edges).
 */
public final class ExecutionPlanner {

    /** hours = remaining work; a finished task has 0. */
    public record Input(Long id, int hours) {
    }

    public record Step(Long id, int earliestStart, int earliestFinish, int slack, boolean critical) {
    }

    public record Plan(int totalHours, List<Step> steps) {
    }

    private ExecutionPlanner() {
    }

    public static Plan plan(List<Input> tasks, List<Edge> edges) {
        Map<Long, Integer> hours = new HashMap<>();
        Map<Long, List<Long>> dependents = new HashMap<>();   // blocker -> tasks that wait for it
        Map<Long, Integer> waitingFor = new HashMap<>();      // task -> number of unprocessed blockers
        for (Input task : tasks) {
            hours.put(task.id(), task.hours());
            dependents.put(task.id(), new ArrayList<>());
            waitingFor.put(task.id(), 0);
        }
        for (Edge edge : edges) {
            dependents.get(edge.dependsOnId()).add(edge.taskId());
            waitingFor.merge(edge.taskId(), 1, Integer::sum);
        }

        // Forward pass in topological order.
        Map<Long, Integer> start = new HashMap<>();
        Deque<Long> ready = new ArrayDeque<>();
        for (Input task : tasks) {
            start.put(task.id(), 0);
            if (waitingFor.get(task.id()) == 0) {
                ready.add(task.id());
            }
        }
        List<Long> order = new ArrayList<>();
        int total = 0;
        while (!ready.isEmpty()) {
            Long id = ready.remove();
            order.add(id);
            int finish = start.get(id) + hours.get(id);
            total = Math.max(total, finish);
            for (Long next : dependents.get(id)) {
                start.merge(next, finish, Math::max);
                if (waitingFor.merge(next, -1, Integer::sum) == 0) {
                    ready.add(next);
                }
            }
        }
        if (order.size() != tasks.size()) {
            throw new IllegalStateException("The dependencies contain a cycle");
        }

        // Backward pass in reverse order.
        Map<Long, Integer> latestStart = new HashMap<>();
        for (int i = order.size() - 1; i >= 0; i--) {
            Long id = order.get(i);
            int latestFinish = total;
            for (Long next : dependents.get(id)) {
                latestFinish = Math.min(latestFinish, latestStart.get(next));
            }
            latestStart.put(id, latestFinish - hours.get(id));
        }

        List<Step> steps = new ArrayList<>();
        for (Long id : order) {
            int slack = latestStart.get(id) - start.get(id);
            steps.add(new Step(id, start.get(id), start.get(id) + hours.get(id), slack,
                    slack == 0 && hours.get(id) > 0));
        }
        return new Plan(total, steps);
    }
}
