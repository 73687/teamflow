package pl.vistula.teamflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import pl.vistula.teamflow.analytics.ExecutionPlanner;
import pl.vistula.teamflow.analytics.ExecutionPlanner.Input;
import pl.vistula.teamflow.analytics.ExecutionPlanner.Plan;
import pl.vistula.teamflow.analytics.ExecutionPlanner.Step;
import pl.vistula.teamflow.task.DependencyRepository.Edge;

class ExecutionPlannerTest {

    @Test
    void emptyProjectTakesNoTime() {
        assertThat(ExecutionPlanner.plan(List.of(), List.of()).totalHours()).isZero();
    }

    /** 1 -> 2 -> 4 takes 3+5+2 hours; the parallel task 3 (1 hour) can slip by 4. */
    @Test
    void findsCriticalPathAndSlack() {
        Plan plan = ExecutionPlanner.plan(
                List.of(new Input(1L, 3), new Input(2L, 5), new Input(3L, 1), new Input(4L, 2)),
                List.of(new Edge(2L, 1L), new Edge(3L, 1L), new Edge(4L, 2L), new Edge(4L, 3L)));

        assertThat(plan.totalHours()).isEqualTo(10);
        assertThat(plan.steps()).filteredOn(Step::critical).extracting(Step::id).containsExactly(1L, 2L, 4L);
        assertThat(plan.steps()).filteredOn(s -> s.id() == 3L).singleElement()
                .satisfies(s -> {
                    assertThat(s.earliestStart()).isEqualTo(3);
                    assertThat(s.slack()).isEqualTo(4);
                });
    }

    @Test
    void finishedTasksAreNeverCritical() {
        Plan plan = ExecutionPlanner.plan(List.of(new Input(1L, 0), new Input(2L, 4)), List.of(new Edge(2L, 1L)));

        assertThat(plan.totalHours()).isEqualTo(4);
        assertThat(plan.steps()).filteredOn(Step::critical).extracting(Step::id).containsExactly(2L);
    }

    @Test
    void rejectsCycle() {
        assertThatThrownBy(() -> ExecutionPlanner.plan(List.of(new Input(1L, 1), new Input(2L, 1)),
                List.of(new Edge(1L, 2L), new Edge(2L, 1L)))).isInstanceOf(IllegalStateException.class);
    }

    /** 200 layers of 2 tasks hold 2^199 different paths; the algorithm must not walk them one by one. */
    @Test
    @Timeout(2)
    void staysFastWhenThereAreManyPaths() {
        List<Input> tasks = LongStream.range(0, 400).mapToObj(id -> new Input(id, 1)).toList();
        List<Edge> edges = new ArrayList<>();
        for (long layer = 1; layer < 200; layer++) {
            for (long a = 0; a < 2; a++) {
                for (long b = 0; b < 2; b++) {
                    edges.add(new Edge(layer * 2 + a, (layer - 1) * 2 + b));
                }
            }
        }
        assertThat(ExecutionPlanner.plan(tasks, edges).totalHours()).isEqualTo(200);
    }
}
