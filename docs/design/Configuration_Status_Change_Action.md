# Relationship between Configuration Version Status and Change Log Action

> **Status: Proposed.** See the [design index](index.md) before relying on this document.

The relationship between the `status` field in `ConfigurationVersion` and the `actionType` field in `ConfigurationChangeLog` is that of **State vs. Transition (Event)**.

## 1. ConfigurationVersion.status (The "State")
The `status` field represents the **current lifecycle state** of a specific configuration version. It can have the following values:
- `DRAFT`: The initial state when a version is being created or modified.
- `PENDING_APPROVAL`: The version is locked and waiting for a reviewer's decision.
- `APPROVED`: The version has been reviewed and accepted but not yet released.
- `PUBLISHED`: The version is currently active and can be used by devices.
- `RETIRED`: The version is no longer active and has been replaced or deactivated.

## 2. ConfigurationChangeLog.actionType (The "Transition/Action")
The `actionType` field represents the **action or event** that was performed on a configuration version, triggering an audit entry. While it often mirrors the names of statuses, it describes the *verb* performed by a user rather than the *noun* of the current state.

- **Audit Trail**: Every time the `status` of a `ConfigurationVersion` changes (or when metadata like the `changeSummary` is updated), a new entry is created in the `ConfigurationChangeLog`.
- **Relationship**: The `actionType` identifies *what happened* (e.g., `PUBLISH`), which resulted in the `ConfigurationVersion` moving to a specific `status` (e.g., `PUBLISHED`).

## 3. Summary Mapping Table
Typically, the lifecycle transitions look like this:

| Action Performed (`actionType`) | Resulting State (`status`) | Description |
| :--- | :--- | :--- |
| `CREATE` | `DRAFT` | Initial creation of the version record. |
| `SUBMIT` | `PENDING_APPROVAL` | Moving the version into the approval workflow. |
| `APPROVE` | `APPROVED` | Successful review by an authorized user. |
| `PUBLISH` | `PUBLISHED` | Making the version live for consumption. |
| `RETIRE` | `RETIRED` | Deactivating the version. |
| `UPDATE` | *(No change)* | Changing non-status fields (like `change_summary`) while keeping the same state. |

In short, `ConfigurationVersion.status` tells you **where the version is now**, while `ConfigurationChangeLog.actionType` tells you **how it got there**.
