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
        "SELECT a.id,a.session_date,a.slot,a.period_count,COUNT(e.enrollment_id) AS student_count,"
            + " SUM(CASE WHEN e.status='PRESENT' THEN 1 ELSE 0 END) AS present_count,"
            + " SUM(CASE WHEN e.status='UNMARKED' THEN 1 ELSE 0 END) AS unmarked_count"
            + " FROM attendance_sessions a LEFT JOIN attendance_entries e ON e.session_id=a.id"
            + " WHERE a.section_id=? GROUP BY a.id,a.session_date,a.slot,a.period_count ORDER BY a.session_date DESC,a.slot",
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
    long periods = Input.number(body, "period_count", 1, 20);
    checkPeriods(sectionId, 0, date, slot, periods);
    long id = db.insert(
        "INSERT INTO attendance_sessions(section_id,session_date,slot,period_count) VALUES(?,?,?,?)",
        sectionId, date, slot, periods);
    int count = db.exec("INSERT INTO attendance_entries(session_id,enrollment_id,status)"
        + " SELECT ?,id,'UNMARKED' FROM enrollments WHERE section_id=? AND status='ACTIVE'",
        id, sectionId);
    Problem.require(count > 0, "Lớp chưa có sinh viên đăng ký.");
    audit.log("CREATE_ATTENDANCE_SESSION", "Buổi học #" + id);
    return id;
  }

  private void checkPeriods(long section, long except, Object date, long slot, long periods) {
    Problem.require(slot + periods <= 21, "Buổi học không được vượt quá tiết 20.");
    Problem.require(db.count(
        "SELECT COUNT(*) FROM attendance_sessions WHERE section_id=? AND id<>? AND session_date=?"
            + " AND slot < ? AND slot + COALESCE(period_count,1) > ?",
        section, except, date, slot + periods, slot) == 0, "Các tiết học bị trùng với buổi đã có.");
  }

  @Transactional
  public void updatePeriods(LoginUser user, long id, Map<String, Object> body) {
    checkSession(user, id);
    var session = db.one("SELECT section_id,session_date,slot FROM attendance_sessions WHERE id=?", id);
    long periods = Input.number(body, "period_count", 1, 20);
    checkPeriods(Db.id(session.get("section_id")), id, session.get("session_date"),
        Db.id(session.get("slot")), periods);
    db.exec("UPDATE attendance_sessions SET period_count=? WHERE id=?", periods, id);
    audit.log("UPDATE_ATTENDANCE_PERIODS", "Buổi học #" + id);
  }

  @Transactional
  public void savePolicy(LoginUser user, long sectionId, Map<String, Object> body) {
    academic.teaching(user, academic.section(sectionId, true));
    long planned = Input.number(body, "planned_periods", 1, 1000);
    Problem.require(body.get("count_excused") instanceof Boolean, "Chọn cách tính nghỉ có phép.");
    db.exec("UPDATE sections SET planned_periods=?,count_excused_absences=? WHERE id=?",
        planned, body.get("count_excused"), sectionId);
    audit.log("SAVE_ATTENDANCE_POLICY", "Lớp học phần #" + sectionId);
  }

  @Transactional
  public Map<String, Object> summary(LoginUser user, long sectionId) {
    var section = academic.section(sectionId, true);
    academic.teaching(user, section);
    Integer planned = section.get("planned_periods") == null ? null : Db.num(section.get("planned_periods"));
    boolean includeExcused = Db.bool(section.get("count_excused_absences"));
    var totals = db.one("SELECT COALESCE(SUM(period_count),0) AS recorded_periods,"
        + " COUNT(*)-COUNT(period_count) AS unknown_sessions FROM attendance_sessions WHERE section_id=?", sectionId);
    long recorded = Db.id(totals.get("recorded_periods"));
    long unknown = Db.id(totals.get("unknown_sessions"));
    var rows = db.list("""
        SELECT s.code,s.full_name,
          COALESCE(SUM(CASE WHEN a.status='PRESENT' THEN b.period_count ELSE 0 END),0) AS present,
          COALESCE(SUM(CASE WHEN a.status='ABSENT' THEN b.period_count ELSE 0 END),0) AS absent,
          COALESCE(SUM(CASE WHEN a.status='EXCUSED' THEN b.period_count ELSE 0 END),0) AS excused
        FROM enrollments e JOIN students s ON s.id=e.student_id
        LEFT JOIN attendance_sessions b ON b.section_id=e.section_id
        LEFT JOIN attendance_entries a ON a.session_id=b.id AND a.enrollment_id=e.id
        WHERE e.section_id=? AND e.status='ACTIVE'
        GROUP BY s.id,s.code,s.full_name ORDER BY s.code
        """, sectionId);
    boolean complete = planned != null && recorded == planned && unknown == 0;
    for (var row : rows) {
      long absent = Db.id(row.get("absent")), excused = Db.id(row.get("excused"));
      long missing = recorded - Db.id(row.get("present")) - absent - excused;
      long counted = absent + (includeExcused ? excused : 0);
      row.put("missing", missing);
      row.put("counted", counted);
      row.put("result", planned != null && counted * 3 > planned ? "EXCLUDED"
          : complete && missing == 0 ? "ELIGIBLE" : "PENDING");
    }
    var result = new LinkedHashMap<String, Object>();
    result.put("planned_periods", planned);
    result.put("count_excused", includeExcused);
    result.put("recorded_periods", recorded);
    result.put("unknown_sessions", unknown);
    result.put("ready", complete && !rows.isEmpty() && rows.stream().allMatch(r -> Db.id(r.get("missing")) == 0)
        && !"OPEN".equals(section.get("status")));
    result.put("registration_open", "OPEN".equals(section.get("status")));
    result.put("rows", rows);
    return result;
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
