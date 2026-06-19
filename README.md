# Smart Task Scheduler

A Spring Boot task scheduler with priority queue ordering, DAG dependency resolution, retry backoff, and runtime metrics.

## Features

- Priority-based binary heap queue with `(availableAt, priority, deadline)` ordering
- Task dependency graph using Kahn's topological sort and cycle detection
- Retry state machine with exponential backoff delays
- Startup recovery from persisted `PENDING`, `READY`, and `RETRYING` tasks
- REST API with task submission, lookup, deletion, dependency metadata, and runtime metrics
- JWT-based authentication for secured endpoints
- Swagger / OpenAPI UI for interactive API exploration

## API Endpoints

### Authentication

- `POST /api/auth/login`
  - Request: `{ "username": "admin", "password": "admin" }`
  - Response: `{ "token": "...", "type": "Bearer" }`

### Task Management

- `POST /api/tasks`
  - Create a task with `priority`, `deadline`, `payload`, and optional `dependsOn` list
- `GET /api/tasks`
  - List tasks, optionally filtered by `status`
- `GET /api/tasks/{id}`
  - Retrieve a task with dependency metadata
- `GET /api/tasks/{id}/dependents`
  - List task IDs that depend on a specific task
- `DELETE /api/tasks/{id}`
  - Remove a task if no other tasks depend on it

### Metrics

- `GET /api/tasks/metrics`
  - Returns scheduler runtime metrics including queue depth and overdue ready tasks

## Example workflow

Create a task without dependencies:

```bash
curl -X POST http://localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -d '{
    "priority": 1,
    "deadline": "2026-07-01T12:00:00Z",
    "payload": "{\"action\":\"send-email\"}"
  }'
```

Create a dependent task that waits for the first task to complete:

```bash
curl -X POST http://localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -d '{
    "priority": 2,
    "deadline": "2026-07-01T12:05:00Z",
    "dependsOn": [1],
    "payload": "{\"action\":\"generate-report\"}"
  }'
```

Create a task that deliberately fails and is retried:

```bash
curl -X POST http://localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -d '{
    "priority": 1,
    "deadline": "2026-07-01T12:10:00Z",
    "payload": "{\"fail\":true}"
  }'
```

- `TaskExecutorService` will mark this task `FAILED`, then `RETRYING`.
- The scheduler uses exponential backoff and reinserts the task once its `availableAt` delay expires.

Use these endpoints to inspect task state and dependencies:

```bash
curl http://localhost:8080/api/tasks/1
curl http://localhost:8080/api/tasks/1/dependents
curl http://localhost:8080/api/tasks/metrics
```

## Running

Use Maven to build and run:

```bash
mvn spring-boot:run
```

Then open Swagger UI at:

```text
http://localhost:8080/swagger-ui.html
```

## Configuration

The project uses `src/main/resources/application.properties` with sensible defaults and environment overrides.

## Architecture

- `MinHeapPriorityQueue` is a custom array-backed binary min-heap
- `DependencyGraphService` validates DAG creation and checks ready dependencies
- `TaskExecutorService` polls the heap, submits tasks for execution, and handles delayed retries
- `RetryService` calculates exponential backoff and marks tasks `RETRYING`

## Unique Improvements

- `availableAt` ordering makes retry and delayed scheduling first-class
- dependency metadata in task responses
- Swagger UI for documentation and testing
- runtime scheduler metrics endpoint
