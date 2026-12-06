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

Playback order is a separate setting. Shuffle draws from playable photos without immediate
repeats; repeats may happen before every image has appeared. Chronological orders the selected
photos by their date. Assigning new photos becomes visible after metadata refresh/sync/download,
not an instantaneous push guarantee.

## On This Day

The server searches the **entire authorized assigned library**, before the cache limit, for the
current month/day in the frame's configured timezone, across any year. If matches exist, only
those matching candidates are selected up to the normal cap. If none exist, it falls back to
the any-day random sample. Offline playback keeps the last usable manifest; it cannot discover
a changed day's server set until connectivity returns. Set timezone/date correctly.

## Budget, eviction and replacement

Default budget: 512 MiB, inclusive of a 12 MiB staging allowance. Configurable 64 MiB–16 GiB.
Downloads and eviction protect at least 1 GiB free on the data filesystem according to policy;
another app or OS process can consume space independently, so this is not an absolute guarantee
that all device writers preserve that floor. Images may total less than the requested count.
The graph distinguishes photos, staging, other data and free space. A changed server cache
setting can replace a local override; the app displays effective values.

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
