package vn.cty.chamcong.domain.services;

import vn.cty.chamcong.domain.calc.CalcConfig;

/** Nạp tham số engine tính công từ bảng {@code sys.config}. */
public interface CalcConfigService {

  CalcConfig get();

  /** Xoá cache để cấu hình mới có hiệu lực ngay. */
  void invalidate();
}
