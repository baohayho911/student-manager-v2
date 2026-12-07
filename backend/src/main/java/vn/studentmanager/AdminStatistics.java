package vn.studentmanager;

import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/statistics")
class AdminStatistics {
  private static final String STUDENT_SCOPE = """
       FROM students s
       JOIN classes c ON c.id=s.class_id
       JOIN majors m ON m.id=c.major_id
       JOIN departments d ON d.id=m.department_id
      """;
  private final Db db;

  AdminStatistics(Db db) {
    this.db = db;
  }

  record Filters(Long departmentId, Long majorId, Long classId, Long semesterId,
                 Long subjectId, Long sectionId, Long teacherId, String groupBy) {}

  @GetMapping("/{report}")
  @Transactional(readOnly = true)
  public Object read(@PathVariable String report, @ModelAttribute Filters filters) {
    var scope = new Scope();
    scope.add("d.id", filters.departmentId());
    scope.add("m.id", filters.majorId());
    scope.add("c.id", filters.classId());
    return switch (report) {
      case "students" -> students(scope, filters.groupBy());
      case "grades" -> grades(scope, filters);
      case "gpa" -> gpa(scope, filters.semesterId());
      case "support" -> support(scope, filters.semesterId());
      default -> throw new Problem(404, "Không tìm thấy báo cáo.");
    };
  }

  private Object students(Scope scope, String groupBy) {
    String group = switch (groupBy == null ? "department" : groupBy) {
      case "department" -> "d";
      case "major" -> "m";
      case "class" -> "c";
      default -> throw new Problem(400, "Cách nhóm sinh viên không hợp lệ.");
    };
    return Map.of(
        "statuses", db.list("SELECT s.status,COUNT(*) AS qty" + STUDENT_SCOPE
            + scope.where + " GROUP BY s.status", scope.args.toArray()),
        "groups", db.list("SELECT " + group + ".code," + group + ".name,COUNT(*) AS qty"
            + STUDENT_SCOPE + scope.where + " GROUP BY " + group + ".code," + group
            + ".name ORDER BY " + group + ".code", scope.args.toArray()));
  }

  private Object grades(Scope scope, Filters filters) {
    scope.add("sc.semester_id", filters.semesterId());
    scope.add("sc.subject_id", filters.subjectId());
    scope.add("sc.id", filters.sectionId());
    scope.add("sc.teacher_id", filters.teacherId());
    return db.list("""
        SELECT g.letter,SUM(CASE WHEN g.points>0 THEN 1 ELSE 0 END) AS passed,COUNT(*) AS qty
        """ + STUDENT_SCOPE + """
        JOIN enrollments e ON e.student_id=s.id
        JOIN sections sc ON sc.id=e.section_id
        JOIN scores g ON g.enrollment_id=e.id
        """ + scope.where + " AND e.status='ACTIVE' AND sc.grade_locked=TRUE GROUP BY g.letter",
        scope.args.toArray());
  }

  private Object gpa(Scope scope, Long semesterId) {
    var args = new ArrayList<Object>();
    if (semesterId != null) args.add(semesterId);
    args.addAll(scope.args);
    return db.list("""
        SELECT CASE WHEN a.gpa IS NULL THEN 0 WHEN a.gpa<1 THEN 1
          WHEN a.gpa<2 THEN 2 WHEN a.gpa<3 THEN 3 WHEN a.gpa<3.6 THEN 4 ELSE 5 END AS band,
          COUNT(*) AS qty
        """ + STUDENT_SCOPE
        + " LEFT JOIN (" + TranscriptSearch.aggregateSql(semesterId != null) + ") a ON a.student_id=s.id"
        + scope.where + " GROUP BY band ORDER BY band", args.toArray());
  }

  private Object support(Scope scope, Long semesterId) {
    var warnings = new Scope(scope);
    warnings.add("w.semester_id", semesterId);
    var conduct = new Scope(scope);
    conduct.add("r.semester_id", semesterId);
    return Map.of(
        "warnings", db.list("""
            SELECT s.id AS student_id,s.code,s.full_name,c.name AS class_name,
              t.id AS semester_id,t.name AS semester_name,COUNT(*) AS qty
            """ + STUDENT_SCOPE + """
            JOIN academic_warnings w ON w.student_id=s.id
            JOIN semesters t ON t.id=w.semester_id
            """ + warnings.where + """
             GROUP BY s.id,s.code,s.full_name,c.name,t.id,t.name,t.starts_on
             ORDER BY t.starts_on DESC,t.id DESC,s.code
            """, warnings.args.toArray()),
        "conduct", db.list("""
            SELECT CASE WHEN r.score<50 THEN 1 WHEN r.score<65 THEN 2
              WHEN r.score<80 THEN 3 WHEN r.score<90 THEN 4 ELSE 5 END AS band,
              COUNT(*) AS qty,SUM(r.score) AS score_sum
            """ + STUDENT_SCOPE + " JOIN conduct_results r ON r.student_id=s.id"
            + conduct.where + " AND r.confirmed=TRUE GROUP BY band ORDER BY band",
            conduct.args.toArray()));
  }

  private static class Scope {
    private final StringBuilder where;
    private final List<Object> args;

    Scope() {
      where = new StringBuilder(" WHERE 1=1");
      args = new ArrayList<>();
    }

    Scope(Scope source) {
      where = new StringBuilder(source.where);
      args = new ArrayList<>(source.args);
    }

    void add(String column, Long id) {
      if (id == null) return;
      Problem.require(id > 0, "Mã bộ lọc không hợp lệ.");
      where.append(" AND ").append(column).append("=?");
      args.add(id);
    }
  }
}
