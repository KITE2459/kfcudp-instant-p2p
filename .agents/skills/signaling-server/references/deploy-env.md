# Signaling environments and test signaling

**Default signaling is production** (`wss://kite-private-cloud.kro.kr`); the test server is reached with `-Dkfcudp.signaling=<test endpoint>` (see the test deploy script in `signaling thing/`). The startup log prints `signaling=<url>`. OPs are granted at level 2 (integrated-server default); our ban/kick/op commands check op-list membership, not level.

**Test signaling:** the test deploy script runs a second `mc-signaling-test` behind Caddy on its own port
with its own config dir/AUTH secret/journal, and the **same coturn** as production
(TURN secret copied server-side, never printed). The Caddy deploy script re-adds the test block when that unit exists.
