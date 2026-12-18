# Release 0.0.10 (2026-12-18)

- Release branch `release/v0.0.10` from dev 809e4dfb in a separate worktree; "chore: prepare 0.0.10" sets
  `mod_version=0.0.10`, adds `docs/releases/0.0.10.md` and the `docs/releasing.md` upgrade-notes entry. Merged into
  master as 8003fa0f ("Release 0.0.10"), back into dev as 8c70c5ac, dev then 0.0.11-dev (07f49a55).
- Owner decisions: ship the 3x3x4 Beam Converter and Quantum Cube with temporary art and say so; operating power on by
  default, with the upgrade stop at the top of the notes.
- Server config path: NeoForge 1.21.1 writes `config/ae2federation-server.toml`; a world's `serverconfig/` copy
  overrides it. An old 0.0.9 config gains `[power] requireOperatingPower = true` on first start (seen in the production
  run), so upgraded domains stop with a red Power gauge at 0 %.
- Production run: reuse `build/release-0.0.9/server` and `client` (rsync without world/logs/saves, swap the mod JAR),
  fifo console `tail -f cmd | ./run.sh nogui`, portablemc with `--work-dir build/release-0.0.10/client`, Xvfb at
  1600x960, `input.py` XTEST driver. The fixture has no FE source, so the crafting flow runs with
  `requireOperatingPower = false`. Click positions at 1600x960 GUI scale 2: pattern #0 (200,222), nether Endpoint card
  (850,177), Map #0 here (1308,474); terminal stone (672,344) middle click, BackSpace, `8`, Next (900,491), Start
  (935,653). Furnace at nether 203 72 205, source chest 201 70 203, CPU 201 70 204, subnet chest nether 203 70 206.
- Amending a docs-only file after the build did not change the JAR: a rebuild at the release head gave the same
  SHA-256, so the build is reproducible across docs-only commits.
- Guide check: `runGuideClient` on a spare Xvfb, count `Compiling ae2federation:` lines (34 pages) and grep for
  PageCompiler warnings.
