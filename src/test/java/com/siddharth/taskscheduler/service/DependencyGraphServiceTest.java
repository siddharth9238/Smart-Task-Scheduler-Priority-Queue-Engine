package com.siddharth.taskscheduler.service;

import com.siddharth.taskscheduler.exception.CyclicDependencyException;
import com.siddharth.taskscheduler.model.TaskDependency;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DependencyGraphServiceTest {

    private final DependencyGraphService dependencyGraphService = new DependencyGraphService(null, null);

    @Test
    void topologicalSortReturnsValidOrderForDag() {
        List<Long> order = dependencyGraphService.topologicalSort(
                List.of(1L, 2L, 3L, 4L),
                List.of(
                        dependency(2L, 1L),
                        dependency(3L, 1L),
                        dependency(4L, 2L),
                        dependency(4L, 3L)
                )
        );

        assertThat(order).containsExactly(1L, 2L, 3L, 4L);
        assertThat(order.indexOf(1L)).isLessThan(order.indexOf(2L));
        assertThat(order.indexOf(1L)).isLessThan(order.indexOf(3L));
        assertThat(order.indexOf(2L)).isLessThan(order.indexOf(4L));
        assertThat(order.indexOf(3L)).isLessThan(order.indexOf(4L));
    }

    @Test
    void topologicalSortThrowsWhenCycleExists() {
        assertThatThrownBy(() -> dependencyGraphService.topologicalSort(
                List.of(1L, 2L, 3L),
                List.of(
                        dependency(2L, 1L),
                        dependency(3L, 2L),
                        dependency(1L, 3L)
                )
        ))
                .isInstanceOf(CyclicDependencyException.class)
                .hasMessageContaining("cycle");
    }

    @Test
    void topologicalSortIncludesDisconnectedTasks() {
        List<Long> order = dependencyGraphService.topologicalSort(
                List.of(1L, 2L, 3L),
                List.of(dependency(2L, 1L))
        );

        assertThat(order).containsExactly(1L, 2L, 3L);
    }

    private TaskDependency dependency(Long taskId, Long dependsOnTaskId) {
        return new TaskDependency(taskId, dependsOnTaskId);
    }
}
