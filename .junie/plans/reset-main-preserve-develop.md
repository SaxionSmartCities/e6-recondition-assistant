---
sessionId: session-261129-100138-x6t8
---

# Procedure

### Goal
Move local and remote `main` to `2540d1c2b81d7afba7c62ee0aebd4ba8db625f18` while keeping the existing full history on `develop`. No application files or checklist edits are required.

### Current state
The clean working tree is on `develop`. Local `main`, `develop`, `origin/main`, and `origin/develop` currently point to `e7c1387`; the target is the second first-parent commit. Remote-tracking refs are cached, so verify the actual remote before changing anything.

### Commands (PowerShell)
Run each command only after the previous one succeeds. First refresh and inspect:
```powershell
git fetch origin
git status --short --branch
git branch -avv
git log --oneline --graph --decorate --all -15
```
Confirm the working tree is clean and that `develop`, `origin/develop`, `main`, and `origin/main` still all point to the same current tip. If not, stop and investigate; do not overwrite `develop`. Confirm `develop` is checked out and verify the target remains an ancestor:
```powershell
git merge-base --is-ancestor 2540d1c2b81d7afba7c62ee0aebd4ba8db625f18 develop
```
A successful exit code means the check passed. Capture the fetched remote main tip, and ensure the preserved branch is published:
```powershell
$expectedMain = git rev-parse refs/remotes/origin/main
git push origin develop:develop
git ls-remote origin refs/heads/develop
```
Confirm the returned `develop` hash matches local `develop` before continuing. Then move only the local `main` branch and update the remote with an explicit lease:
```powershell
git branch -f main 2540d1c2b81d7afba7c62ee0aebd4ba8db625f18
git push "--force-with-lease=refs/heads/main:$expectedMain" origin refs/heads/main:refs/heads/main
```
This rewrites remote `main`; the lease rejects an unexpected remote change. If the push is rejected, do not force blindly: fetch and reassess. Branch protection or server rules may prevent the rewrite and require an authorized configuration change.

### Verify and recover
```powershell
git branch -avv
git ls-remote origin refs/heads/main refs/heads/develop
git log --oneline --graph --decorate --all -15
```
Verify both `main` refs equal the target and both `develop` refs retain the original tip. Working files remain at `develop`; switching to `main` later will show the older project snapshot. To restore `main`, while still on `develop`, run `git branch -f main develop` and push it with an explicit lease against the then-current remote `main` hash.

# Delivery Steps

###   Step 1: Confirm and preserve existing history
The current full history is verified and retained on remote `develop`.
- Fetch `origin` and inspect the clean working tree and branch pointers.
- Confirm the target is an ancestor and all four branch pointers match; stop on unexpected divergence.
- Record the fetched `origin/main` hash, push `develop` normally, and verify its remote hash.

###   Step 2: Move and verify main
Local and remote `main` point to the requested second commit while `develop` remains unchanged.
- Move local `main` without checking it out or changing working files.
- Push only `main` with an explicit expected-hash lease; stop if rejected.
- Verify local and remote hashes for both branches and inspect the history graph.