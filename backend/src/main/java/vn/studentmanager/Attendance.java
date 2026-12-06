package vn.studentmanager;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Attendance {
  private final Db db;
  private final Academic academic;
  private final Audit audit;

  Attendance(Db db, Academic academic, Audit audit) {
    this.db = db;
    this.academic = academic;
    this.audit = audit;
  }

  @Transactional
  public List<Map<String, Object>> sessions(LoginUser user, long sectionId) {
    academic.teaching(user, academic.section(sectionId, true));
    return db.list(
        "SELECT a.id,a.session_date,a.slot,COUNT(e.enrollment_id) AS student_count,"
            + " SUM(CASE WHEN e.status='PRESENT' THEN 1 ELSE 0 END) AS present_count,"
            + " SUM(CASE WHEN e.status='UNMARKED' THEN 1 ELSE 0 END) AS unmarked_count"
            + " FROM attendance_sessions a LEFT JOIN attendance_entries e ON e.session_id=a.id"
            + " WHERE a.section_id=? GROUP BY a.id,a.session_date,a.slot ORDER BY a.session_date DESC,a.slot",
        sectionId);
  }

  @Transactional
  public long create(LoginUser user, long sectionId, Map<String, Object> body) {
    var section = academic.section(sectionId, true);
    academic.teaching(user, section);
    String date = Input.date(body, "session_date", true);
    var term = db.one("SELECT starts_on,ends_on FROM semesters WHERE id=?", section.get("semester_id"));
    Problem.require(date.compareTo(term.get("starts_on").toString()) >= 0
        && date.compareTo(term.get("ends_on").toString()) <= 0, "Ngày học phải nằm trong học kỳ.");
    long slot = Input.number(body, "slot", 1, 20);
    long id = db.insert("INSERT INTO attendance_sessions(section_id,session_date,slot) VALUES(?,?,?)",
        sectionId, date, slot);
    int count = db.exec("INSERT INTO attendance_entries(session_id,enrollment_id,status)"
        + " SELECT ?,id,'UNMARKED' FROM enrollments WHERE section_id=? AND status='ACTIVE'",
        id, sectionId);
    Problem.require(count > 0, "Lớp chưa có sinh viên đăng ký.");
    audit.log("CREATE_ATTENDANCE_SESSION", "Buổi học #" + id);
    return id;
  }

  private void checkSession(LoginUser user, long id) {
    var session = db.one("SELECT section_id FROM attendance_sessions WHERE id=?", id);
    academic.teaching(user, academic.section(Db.id(session.get("section_id")), true));
  }

  @Transactional
  public List<Map<String, Object>> entries(LoginUser user, long id) {
    checkSession(user, id);
    return db.list("SELECT a.enrollment_id,a.status,s.code,s.full_name"
        + " FROM attendance_entries a JOIN enrollments e ON e.id=a.enrollment_id"
        + " JOIN students s ON s.id=e.student_id WHERE a.session_id=? ORDER BY s.code", id);
  }

  @Transactional
  public void save(LoginUser user, long id, List<Entry> entries) {
    checkSession(user, id);
    long count = db.count("SELECT COUNT(*) FROM attendance_entries WHERE session_id=?", id);
    Problem.require(entries.size() == count, "Danh sách điểm danh chưa đầy đủ.");
    var seen = new HashSet<Long>();
    for (Entry entry : entries) {
      Problem.require(entry != null && seen.add(entry.enrollment_id()), "Dòng điểm danh bị trùng hoặc không hợp lệ.");
      String status = entry.status();
      Problem.require(status != null && Set.of("PRESENT", "ABSENT", "EXCUSED").contains(status),
          "Chọn trạng thái cho từng sinh viên.");
      int changed = db.exec("UPDATE attendance_entries SET status=? WHERE session_id=? AND enrollment_id=?",
          status, id, entry.enrollment_id());
      Problem.require(changed == 1, "Sinh viên không có trong danh sách của buổi học.");
    }
    audit.log("SAVE_ATTENDANCE", "Buổi học #" + id);
  }

  record Entry(long enrollment_id, String status) {}
}
