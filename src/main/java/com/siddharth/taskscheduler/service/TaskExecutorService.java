package com.siddharth.taskscheduler.service;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Service;

import com.siddharth.taskscheduler.model.Task;

@Service
public class TaskExecutorService implements SmartLifecycle {

    private final MinHeapPriorityQueue readyQueue;
    private final TaskSchedulerService taskSchedulerService;
    private final int workerPoolSize;
    private final long pollIntervalMs;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private ExecutorService workerPool;
    private Thread dispatcherThread;

    public TaskExecutorService(
            MinHeapPriorityQueue readyQueue,
            TaskSchedulerService taskSchedulerService,
            @Value("${scheduler.worker-pool-size}") int workerPoolSize,
            @Value("${scheduler.poll-interval-ms}") long pollIntervalMs
    ) {
        this.readyQueue = readyQueue;
        this.taskSchedulerService = taskSchedulerService;
        this.workerPoolSize = workerPoolSize;
        this.pollIntervalMs = pollIntervalMs;
    }

    @Override
    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }

        workerPool = Executors.newFixedThreadPool(workerPoolSize);
        dispatcherThread = new Thread(this::dispatchLoop, "task-scheduler-dispatcher");
        dispatcherThread.setDaemon(true);
        dispatcherThread.start();
    }

    @Override
    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }

        if (dispatcherThread != null) {
            dispatcherThread.interrupt();
        }
        if (workerPool != null) {
            workerPool.shutdown();
            try {
                if (!workerPool.awaitTermination(5, TimeUnit.SECONDS)) {
                    workerPool.shutdownNow();
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                workerPool.shutdownNow();
            }
        }
    }

    @Override
    public void stop(Runnable callback) {
        try {
            stop();
        } finally {
            callback.run();
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    private void dispatchLoop() {
        while (running.get()) {
            Instant now = Instant.now();
            Optional<Task> nextTask = readyQueue.extractMinIfAvailable(now);
            if (nextTask.isEmpty()) {
                sleep(pollIntervalMs);
                continue;
            }

            workerPool.submit(() -> execute(nextTask.get().getId()));
        }
    }

    private void execute(Long taskId) {
        Optional<Task> runningTask = taskSchedulerService.markRunning(taskId);
        if (runningTask.isEmpty()) {
            return;
        }

        try {
            perform(runningTask.get());
            taskSchedulerService.onTaskCompleted(taskId);
        } catch (Exception ex) {
            taskSchedulerService.onTaskFailed(taskId, ex);
        }
    }

    private void perform(Task task) {
        String payload = task.getPayload();
        if (payload != null && payload.contains("\"fail\":true")) {
            throw new IllegalStateException("Task payload requested failure");
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(Math.max(1, millis));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
