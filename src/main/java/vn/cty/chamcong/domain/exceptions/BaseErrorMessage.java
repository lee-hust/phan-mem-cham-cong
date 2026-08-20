package vn.cty.chamcong.domain.exceptions;

/**
 * Hợp đồng chung cho mọi danh mục mã lỗi.
 *
 * <p>Sao chép hợp đồng của {@code com.ommanisoft.common.exceptions.BaseErrorMessage} trong
 * demo-service. Khai báo lại tại chỗ vì thư viện gốc nằm trên GitLab riêng, dự án này không
 * có quyền truy cập.
 */
public interface BaseErrorMessage {

  String val();
}
