# Measurement contract

Status: pre-data contract for the mobile gaze measurement programme.

## Coordinate systems

Every gaze sample must identify its coordinate frame. At minimum distinguish camera/image coordinates, normalized screen coordinates, physical screen coordinates when device geometry is known, and target coordinates used for calibration/evaluation.

Never mix portrait/landscape or front-camera mirror conventions implicitly.

## Required provenance

Every reportable run must identify:

- pseudonymous participant code;
- random run/session ID;
- engineering device profile ID;
- Android/API version;
- app version and Git commit;
- estimator/model version;
- calibration algorithm/configuration version;
- screen dimensions and orientation;
- protocol and target-set versions;
- timestamps and monotonic timing domain.

Do not derive participant identifiers from IMEI, serial number, Android ID, advertising ID or MAC address.

## Sample fields

A derived gaze sample should be able to represent monotonic timestamp, estimated x/y, estimator quality/confidence if semantically defined, face/eye validity flags, head-pose estimates if used, calibration validity and an explicit status/reason code.

A missing or invalid gaze estimate is a first-class outcome, not a coordinate such as (0,0).

## Calibration record

Record calibration ID/version, target coordinates and order, accepted/rejected samples with reason, fitted calibration parameters or durable hash/reference, diagnostics, start/end time and software/model/config hashes.

Calibration targets and final evaluation targets must remain separable.

## Evaluation outputs

At minimum plan for:

- pointwise target error;
- participant/run median error;
- 90th/95th percentile error;
- precision/dispersion during nominal fixation;
- valid-sample fraction;
- calibration failure rate;
- tracking-loss rate;
- condition-specific failure/error distributions.

Metric definitions and units must be frozen before participant outcome analysis.

## Engineering camera diagnostics

The engineering report is separate from research samples. Schema 2 retains the schema 1 timing fields and adds rejected geometry/image counts and terminal stream state. Cadence uses accepted frames only: (accepted count minus one) divided by the first-to-last span in seconds. Span and cadence are null for fewer than two accepted frames.

Each start creates a fresh stream with an app Git SHA, app version and versioned engineering device profile (v1, API level, manufacturer and model). These values stay in memory with the stream. CameraX image timestamps use a camera-specific monotonic nanosecond domain; do not align them to other clocks without qualification. Accept strictly increasing timestamps within each stream. Record the analysis buffer width and height and the clockwise rotation to target orientation. The analysis buffer is not the mirrored front-camera preview.

Accept readable YUV_420_888 buffers with three nonempty planes. Reject malformed metadata or unreadable buffers explicitly. Clear current metadata when a frame is rejected or the stream ends. A valid next frame recovers from a frame rejection. Optical occlusion and eye visibility are not assessed by this adapter and remain responsibilities of the estimator. CameraX keeps only the latest image when analysis falls behind; the number of frames discarded upstream is not observable here. Delivered cadence is neither sensor latency nor an estimate of dropped frames.

The analyzer releases each ImageProxy in a finally block, including inactive callbacks and image-read failures. It does not read a proxy after the stream ends. An inaccessible image or plane reported by CameraX as an illegal state counts as an invalid image; the next valid frame can recover the stream. The export contains no individual timestamps, pictures, landmarks, identifiers or gaze coordinates.

## Privacy

Default research behavior:

- process camera frames on device;
- do not persist raw video or face crops;
- do not upload room imagery;
- export only scientifically necessary derived measurements and provenance.

Any retained imagery requires a separate explicit scientific justification, governance decision and participant-facing disclosure.
