# Failed-photo handling

Android **0.14.1/build45** works with the existing manager **0.14.0**. No manager deployment or Immich changes are required.

## Primary offline selection

An isolated unusable preview no longer pins an otherwise filled selection at499 of500 indefinitely. The app requests a replacement through the existing authenticated cache-replacement API, refreshes its manifest and downloads the new candidate. Verified cached files remain in place and are reused. Sync & activity records **Failed photo skipped; replacement requested**.

Recovery covers missing/gone/oversized/unsupported previews (HTTP404/410/413/415/422/502) and explicit image format, size or safe-decode rejection. It only replaces primary candidates when at least one photo is ready and no more than three selected photos are missing. Temporary date buffers and still-playable old revisions do not trigger primary replacement. Automatic replacement requests are limited to three in a rolling15-minute window per running app instance, so a wider upstream incident cannot churn the entire selection.

Connection/time-out, login, revision-conflict, rate-limit, generic server outage and storage failures keep their existing retry behavior. Successful files are never removed to address a failed response. Collection/generation/session fences prevent stale replacement work from changing a newly connected cache. Failed replacement requests preserve the selection for connection recovery.

This uses the same server-side skip list as Cached Library replacement: the failed candidate is omitted from this frame's current selection/playback until sharing changes reset that list. It does not delete, alter or hide the Immich original or affect another frame. The requested500 remains an upper target subject to eligible photos and normal storage limits.

## Online playback

A photo-specific failed preview advances and persists the online cursor, then tries another candidate. A pass considers at most four candidates and checks a15-second budget between attempts; an in-flight request retains its own existing timeout. A run of bad previews cannot hold a worker in an unbounded loop. Existing cached playback remains available if no online candidate succeeds. Network and authentication failures do not advance the cursor.

## Validation

All native policy and production-store host suites pass, including25 replacement/outage/auth/storage/rate assertions,8 store/replacement/reuse/session-fence assertions and24 online-first lifecycle assertions covering skipped previews, restart cursor persistence, bounded failed batches and auth rejection. Host image adapters are synthetic. The0.14.1 APK verifies with the original signer. Physical acceptance follows owner approval and installation; no APK was approved or installed by the agent.
