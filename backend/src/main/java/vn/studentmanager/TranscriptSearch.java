package vn.studentmanager;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
class TranscriptSearch {
  private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
  private final Db db;

  TranscriptSearch(Db db) {
    this.db = db;
  }

  record Criteria(
      String q, Long classId, Long semesterId, String comparison, BigDecimal gpa,
      BigDecimal gpaTo, String sort, Integer page, Integer size) {}

  Map<String, Object> find(Criteria criteria) {
    String query = normalize(criteria.q() == null ? "" : criteria.q().trim());
    Problem.require(query.length() <= 150, "Từ khóa tìm kiếm tối đa 150 ký tự.");
    String comparison = criteria.comparison() == null ? "" : criteria.comparison();
    Problem.require(Set.of("", "gt", "gte", "lt", "between").contains(comparison),
        "Điều kiện GPA không hợp lệ.");
    if (!comparison.isEmpty()) {
      validateGpa(criteria.gpa());
      if (comparison.equals("between")) {
        validateGpa(criteria.gpaTo());
        Problem.require(criteria.gpa().compareTo(criteria.gpaTo()) <= 0,
            "GPA thấp nhất phải nhỏ hơn hoặc bằng GPA cao nhất.");
      }
    }
    int page = criteria.page() == null ? 1 : criteria.page();
    int size = criteria.size() == null ? 10 : criteria.size();
    Problem.require(page >= 1 && Set.of(10, 20, 50).contains(size), "Phân trang không hợp lệ.");

    var args = new ArrayList<Object>();
    boolean byTerm = criteria.semesterId() != null;
    if (byTerm) args.add(criteria.semesterId());
    if (criteria.classId() != null) args.add(criteria.classId());
    var rows = db.list(
        "SELECT s.id,s.code,s.full_name,c.name AS class_name,a.gpa,COALESCE(a.earned_credits,0)"
            + " AS earned_credits FROM students s LEFT JOIN classes c ON c.id=s.class_id"
            + " LEFT JOIN (" + aggregateSql(byTerm) + ") a ON a.student_id=s.id"
            + (criteria.classId() == null ? "" : " WHERE s.class_id=?"),
        args.toArray());
    Comparator<Map<String, Object>> byCode = Comparator
        .comparing((Map<String, Object> row) -> normalize((String) row.get("code")))
        .thenComparingLong(row -> Db.id(row.get("id")));
    Comparator<Map<String, Object>> order = switch (criteria.sort() == null ? "code" : criteria.sort()) {
      case "code" -> Comparator.<Map<String, Object>, Boolean>comparing(
          row -> !normalize((String) row.get("code")).equals(query)).thenComparing(byCode);
      case "gpa-asc" -> Comparator.comparing(TranscriptSearch::gpa,
          Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(byCode);
      case "gpa-desc" -> Comparator.comparing(TranscriptSearch::gpa,
          Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(byCode);
      default -> throw new Problem(400, "Cách sắp xếp không hợp lệ.");
    };

    var matches = rows.stream()
        .filter(row -> query.isEmpty() || normalize((String) row.get("code")).contains(query)
            || normalize((String) row.get("full_name")).contains(query))
        .filter(row -> matchesGpa(gpa(row), comparison, criteria))
        .sorted(order)
        .toList();
    int total = matches.size();
    int pages = Math.max(1, (int) Math.ceil((double) total / size));
    int current = Math.min(page, pages);
    int start = (current - 1) * size;
    return Map.of("rows", matches.subList(start, Math.min(total, start + size)),
        "total", total, "page", current, "pages", pages);
  }

  private static String aggregateSql(boolean byTerm) {
    String eligible = "SELECT e.student_id,m.credits,g.points"
        + (byTerm ? "" : ", ROW_NUMBER() OVER (PARTITION BY e.student_id,c.subject_id"
            + " ORDER BY g.total DESC,t.starts_on DESC,e.id DESC) AS attempt_rank")
        + " FROM enrollments e JOIN sections c ON c.id=e.section_id"
        + " JOIN semesters t ON t.id=c.semester_id JOIN subjects m ON m.id=c.subject_id"
        + " JOIN scores g ON g.enrollment_id=e.id"
        + " WHERE e.status='ACTIVE' AND c.grade_locked=TRUE"
        + (byTerm ? " AND c.semester_id=?" : "");
    // Same published attempts, credit weights, and rounding as Academic.transcript.
    return "SELECT student_id,ROUND(CAST(SUM(points*credits) AS DECIMAL(24,8)) / "
        + "NULLIF(SUM(credits),0),2) AS gpa,SUM(CASE WHEN points>0 THEN credits ELSE 0 END)"
        + " AS earned_credits FROM (" + eligible + ") attempts"
        + (byTerm ? "" : " WHERE attempt_rank=1") + " GROUP BY student_id";
  }

  private static boolean matchesGpa(BigDecimal value, String comparison, Criteria criteria) {
    if (comparison.isEmpty()) return true;
    if (value == null) return false;
    int compared = value.compareTo(criteria.gpa());
    return switch (comparison) {
      case "gt" -> compared > 0;
      case "gte" -> compared >= 0;
      case "lt" -> compared < 0;
      case "between" -> compared >= 0 && value.compareTo(criteria.gpaTo()) <= 0;
      default -> false;
    };
  }

  private static void validateGpa(BigDecimal value) {
    Problem.require(value != null && value.signum() >= 0 && value.compareTo(BigDecimal.valueOf(4)) <= 0
        && value.stripTrailingZeros().scale() <= 2, "GPA phải từ 0 đến 4 và có tối đa 2 chữ số thập phân.");
  }

  private static BigDecimal gpa(Map<String, Object> row) {
    Object value = row.get("gpa");
    return value == null ? null : new BigDecimal(value.toString());
  }

  private static String normalize(String value) {
    return DIACRITICS.matcher(Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD))
        .replaceAll("").replace('đ', 'd');
  }
}
