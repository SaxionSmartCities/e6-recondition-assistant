# ADR: Selection of Workflow Management Framework

> **Review status: Needs review.** See the [ADR index](index.md). The database-backed decision below supersedes the original Temporal decision; the [workflow model](../design/workflow-model.md) is authoritative for workflow behavior.

## Status
The original Temporal decision is superseded by the database-backed decision below and retained for context.

## Current decision: database-backed job transitions
The reconditioning process is human-driven and has no durable timers, external retries,
background processing, or multi-system orchestration. `JobService` executes transitions
synchronously in database transactions, using a pure transition helper for the rules.
Jobs retain their committed effective-configuration snapshot, current action, revision,
attempts, escalation history, audit events, and idempotent submission results. Row locking,
authorization, and atomic persistence protect concurrent actions. Approved actions are
shown as instructions and require human confirmation.

Snapshot creation can commit before job creation; an unused snapshot is acceptable.
There is no migration of prior Temporal executions or existing data. The application owns
durability and observability and must revisit this decision if timers or external orchestration
become requirements. No workflow engine, workers, or task queue are required.

## Historical context and considered options

The following context, drivers and options describe the original decision, not current workflow requirements.

### Context
The "Guided Reconditioning Application" requires a robust mechanism to manage step-by-step workflows for non-technical staff. According to the [High-level Requirements](../requirements/High_level_requirements.md) and [Functional Requirements](../requirements/Functional_Requirements.md), the system must:
- Enforce mandatory, linear progression through tasks.
- Handle conditional branching automatically based on user input.
- Ensure high reliability and persistence, as reconditioning jobs can span hours or days.
- Provide full auditability and immutability of recorded actions.
- Support "system-controlled" work where technical complexity is absorbed by the platform.

The architectural decision centers on whether to use a specialized workflow engine (Temporal or Camunda) or to build a custom state management solution.

## Decision Drivers
1. **Developer Productivity**: Time to implement complex state machines and retry logic.
2. **Reliability & Persistence**: Ability to survive system restarts and handle long-running processes without data loss.
3. **Auditability**: Out-of-the-box support for event logging and history.
4. **Scalability**: Support for multiple concurrent workers and jobs.
5. **Operational Complexity**: Infrastructure requirements for running and maintaining the framework.
6. **Alignment with Requirements**: Support for "Replace skill with system" principle.

## Considered Options

### 1. Temporal
Temporal is a code-centric workflow orchestration platform that treats workflows as "durable functions".

- **Pros**:
    - **Durability**: Workflows are virtually "immortal"; they can run for years, surviving failures and restarts.
    - **Code-First**: Workflows are defined in standard Java, allowing for strong typing, IDE support, and unit testing.
    - **Scalability**: Designed for high throughput and massive scale.
    - **Rich Tooling**: Temporal Web UI provides excellent visibility into workflow history and state.
    - **Retry Logic**: Built-in support for sophisticated activity retries and error handling.
- **Cons**:
    - **Learning Curve**: Requires understanding of determinism rules and Temporal primitives.
    - **Infrastructure**: Requires a separate Temporal server cluster (though a dev server is easy to run).

### 2. Camunda (BPMN 2.0)
Camunda is a traditional Business Process Management (BPM) suite based on the BPMN 2.0 standard.

- **Pros**:
    - **Visual Modeling**: BPMN diagrams provide a visual representation of workflows that can be shared with non-technical stakeholders.
    - **Maturity**: Well-established in the enterprise space with extensive documentation.
    - **Low-Code Options**: Can be used with minimal coding for simple logic.
- **Cons**:
    - **BPMN Impedance Mismatch**: Mapping complex, dynamic logic to visual diagrams can lead to "spaghetti BPMN".
    - **Deployment Overhead**: Traditional Camunda often requires a heavy-weight engine integration.
    - **Developer Experience**: Often requires specialized tooling for diagramming and XML-based configurations.

### 3. Custom-Built Solution
Building a custom state machine using a database (e.g., Postgres) and a task queue.

- **Pros**:
    - **No External Dependency**: Complete control over the implementation and no need for additional infrastructure.
    - **Simplicity (Initially)**: For very simple linear flows, a status column in a database might suffice.
- **Cons**:
    - **"Reinventing the Wheel"**: Implementing reliable retries, timers, and state transitions is error-prone and time-consuming.
    - **Poor Observability**: Lack of a specialized UI for debugging long-running flows.
    - **Maintenance Burden**: High long-term cost as complexity grows (e.g., adding sub-workflows or complex branching).

## Superseded decision: Temporal
We have chosen **Temporal** as the workflow management framework.

### Justification
1. **Support for Long-Running Jobs**: Reconditioning jobs fit the "durable function" model perfectly. Temporal ensures that if a server goes down, the job resumes exactly where it left off.
2. **Deterministic Orchestration**: The requirement for "linear progression" and "conditional branching handled automatically" is a core strength of Temporal's orchestration model.
3. **Auditability**: Temporal's Event History provides a built-in, immutable audit trail of every step taken by the operator, satisfying the "all actions must be system-recorded" requirement.
4. **Developer Experience**: Given the project uses Java 21 and Jakarta EE 11, the Temporal Java SDK allows developers to use familiar tools and patterns (records, interfaces) while ensuring workflow safety.
5. **Separation of Concerns**: Temporal enforces a clean separation between workflow orchestration (deterministic) and I/O activities (non-deterministic), which aligns with the goal of absorbing technical complexity.

## Historical consequences of the Temporal decision
- **Determinism Constraint**: Developers must strictly follow Temporal's determinism rules (no `System.currentTimeMillis()`, etc., in workflows).
- **Infrastructure Requirements**: A Temporal cluster must be maintained in the production environment.
- **Testing Patterns**: Integration tests will use `TestWorkflowEnvironment` for time-skipping and workflow validation.
- **Worker Management**: Standalone workers or worker managers within Wildfly need to be configured to poll task queues.
