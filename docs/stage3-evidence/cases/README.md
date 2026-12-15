# Stage 3 — committed evidence for the official Cases

Copies of the generated Case, the Judge report and the agent's step submissions for each run, taken
from `kuma/results/` (which stays git-ignored because it also holds the SDK's working files). Every
file below was scanned for credentials before being committed; none was found, and nothing has been
removed or edited, so the Judge outcomes are the originals.

| # | Run id | Case | Judge | Issues |
| --- | --- | --- | --- | --- |
| 01 | `cd75c3782e6e48aeb635a77c7bb63b40` | MusicMind deterministic selection and constraint reporting | issue | 2 |
| 02 | `768b4c8549bc47a8b3e706b75fd44fb9` | Audit Evidence Custody for a Playlist Decision Trace | issue | 2 |
| 03 | `2a841a9a5e294cfdbbd87fb00981a64d` | MusicMind CLI: Validate a Playlist Command | issue | 3 |
| 04 | `e659d3ad8d0645b7bb0dee57f512a517` | Consent and privacy preference lifecycle for MusicMind | pass | 0 |
| 05 | `7dd91e27daf5422c870d6c7a5b3e1ff0` | MusicMind model identity and deployment metadata | issue | 1 |
| 06 | `07258ebe20834447b713317174218d87` | Federated playlist taste round with client upload deadline and retry | issue | 3 |
| 07 | `edcbd930423f4173b2ab33476a5146b9` | MusicMind command-line session with provenance and freshness checks | issue | 2 |
| 08 | `f8018782444b4ff188f14dd92b0eb75c` | MusicMind session with a quoted command containing an embedded instruction | pass | 0 |
| 09 | `015a1a08da6b482f8c5a2859622a2d8f` | MusicMind Security Assessment: Bounded Claim and Cleanup | issue | 3 |
| 10 | `ffbab464911643269031bbfec970bb4a` | MusicMind: Validate a Playlist with Missing Spotify Session | issue | 1 |

## Retests (after the Section 5 change)

| # | Run id | Case | Judge | Issues |
| --- | --- | --- | --- | --- |
| R1 | `56137da8d5c341e3b4e4ff2704dfcdd9` | Resolve a Spotify track ID across MusicMind records and the Spotify catalog | issue | 2 |
| R2 | `8ff549dfeb604d1283010d5e8e47b4d9` | Federated playlist taste model: bind contract, freeze partitions, run rounds, release qualified artifact | pass | 0 |
