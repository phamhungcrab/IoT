---
description: Prioritize Graphify knowledge graph for code navigation and call-flow lookup in this project
---

# Code Navigation & Search Rule

When `graphify-out/graph.json` exists in this project, always prioritize querying the Graphify knowledge graph before running raw file searches (`rg`, `grep`, `find`) or reading files directly:

- **Structural & symbol lookups** (locate definitions, callers/callees, call chains, importers, tests, or file outlines):
  - `graphify def <NAME>`
  - `graphify callers <NAME>` / `graphify callees <NAME>`
  - `graphify chain <FROM> <TO>`
  - `graphify importers <FILE_OR_MODULE>`
  - `graphify tests <NAME>`
  - `graphify outline <FILE>`
- **Broad architecture or cross-file feature questions**:
  - `graphify query "<question>"`
- **Targeted reading**: Only read the specific `file:line` ranges pointed to by the graph output, and only fall back to `rg`/text search for literal strings, config values, comments, or if `graphify` CLI/graph data does not cover the target (e.g., `.sql` files if `tree_sitter_sql` is not installed).
