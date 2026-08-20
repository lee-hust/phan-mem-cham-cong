package vn.cty.chamcong.app.response;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Kiểu trả về thống nhất cho mọi endpoint phân trang, theo đúng hình dạng JSON của demo-service:
 * {@code { "data": [...], "metaData": { "page", "size", "totalPage", "total" } }}.
 *
 * <p>Khác demo-service một điểm: bản gốc dùng {@code ModelMapper} để tự ánh xạ entity sang
 * response theo tên trường. Ở đây phải truyền hàm ánh xạ tường minh — ánh xạ ngầm quá rủi ro
 * với các entity có quan hệ lazy và với số liệu lương.
 *
 * @param <T> kiểu phần tử nguồn (thường là entity)
 * @param <S> kiểu phần tử trả ra (thường là {@code *Response})
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ResponsePage<T, S> {

  private List<S> data;
  private MetaData metaData;

  /** Trang đã ở đúng kiểu trả ra, không cần ánh xạ. */
  public ResponsePage(Page<S> page) {
    this.data = page.getContent();
    this.metaData = new MetaData(page);
  }

  /** Ánh xạ từng phần tử của trang nguồn sang kiểu trả ra. */
  public ResponsePage(Page<T> page, Function<T, S> mapper) {
    List<S> list = new ArrayList<>(page.getNumberOfElements());
    page.getContent().forEach(item -> list.add(mapper.apply(item)));
    this.data = list;
    this.metaData = new MetaData(page);
  }

  /** Dựng từ danh sách rời cùng tổng số bản ghi, dùng cho truy vấn native tự phân trang. */
  public ResponsePage(Pageable pageable, Long total, List<T> source, Function<T, S> mapper) {
    List<S> list = new ArrayList<>(source.size());
    source.forEach(item -> list.add(mapper.apply(item)));
    this.data = list;
    this.metaData = new MetaData(total, pageable);
  }

  @Data
  @NoArgsConstructor
  @AllArgsConstructor
  public static class MetaData {

    private int page;
    private int size;
    private int totalPage;
    private Long total;

    public <E> MetaData(Page<E> page) {
      this.size = page.getSize();
      this.page = page.getNumber();
      this.total = page.getTotalElements();
      this.totalPage = page.getTotalPages();
    }

    public MetaData(Long total, Pageable pageable) {
      this.size = pageable.getPageSize();
      this.page = pageable.getPageNumber();
      this.total = total;
      this.totalPage = (int) Math.ceil((double) total / pageable.getPageSize());
    }
  }
}
