package com.siddharth.taskscheduler.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.siddharth.taskscheduler.model.Task;

@Component
public class MinHeapPriorityQueue {

    private final List<Task> heap = new ArrayList<>();
    private final Set<Long> queuedTaskIds = new HashSet<>();

    private final Comparator<Task> taskComparator = Comparator
            .comparing(Task::getAvailableAt)
            .thenComparingInt(Task::getPriority)
            .thenComparing(Task::getDeadline)
            .thenComparing(Task::getId, Comparator.nullsLast(Long::compareTo));

    public synchronized void insert(Task task) {
        if (task == null) {
            throw new IllegalArgumentException("task is required");
        }
        if (task.getId() != null && !queuedTaskIds.add(task.getId())) {
            return;
        }

        heap.add(task);
        heapifyUp(heap.size() - 1);
    }

    public synchronized Optional<Task> extractMin() {
        if (heap.isEmpty()) {
            return Optional.empty();
        }

        Task min = heap.get(0);
        removeQueuedId(min);

        Task last = heap.remove(heap.size() - 1);
        if (!heap.isEmpty()) {
            heap.set(0, last);
            heapifyDown(0);
        }

        return Optional.of(min);
    }

    public synchronized Optional<Task> extractMinIfAvailable(Instant now) {
        if (heap.isEmpty()) {
            return Optional.empty();
        }

        Task min = heap.get(0);
        if (min.getAvailableAt() != null && min.getAvailableAt().isAfter(now)) {
            return Optional.empty();
        }

        return extractMin();
    }

    public synchronized Optional<Task> peek() {
        return heap.isEmpty() ? Optional.empty() : Optional.of(heap.get(0));
    }

    public synchronized void removeByTaskId(Long taskId) {
        if (taskId == null || !queuedTaskIds.remove(taskId)) {
            return;
        }

        for (int index = 0; index < heap.size(); index++) {
            if (taskId.equals(heap.get(index).getId())) {
                Task last = heap.remove(heap.size() - 1);
                if (index < heap.size()) {
                    heap.set(index, last);
                    heapifyDown(index);
                    heapifyUp(index);
                }
                return;
            }
        }
    }

    public synchronized void rebuild(Collection<Task> tasks) {
        clear();
        for (Task task : tasks) {
            insert(task);
        }
    }

    public synchronized void clear() {
        heap.clear();
        queuedTaskIds.clear();
    }

    public synchronized int size() {
        return heap.size();
    }

    public synchronized boolean isEmpty() {
        return heap.isEmpty();
    }

    private void heapifyUp(int index) {
        while (index > 0) {
            int parentIndex = (index - 1) / 2;
            if (compare(index, parentIndex) >= 0) {
                return;
            }
            swap(index, parentIndex);
            index = parentIndex;
        }
    }

    private void heapifyDown(int index) {
        while (true) {
            int leftChild = (2 * index) + 1;
            int rightChild = (2 * index) + 2;
            int smallest = index;

            if (leftChild < heap.size() && compare(leftChild, smallest) < 0) {
                smallest = leftChild;
            }
            if (rightChild < heap.size() && compare(rightChild, smallest) < 0) {
                smallest = rightChild;
            }
            if (smallest == index) {
                return;
            }

            swap(index, smallest);
            index = smallest;
        }
    }

    private int compare(int leftIndex, int rightIndex) {
        return taskComparator.compare(heap.get(leftIndex), heap.get(rightIndex));
    }

    private void swap(int leftIndex, int rightIndex) {
        Task temp = heap.get(leftIndex);
        heap.set(leftIndex, heap.get(rightIndex));
        heap.set(rightIndex, temp);
    }

    private void removeQueuedId(Task task) {
        if (task.getId() != null) {
            queuedTaskIds.remove(task.getId());
        }
    }
}
