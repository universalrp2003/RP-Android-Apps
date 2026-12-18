# Voice Engine 0.7 incident

Run 50095224198 failed with HTTP 500 during creation. Inspection found draft 486637246, zero assets, no public release, original tag at 80bef1726ff3962c2322cdb16a51d5df5469ca4d. Owner requested repair after approving publication. Artifact 17128814369 remains available.

Do not rerun the publisher. The one-time recovery checks the original artifact, signature, source, tag, notes and empty draft before the first upload. It never creates or moves a tag, replaces an asset or rebuilds the app. Run verification first. Stop on any failed write; inspect the draft instead of retrying.
