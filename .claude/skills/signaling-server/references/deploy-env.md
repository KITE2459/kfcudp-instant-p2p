# Signaling environments, test signaling and deploys

**Default signaling is production** (`wss://kite-private-cloud.kro.kr`); the test server is reached with `-Dkfcudp.signaling=<test endpoint>` (see `server/ops/README.md`). The startup log prints `signaling=<url>`. OPs are granted at level 2 (integrated-server default); our ban/kick/op commands check op-list membership, not level.

**Test signaling:** `server/ops/setup-test.sh` (one-time setup) runs a second `mc-signaling-test` behind Caddy on its own port
with its own config dir/AUTH secret/journal, and the **same coturn** as production
(TURN secret copied server-side, never printed). The Caddy deploy script re-adds the test block when that unit exists.

**Deploys install binaries; nothing is built on the server.** `.github/workflows/server-deploy.yml` runs on every `main` push that touches
`server/`: `server/tools/build-release.sh` (admin web → `go vet`/`go test` → linux amd64+arm64 binaries) → test server automatically →
production only when the workflow is run by hand from `main` with `production` on (no environment approval exists on our private-repo plan). Both run `server/ops/install-release.sh`, which keeps `<binary>.prev`, waits
for `/healthz` and rolls back on failure. Deploy jobs are skipped until the repo variable `DEPLOY_ENABLED=true` exists. Manual fallback with
the same steps: `server/tools/deploy.sh test|prod`. There is no production source copy any more — production runs the commit recorded in
`/home/opc/releases/prod.current` on the server.
