package vn.studentmanager;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class StudentSupport {
  private final Db db;
  private final Academic academic;
  private final Audit audit;

  StudentSupport(Db db, Academic academic, Audit audit) {
    this.db = db;
    this.academic = academic;
    this.audit = audit;
  }

  List<Map<String, Object>> terms() {
    return db.list("SELECT id,code,name FROM semesters ORDER BY starts_on DESC");
  }

  List<Map<String, Object>> classes(LoginUser user) {
    return db.list(
        "SELECT c.id,c.code,c.name,m.name AS major_name,"
            + "(SELECT COUNT(*) FROM students s WHERE s.class_id=c.id) AS student_count"
            + " FROM classes c JOIN majors m ON m.id=c.major_id JOIN advisors a ON a.id=c.advisor_id"
            + " WHERE a.user_id=? ORDER BY c.code", user.id());
  }

  private void ownedClass(LoginUser user, long classId) {
    var row = db.one("SELECT advisor_id FROM classes WHERE id=? FOR UPDATE", classId);
    if (row.get("advisor_id") == null || Db.id(row.get("advisor_id")) != academic.profile(user, "advisors"))
      throw new Problem(403, "Bạn không phụ trách lớp hành chính này.");
  }

  private void ownedStudent(LoginUser user, long studentId) {
    var row = db.one("SELECT class_id FROM students WHERE id=? FOR UPDATE", studentId);
    ownedClass(user, Db.id(row.get("class_id")));
  }

  @Transactional
  public Map<String, Object> classTerm(LoginUser user, long classId, long semesterId) {
    ownedClass(user, classId);
    return Map.of(
        "students", db.list(
            "SELECT s.id,s.code,s.full_name,s.email,s.status,g.gpa,r.score,r.comment_text,r.confirmed"
                + ",(SELECT COUNT(*) FROM academic_warnings w WHERE w.student_id=s.id AND w.semester_id=?) AS warning_count"
                + " FROM students s LEFT JOIN conduct_results r ON r.student_id=s.id AND r.semester_id=?"
                + " LEFT JOIN (" + termGpaSql() + ") g ON g.student_id=s.id"
                + " WHERE s.class_id=? ORDER BY s.code",
            semesterId, semesterId, semesterId, classId),
        "plans", plans("s.class_id", classId, semesterId),
        "warnings", warnings("s.class_id", classId, semesterId));
  }

  private String termGpaSql() {
    return "SELECT e.student_id,ROUND(SUM(g.points*m.credits)/SUM(m.credits),2) AS gpa"
        + " FROM enrollments e JOIN sections c ON c.id=e.section_id JOIN subjects m ON m.id=c.subject_id"
        + " JOIN scores g ON g.enrollment_id=e.id WHERE c.semester_id=?"
        + " AND c.grade_locked=TRUE AND e.status='ACTIVE' GROUP BY e.student_id";
  }

  private List<Map<String, Object>> plans(String field, long id, long semesterId) {
    return db.list(
        "SELECT p.*,s.code,s.full_name FROM study_plans p JOIN students s ON s.id=p.student_id"
            + " WHERE " + field + "=? AND p.semester_id=? ORDER BY p.submitted_at DESC", id, semesterId);
  }

  @Transactional
  public List<Map<String, Object>> planSections(LoginUser user, long planId) {
    long student = Db.id(db.one("SELECT student_id FROM study_plans WHERE id=?", planId).get("student_id"));
    if (user.role().equals("ADVISOR")) ownedStudent(user, student);
    else if (student != academic.profile(user, "students"))
      throw new Problem(403, "Bạn không có quyền xem kế hoạch này.");
    return db.list(
        "SELECT c.code,m.name AS subject_name,m.credits FROM study_plan_sections p"
            + " JOIN sections c ON c.id=p.section_id JOIN subjects m ON m.id=c.subject_id"
            + " WHERE p.plan_id=? ORDER BY c.code", planId);
  }

  private List<Map<String, Object>> warnings(String field, long id, long semesterId) {
    return db.list(
        "SELECT w.*,s.code,s.full_name FROM academic_warnings w JOIN students s ON s.id=w.student_id"
            + " WHERE " + field + "=? AND w.semester_id=? ORDER BY w.id DESC", id, semesterId);
  }

  Map<String, Object> studentTerm(LoginUser user, long semesterId) {
    long id = academic.profile(user, "students");
    return Map.of(
        "plans", plans("p.student_id", id, semesterId),
        "warnings", warnings("w.student_id", id, semesterId),
        "sections", enrolledSections(id, semesterId),
        "conduct", db.list(
            "SELECT score,comment_text,updated_at FROM conduct_results"
                + " WHERE student_id=? AND semester_id=? AND confirmed=TRUE", id, semesterId));
  }

  private List<Map<String, Object>> enrolledSections(long id, long semesterId) {
    return db.list(
        "SELECT c.id,c.code,m.name AS subject_name,m.credits FROM enrollments e"
            + " JOIN sections c ON c.id=e.section_id JOIN subjects m ON m.id=c.subject_id"
            + " WHERE e.student_id=? AND c.semester_id=? AND e.status='ACTIVE' ORDER BY c.code",
        id, semesterId);
  }

  @Transactional
  public void submit(LoginUser user, long semesterId, Map<String, Object> body) {
    long student = academic.profile(user, "students");
    var profile = db.one("SELECT class_id,status FROM students WHERE id=? FOR UPDATE", student);
    Problem.require("STUDYING".equals(profile.get("status")), "Chỉ sinh viên đang học được gửi kế hoạch.");
    var cls = db.one("SELECT advisor_id FROM classes WHERE id=? FOR UPDATE", profile.get("class_id"));
    Problem.require(cls.get("advisor_id") != null, "Lớp chưa được phân công cố vấn.");
    var sections = enrolledSections(student, semesterId);
    Problem.require(!sections.isEmpty(), "Cần đăng ký học phần trong học kỳ này trước khi gửi.");
    String note = Input.text(body, "note", 500, false);
    var prior = plans("p.student_id", student, semesterId);
    long planId;
    if (prior.isEmpty()) {
      planId = db.insert(
          "INSERT INTO study_plans(student_id,semester_id,status,student_note) VALUES(?,?,'PENDING',?)",
          student, semesterId, note);
    } else {
      var plan = prior.get(0);
      Problem.require("REJECTED".equals(plan.get("status")), "Bạn đã gửi kế hoạch cho học kỳ này.");
      planId = Db.id(plan.get("id"));
      db.exec("UPDATE study_plans SET status='PENDING',student_note=?,advisor_note=NULL,"
          + " reviewed_at=NULL,submitted_at=CURRENT_TIMESTAMP WHERE id=?", note, planId);
      db.exec("DELETE FROM study_plan_sections WHERE plan_id=?", planId);
    }
    for (var section : sections)
      db.exec("INSERT INTO study_plan_sections(plan_id,section_id) VALUES(?,?)", planId, section.get("id"));
    audit.log("SUBMIT_STUDY_PLAN", "Kế hoạch #" + planId);
  }

  @Transactional
  public void review(LoginUser user, long planId, Map<String, Object> body) {
    long student = Db.id(db.one("SELECT student_id FROM study_plans WHERE id=?", planId).get("student_id"));
    ownedStudent(user, student);
    String decision = Input.option(body, "status", "APPROVED", "REJECTED");
    String note = Input.text(body, "note", 500, decision.equals("REJECTED"));
    int changed = db.exec("UPDATE study_plans SET status=?,advisor_note=?,reviewed_at=CURRENT_TIMESTAMP"
        + " WHERE id=? AND status='PENDING'", decision, note, planId);
    Problem.require(changed == 1, "Chỉ duyệt được kế hoạch đang chờ.");
    audit.log("REVIEW_STUDY_PLAN", "Kế hoạch #" + planId + ": " + decision);
  }

  @Transactional
  public void warn(LoginUser user, long student, long semester, Map<String, Object> body) {
    ownedStudent(user, student);
    long hundredths = Input.number(body, "threshold", 1, 400);
    BigDecimal threshold = BigDecimal.valueOf(hundredths, 2);
    var rows = db.list(termGpaSql() + " HAVING e.student_id=?", semester, student);
    Problem.require(!rows.isEmpty(), "Sinh viên chưa có GPA đã công bố trong học kỳ này.");
    BigDecimal gpa = new BigDecimal(rows.get(0).get("gpa").toString());
    Problem.require(gpa.compareTo(threshold) < 0, "GPA phải thấp hơn ngưỡng cảnh báo.");
    String message = Input.text(body, "message", 500, true);
    db.exec("INSERT INTO academic_warnings(student_id,semester_id,gpa,threshold,message) VALUES(?,?,?,?,?)",
        student, semester, gpa, threshold, message);
    audit.log("SEND_ACADEMIC_WARNING", "Sinh viên #" + student + ", học kỳ #" + semester);
  }

  @Transactional
  public void conduct(LoginUser user, long student, long semester, Map<String, Object> body) {
    ownedStudent(user, student);
    db.one("SELECT id FROM semesters WHERE id=?", semester);
    long score = Input.number(body, "score", 0, 100);
    String note = Input.text(body, "note", 500, false);
    boolean confirmed = Input.option(body, "status", "DRAFT", "CONFIRMED").equals("CONFIRMED");
    if (db.count("SELECT COUNT(*) FROM conduct_results WHERE student_id=? AND semester_id=?", student, semester) == 0)
      db.exec("INSERT INTO conduct_results(student_id,semester_id,score,comment_text,confirmed) VALUES(?,?,?,?,?)",
          student, semester, score, note, confirmed);
    else
      db.exec("UPDATE conduct_results SET score=?,comment_text=?,confirmed=?,"
          + " updated_at=CURRENT_TIMESTAMP WHERE student_id=? AND semester_id=?",
          score, note, confirmed, student, semester);
    audit.log(confirmed ? "CONFIRM_CONDUCT" : "SAVE_CONDUCT_DRAFT",
        "Sinh viên #" + student + ", học kỳ #" + semester);
  }
}
