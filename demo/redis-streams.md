# Equipment checkout worker

This example service writes checkout events to a Redis stream. A consumer group distributes deliveries across workers. Each event has a reservation ID, which the worker uses to check whether the operation has already been applied.

## Acknowledgement and recovery

A worker acknowledges an event after it saves the result. If the worker exits before acknowledgement, the delivery stays pending. Another instance may reclaim the pending delivery after **45 seconds** of inactivity.

Transient failures are retried twice. After the second retry fails, the worker marks the job as failed and stores the most recent error. An operator can inspect the error and retry the operation.
