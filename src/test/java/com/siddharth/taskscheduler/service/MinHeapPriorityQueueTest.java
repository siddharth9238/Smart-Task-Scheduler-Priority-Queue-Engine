package com.siddharth.taskscheduler.service;

import com.siddharth.taskscheduler.model.Task;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class MinHeapPriorityQueueTest {

    private static final Instant BASE_DEADLINE = Instant.parse("2026-01-01T00:00:00Z");

    private MinHeapPriorityQueue queue;

    @BeforeEach
    void setUp() {
        queue = new MinHeapPriorityQueue();
    }

    @Test
    void extractMinOrdersByPriorityThenDeadline() {
        queue.insert(task(1L, 5, BASE_DEADLINE.plusSeconds(10)));
        queue.insert(task(2L, 1, BASE_DEADLINE.plusSeconds(20)));
        queue.insert(task(3L, 1, BASE_DEADLINE.plusSeconds(5)));
        queue.insert(task(4L, 3, BASE_DEADLINE.plusSeconds(1)));

        assertThat(queue.extractMin()).get().extracting(Task::getId).isEqualTo(3L);
        assertThat(queue.extractMin()).get().extracting(Task::getId).isEqualTo(2L);
        assertThat(queue.extractMin()).get().extracting(Task::getId).isEqualTo(4L);
        assertThat(queue.extractMin()).get().extracting(Task::getId).isEqualTo(1L);
        assertThat(queue.extractMin()).isEmpty();
    }

    @Test
    void peekDoesNotRemoveRoot() {
        queue.insert(task(1L, 2, BASE_DEADLINE.plusSeconds(30)));
        queue.insert(task(2L, 1, BASE_DEADLINE.plusSeconds(30)));

        assertThat(queue.peek()).get().extracting(Task::getId).isEqualTo(2L);
        assertThat(queue.size()).isEqualTo(2);
        assertThat(queue.extractMin()).get().extracting(Task::getId).isEqualTo(2L);
    }

    @Test
    void extractMinIfAvailableSkipsDelayedTasks() {
        Task delayed = task(1L, 1, BASE_DEADLINE.plusSeconds(10));
        delayed.setAvailableAt(BASE_DEADLINE.plusSeconds(60));
        Task immediate = task(2L, 2, BASE_DEADLINE.plusSeconds(5));
        immediate.setAvailableAt(BASE_DEADLINE);

        queue.insert(delayed);
        queue.insert(immediate);

        assertThat(queue.extractMinIfAvailable(BASE_DEADLINE))
                .get()
                .extracting(Task::getId)
                .isEqualTo(2L);

        assertThat(queue.extractMinIfAvailable(BASE_DEADLINE)).isEmpty();
        assertThat(queue.extractMinIfAvailable(BASE_DEADLINE.plusSeconds(60)))
                .get()
                .extracting(Task::getId)
                .isEqualTo(1L);
    }

    @Test
    void removeByTaskIdReheapifiesRemainingTasks() {
        queue.insert(task(1L, 1, BASE_DEADLINE.plusSeconds(30)));
        queue.insert(task(2L, 2, BASE_DEADLINE.plusSeconds(30)));
        queue.insert(task(3L, 3, BASE_DEADLINE.plusSeconds(30)));
        queue.insert(task(4L, 4, BASE_DEADLINE.plusSeconds(30)));

        queue.removeByTaskId(1L);

        assertThat(queue.extractMin()).get().extracting(Task::getId).isEqualTo(2L);
        assertThat(queue.extractMin()).get().extracting(Task::getId).isEqualTo(3L);
        assertThat(queue.extractMin()).get().extracting(Task::getId).isEqualTo(4L);
    }

    @Test
    void ignoresDuplicateTaskIdsAlreadyQueued() {
        queue.insert(task(1L, 5, BASE_DEADLINE.plusSeconds(30)));
        queue.insert(task(1L, 1, BASE_DEADLINE.plusSeconds(1)));

        assertThat(queue.size()).isEqualTo(1);
        assertThat(queue.extractMin()).get().extracting(Task::getPriority).isEqualTo(5);
    }

    private Task task(Long id, int priority, Instant deadline) {
        Task task = new Task(priority, deadline, "{}");
        task.setId(id);
        return task;
    }
}
