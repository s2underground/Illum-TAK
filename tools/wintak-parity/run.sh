#!/usr/bin/env bash
# Runs the Android (Java) core and the WinTAK (C#) core over the same nights
# and compares every field. Needs: JDK 11+, .NET 8 SDK, python3, git.
#
#   tools/wintak-parity/run.sh [path/to/wintak]
#
# path/to/wintak is the wintak/ folder of a checkout of the WinTAK port. With
# no argument the script fetches it from pull request #1 into a temporary
# worktree. Results go to tools/wintak-parity/out/ (java.tsv, csharp.tsv,
# report.md); nothing in the repository is changed.
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(git -C "$here" rev-parse --show-toplevel)"
out="$here/out"
scratch="$(mktemp -d)"
worktree=""
cleanup() {
  if [ -n "$worktree" ]; then git -C "$root" worktree remove --force "$worktree" >/dev/null 2>&1 || true; fi
  rm -rf "$scratch"
}
trap cleanup EXIT
mkdir -p "$out"

wintak="${1:-${WINTAK_DIR:-}}"
if [ -z "$wintak" ]; then
  worktree="$scratch/pr1"
  git -C "$root" fetch --quiet origin pull/1/head
  git -C "$root" worktree add --quiet --detach "$worktree" FETCH_HEAD
  wintak="$worktree/wintak"
  echo "WinTAK port: PR #1 at $(git -C "$worktree" rev-parse --short HEAD)"
fi
[ -f "$wintak/Illum.Core/Illum.Core.csproj" ] || { echo "no Illum.Core.csproj under $wintak" >&2; exit 1; }

cases="$here/cases.tsv"
tzmap="$root/app/src/main/assets/tzmap.bin"

# Java: compile the core as it is on this branch, plus the dumper.
mkdir -p "$scratch/java"
javac -nowarn -encoding UTF-8 -d "$scratch/java" \
  "$root"/app/src/main/java/com/atakmap/android/illum/plugin/core/*.java \
  "$here/java/ParityDump.java"
java -cp "$scratch/java" ParityDump "$cases" "$tzmap" "$out/java.tsv"

# C#: copy the port's core next to the dumper and build both for net8.0
# (the port itself targets net48 for WinTAK; nothing else is changed).
mkdir -p "$scratch/cs/wintak" "$scratch/cs/app/src/main/assets" "$scratch/cs/dump"
cp -R "$wintak/Illum.Core" "$scratch/cs/wintak/Illum.Core"
rm -rf "$scratch/cs/wintak/Illum.Core/bin" "$scratch/cs/wintak/Illum.Core/obj"
cp "$tzmap" "$scratch/cs/app/src/main/assets/tzmap.bin"
cp "$here/csharp/Dump.cs" "$here/csharp/Dump.csproj" "$scratch/cs/dump/"
cat > "$scratch/cs/Directory.Build.props" <<'PROPS'
<Project>
  <PropertyGroup>
    <TargetFramework>net8.0</TargetFramework>
    <LangVersion>latest</LangVersion>
    <Deterministic>true</Deterministic>
  </PropertyGroup>
</Project>
PROPS
dotnet build "$scratch/cs/dump/Dump.csproj" -c Release --nologo -v quiet \
  -p:IllumCore="$scratch/cs/wintak/Illum.Core/Illum.Core.csproj" >"$scratch/build.log" \
  || { cat "$scratch/build.log"; exit 1; }
dotnet "$scratch/cs/dump/bin/Release/net8.0/IllumParityDump.dll" "$cases" "$tzmap" "$out/csharp.tsv"

python3 "$here/compare.py" "$out/java.tsv" "$out/csharp.tsv" "$out/report.md"
echo "Report: $out/report.md"
