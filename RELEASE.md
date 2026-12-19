# Release

GitHub Actions (`.github/workflows/publish.yml`) publishes releases from `v*` tags.
It checks the tag before signing or publishing, builds and tests both variants,
signs with GPG, publishes to Maven Central, and then creates a GitHub Release.
A version in the repository or a tag alone does not mean it has been published.

## Repository secrets (set once)

| Secret | Value |
| ------ | ----- |
| `GPG_PRIVATE_KEY` | Armored private key: `gpg --export-secret-key --armor <KEY_ID>` |
| `GPG_PASSPHRASE` | The GPG key passphrase |
| `CENTRAL_TOKEN_USER` | Central Portal user-token username |
| `CENTRAL_TOKEN_PASS` | Central Portal user-token password |

Set them under Settings → Secrets and variables → Actions.

## Steps to release

1. Set `<revision>` in the parent `pom.xml`. It is the single source of truth:
   both modules inherit it via `${revision}`. Check that the READMEs distinguish
   the stable line from the repository target and list the correct versions for
   each variant.
2. From the repository root, verify the proposed tag against the effective Maven
   project version with the release profile. For example, if `<revision>` is
   `2.0.0`, the first command should succeed and the second should fail. The
   script does not sign, publish, or need secrets.

   ```bash
   bash .github/workflows/check-release-tag.sh v2.0.0
   bash .github/workflows/check-release-tag.sh v2.0.1
   ```

3. Make sure the candidate commit passes the regular CI checks (JDK 17 and 25).
   From the root, `mvn -B -ntp test` runs both variants' tests without signing or
   publishing. Commit and push to `main`, then tag the verified commit and push
   the matching tag. For the example version:

   ```bash
   git tag v2.0.0
   git push origin v2.0.0
   ```

4. Check the run under Actions → **Publish to Maven Central**. Before declaring
   the release available, confirm that the GitHub Release exists for the correct
   tag and that the artifacts for the same version can be resolved from Maven Central.
