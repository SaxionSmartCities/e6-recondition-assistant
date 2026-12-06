# Requirements

Implement Current 2.5 published organization-local family/type selection and atomic job start. Select a published type alone or with its requested published family, or an enabled family alone when no type is published. Reject missing or invalid configurations; never fall back to global examples. Preserve exact source provenance and existing pinned jobs. Preview and publication review remain closed under Current 2.5a.

# Delivery Steps

### ✓ Step 1: Implement published selection and provenance
Implement organization-scoped published selection with family/type inheritance, effective validation, accurate source provenance and the publication gate held through transaction completion. Preserve existing snapshot readability and leave preview and publication guarded. Add focused selection and validation tests.

### ✓ Step 2: Verify atomic start and concurrency
Exercise availability and atomic start, rejection rollback, pinned snapshot stability and publication/start races against disposable PostgreSQL; reconcile affected tests without weakening coverage. Verify backend and frontend builds.

### ✓ Step 3: Record delivery evidence
Update the linked checklist with passing evidence and remaining follow-up scope; retain incomplete parent tasks where appropriate.
