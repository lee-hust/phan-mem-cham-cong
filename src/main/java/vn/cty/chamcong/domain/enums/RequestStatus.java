package vn.cty.chamcong.domain.enums;

/** Vòng đời của một đơn từ. Xem sơ đồ trạng thái ở docs/02-workflows.md mục 3. */
public enum RequestStatus {
    DRAFT,
    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED,
    RECALLED
}
