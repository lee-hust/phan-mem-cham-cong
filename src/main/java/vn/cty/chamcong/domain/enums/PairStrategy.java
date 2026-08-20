package vn.cty.chamcong.domain.enums;

/** Chiến lược ghép cặp punch vào - ra. Xem CLAUDE.md mục 3.1. */
public enum PairStrategy {
    /** Punch sớm nhất là vào, muộn nhất là ra. Phù hợp văn phòng. */
    FIRST_LAST,
    /** Ghép lần lượt 1-2, 3-4... rồi cộng dồn. Phù hợp nhà máy ra vào nhiều lần. */
    PAIRWISE
}
