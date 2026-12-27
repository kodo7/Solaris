---
name: release
description: Publishes a new version of the Solaris client to players through the updater. Use when asked to create, publish or ship a release or a new version, or to test a release locally.
---

# Releasing Solaris

`updater\publish.ps1` does the whole release: it builds the committed code, adds a commit to the
`release` branch and pushes it together with `main`. Players' launchers get it within about
5 minutes. It cannot be taken back quietly, so the user confirms every release.

## Publish

1. Run `git status`. Uncommitted changes besides `build.xml` and `Solaris.iml` block the release:
   show them, ask which belong in it, and commit those on `main`. Never commit `build.xml` or
   `Solaris.iml`.
2. If `updater\` changed since the last release, test locally first (below).
3. Show what the release will contain. Run `git fetch origin release`, read `<sha>` from
   "Built from main <sha>" in `git log -1 origin/release`, then `git log --oneline <sha>..HEAD`.
   If there is no `release` branch yet, this is the first release.
4. Ask the user to confirm. Only after a yes, run:
   `powershell -NoProfile -ExecutionPolicy Bypass -File updater\publish.ps1 -Yes`
5. Report what it printed: "Published <version>", or "Nothing new". Then check that
   `curl https://raw.githubusercontent.com/kodo7/Solaris/release/latest.txt` shows that version
   (GitHub can serve the old one for about 5 minutes).

## Test locally (nothing is pushed)

Use a new folder under the temp directory, with full paths. The changes must be committed.

1. `powershell -NoProfile -ExecutionPolicy Bypass -File updater\publish.ps1 -Local <temp>\release`
2. Serve it in the background: `& "$env:JAVA_HOME\bin\jwebserver.exe" -d <temp>\release -p 8000`
3. Unzip `<temp>\release\Solaris.zip` into `<temp>\client`, then run:
   `java -jar <temp>\client\launcher.jar --console --no-launch --dir <temp>\client --source http://127.0.0.1:8000/`
4. Stop the server and delete the temp folder.

## Rules

- Only `publish.ps1` writes to the `release` branch. Never edit or force-push that branch.
- Players get only the files listed in `publish.ps1`. Never add `settings.ini`, `data\`, chats,
  screenshots, map or cave, and ask before adding anything else.
- The launcher never replaces a file a player already has in `alerts\`, so a changed sound in
  `etc\needed\alerts` reaches only new players (a new file name reaches everyone). The alarm
  sounds in `bundled\data\alerts` are inside the client, so changes to them reach everyone.
- To undo a bad release, revert the commit on `main` and publish again.
