---
name: release
description: Release a new version of Flashpad. Bumps appVersion in a pull request, then (after it is merged, and only with the user's go-ahead) tags the merge commit so the Release workflow builds, signs and publishes the APK. Use when asked to release, cut, ship or publish a new version.
---

# Releasing Flashpad

Releases are built and published by `.github/workflows/release.yml` when a `v*` tag is pushed (see "Releasing" in the
README). `appVersion` in `app/build.gradle.kts` is the version; `versionCode` is derived from it. `v*` tags can't be
moved or deleted once pushed, so a bad release is fixed by releasing the next patch version.

**Never merge the pull request, and never push a tag without asking the user first in that turn:** pushing a tag
publishes a public release that can't be undone.

## 1. Pick the version

```sh
git fetch --tags origin
git describe --tags --abbrev=0 origin/master        # the last release, e.g. v1.3.0
git log --oneline <last-tag>..origin/master
```

Suggest a version from those commits (semver): a new user-facing feature bumps the minor version, fixes and small
changes bump the patch. Renovate updates and README-only changes alone don't need a release. Tell the user what's in it
and the version you suggest, and let them confirm it.

## 2. Bump the version in a pull request

```sh
git switch master && git pull
git switch -c release/<version>
```

Set `val appVersion = "<version>"` in `app/build.gradle.kts`, the only line to change. Run the unit tests
(`./gradlew testDebugUnitTest`, `gradlew.bat` on Windows), then commit as `Bump version to <version>`, push, and open a
pull request into `master` with the same title. The body lists what's in the release, from the commits since the last
tag. Give the user the link: they merge it.

If the signing secrets were changed since the last release, suggest a dry run, which builds and signs but publishes
nothing: `gh workflow run release.yml`, then
`gh run watch $(gh run list --workflow release.yml --limit 1 --json databaseId -q '.[0].databaseId')`.

## 3. Tag the merge commit (after the user merges, and only when they say to)

Check the pull request is merged (`gh pr view <number> --json state,mergeCommit`), then:

```sh
git switch master && git pull
sed -n 's/^val appVersion = "\(.*\)"$/\1/p' app/build.gradle.kts   # must print <version>
```

Ask the user to confirm the tag, naming it and the commit (e.g. "Push tag v1.4.0 on abc1234 to publish Flashpad 1.4.0?").
Only then:

```sh
git tag -a v<version> -m "Flashpad <version>"
git push origin v<version>
```

## 4. Watch the release

```sh
gh run list --workflow release.yml --limit 1
gh run watch <run id> --exit-status
gh release view v<version>
```

The release should have `flashpad-<version>.apk`, `flashpad-<version>.apk.sha256` and auto-generated notes. Give the
user the release link.

If the run fails: the tag stays. Find the cause from the run's log (`gh run view <run id> --log-failed`). If it needs a
code or workflow change, fix it in a pull request, then release the next patch version from step 2. If it was a
transient failure, rerun the workflow on the same tag (`gh run rerun <run id>`).
