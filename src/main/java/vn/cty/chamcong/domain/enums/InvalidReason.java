package vn.cty.chamcong.domain.enums;

/** Lý do một punch bị loại khỏi phép tính công. Xem CLAUDE.md mục 2.2. */
public enum InvalidReason {
    UNKNOWN_ENROLL,
    FUTURE_TIME,
    TOO_OLD,
    NOT_EMPLOYED,
    MOCK_LOCATION,
    LOW_ACCURACY,
    OUT_OF_GEOFENCE,
    MISSING_PHOTO,
    FACE_MISMATCH,
    DUPLICATE_WITHIN_WINDOW
}
