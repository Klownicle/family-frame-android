# Cache, synchronization and photo selection

## Assignment versus cache versus playback

The manager stores the authorized union of selected whole albums and individual photos for
each frame/source. Duplicates count once. That full library can be much larger than the device's
cache. Default cache target is **500** unique photos; manager range is 1–1,000. Individually
shared photos do not receive priority over albums: all eligible unique assets participate equally
in the seeded random selection. The byte budget/free-space guard can reduce the stored count.

A stable seed keeps the random candidate set across normal polls, restarts, reordered/no-op
assignments and ordinary display-setting changes. An actual album/direct-photo assignment
change rotates the seed and samples the new union again. Existing overlapping files are reused;
unselected files are pruned and new candidates download. The cache is not blindly erased and
all 500 redownloaded every poll. New library contents change eligible candidates as discovered.

Playback order is separate from the offline selection. In 0.7.0, connected playback selects
from the full assigned library, reuses a matching saved file, and downloads uncached selections.
Shuffle has a persisted no-repeat cycle across that online pool. Request failures use the
saved offline library, where ordinary shuffle avoids immediate repeats. Previous/Next and
On This Day weighting can intentionally revisit photos. See [online playback](online-playback.md)
for cursor, bounded prefetch, compatibility and storage details.

## On This Day

The stable main random cache remains intact. Matching month/day photos from the entire authorized
assigned library can download into a separate lower-priority buffer: default24, range0–100.
The buffer shares the byte budget and1GiB floor and cannot evict main files. Zero uses cached
matches only. Server matches rotate in five-minute windows;24 is a working set, not a search cap.

Offline playback mixes matching and other saved photos. Connected 0.7.0 uses the full online day/other pools. Target emphasis defaults to50% (range0–100), reduced
to10% per matching ready photo when the set is small. One match therefore gets about10%, not
every turn. These are random targets, not exact quotas. No ready matches means ordinary shuffle.
If every ready photo matches, that is the only available pool. Offline playback uses surviving
cache; it cannot discover new server matches until reconnect. Set timezone/date correctly.

## Budget, eviction and replacement

Default budget: 512 MiB, inclusive of a 12 MiB staging allowance. Configurable 64 MiB–16 GiB.
Downloads and eviction protect at least 1 GiB free on the data filesystem according to policy;
another app or OS process can consume space independently, so this is not an absolute guarantee
that all device writers preserve that floor. Images may total less than the requested count.
The graph distinguishes photos, staging, other data and free space. Cache-budget edits synchronize between device and manager; newer same-field server edits win offline conflicts.

Clear cache confirms a new cache generation and downloads anew without forgetting enrollment.
Cached Library's X removes the file/selection and records a cache-skip preference for that
source. It leaves other selected photos intact and chooses another candidate if the pool permits.
The replacement goes through the normal sync queue. Up to 1,000 skips are recorded; an actual
assignment change resets that preference. A missing replacement can mean no other eligible
photo, no connectivity, byte constraints or a pending request—check Sync & activity.

Hidden Images is different: the slideshow red X records a per-frame/source hide preference,
kept in a durable offline outbox and replayed when online. The local gallery previews/unhides it.
This does not alter another frame or delete an Immich photo. Source changes isolate these
preferences and old cache scopes so photos from a previous account do not leak into a new one.

## Offline and reconnect

Cached valid photos continue offline. The app listens for connectivity changes, coalesces work,
retries failed synchronization and checks for fresh content automatically when reachable.
Ordinary sync checks run on a roughly ten-second cadence with batched downloads; metadata
can be cached for 25 seconds, so end-to-end latency is not a hard real-time promise. A new
frame with an empty cache cannot show server photos while offline.

Settings/manifest writes use staged/atomic promotion; photo transfers verify content before
promotion. Generation checks and live-file leases stop old in-flight work overwriting a new
collection or deleting a file currently in use. Partial files are cleaned/retried. Logs report
bounded transient state and never grow permanently. Unsharing on the server reaches an offline
device only when it reconnects; there is no immediate remote erasure of an offline cache.




## Automatic secondary cache0.14.0

Verified online previews persist bounded source/date/caption/face metadata. Both tiers participate offline, with secondary files decoded directly under leases. Primary selection stays stable. The gallery is primary-only and Clear cache clears both tiers. Full storage retains existing copies while uncached online selections stream. Older metadata-free copies upgrade through bounded live revalidation. See [migration, settings and cleanup](secondary-cache-and-libraries.md).


## Failed-photo handling0.14.1

A single unusable preview no longer keeps an otherwise filled primary selection at499/500 indefinitely: request a replacement and keep the verified files. Online playback skips failed candidates. See [handling and safeguards](failed-photo-handling.md).
