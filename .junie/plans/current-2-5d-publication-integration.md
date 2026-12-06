# Requirements

Implement Current 2.5a draft-preview selection: for each organization-local family and type set, choose its latest draft if present, otherwise its published version. Apply the chosen versions' flags and existing validation; never use global examples as fallback. Preserve authorization, consistent selection under concurrency, published job behavior and existing pinned snapshots. Full-workflow simulation and library copying remain separate.

# Technical Design

Reuse the existing publication gate and family/type resolver. Fetch eligible organization-local versions, select the latest draft per set before published fallback, and resolve and validate the resulting selection. Preserve the existing preview API and isolation boundary; do not introduce operational jobs or other side effects. Record the agreed policy and actual evidence in the authoritative requirements and `tasks.md`, leaving incomplete tasks open.

# Testing

Cover draft/published combinations, latest draft ordering, flags, missing or invalid layers, tenant authorization, no global fallback and provenance. Exercise PostgreSQL concurrency and preview isolation where supported; run focused regressions and build. Report infrastructure blockers and clean only resources created for testing.

# Delivery Steps

### ✓ Step 1: Implement draft-preview selection
Implement organization-local selection under the publication gate and verify selection, authorization and validation using focused tests.

### ✓ Step 2: Verify integration and record policy
Verify PostgreSQL concurrency and isolation, run relevant regression tests and build, and document the agreed policy and evidence without claiming full-workflow preview or library copying.
