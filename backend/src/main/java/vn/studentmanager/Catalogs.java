package vn.studentmanager;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Catalogs {
  private static final DateTimeFormatter IMPORT_DAY_FIRST =
      DateTimeFormatter.ofPattern("d/M/uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);

  final Db db;
  final Accounts accounts;
  final Audit audit;
  final CatalogCodes codes;
  static final Set<String> KINDS =
      Set.of("departments", "majors", "classes", "students", "teachers", "advisors", "subjects", "semesters");

  Catalogs(Db db, Accounts a, Audit audit, CatalogCodes codes) {
    this.db = db;
    this.accounts = a;
    this.audit = audit;
    this.codes = codes;
  }

  String table(String kind) {
    if (!KINDS.contains(kind)) throw new Problem(404, "Danh mục không tồn tại.");
    return kind;
  }

  List<Map<String, Object>> list(String kind) {
    return db.list("SELECT * FROM " + table(kind) + " ORDER BY id DESC");
  }

  @Transactional
  public long save(String kind, Long id, Map<String, Object> b) {
    String t = table(kind);
    Map<String, Object> old =
        id == null ? null : db.one("SELECT * FROM " + t + " WHERE id=? FOR UPDATE", id);
    Map<String, Object> v = new LinkedHashMap<>();
    boolean generatedKind = kind.equals("students") || kind.equals("classes");
    boolean manualCode = b.get("code") instanceof String code && !code.isBlank();
    if (generatedKind && id == null) codes.lock();
    if (!generatedKind) v.put("code", Input.code(b));
    else if (old != null) v.put("code", old.get("code"));
    else if (manualCode) v.put("code", Input.code(b));
    boolean profile = Set.of("students", "teachers", "advisors").contains(kind);
    v.put(profile ? "full_name" : "name", Input.text(b, profile ? "full_name" : "name", 150, true));
    switch (kind) {
      case "majors" -> v.put("department_id", ref(b, "department_id", "departments"));
      case "classes" -> {
        long major = ref(b, "major_id", "majors");
        v.put("major_id", major);
        if (old != null && old.get("admission_year") != null)
          Problem.require(Db.id(old.get("major_id")) == major, "Ngành đã được dùng trong mã lớp.");
        if (old == null && (!manualCode || present(b, "admission_year"))) {
          long year = admissionYear(b);
          String type = Input.option(b, "education_type", "DH", "CD", "LT", "VB2");
          v.put("admission_year", year);
          v.put("education_type", type);
          if (!manualCode) v.put("code", codes.administrativeClass(year, type, major));
        }
        if (id == null || b.containsKey("advisor_id"))
          v.put("advisor_id", b.get("advisor_id") == null || "".equals(b.get("advisor_id"))
              ? null : ref(b, "advisor_id", "advisors"));
      }
      case "subjects" -> {
        v.put("credits", Input.number(b, "credits", 1, 30));
        if (id != null
            && db.count(
                    "SELECT COUNT(*) FROM enrollments e JOIN sections c ON c.id=e.section_id WHERE"
                        + " c.subject_id=?",
                    id)
                > 0)
          Problem.require(
              Db.num(old.get("credits")) == ((Number) v.get("credits")).intValue(),
              "Không đổi tín chỉ khi môn đã có đăng ký học. Hãy tạo mã môn mới cho chương trình"
                  + " mới.");
      }
      case "semesters" -> {
        String start = Input.date(b, "starts_on", true), end = Input.date(b, "ends_on", true);
        Problem.require(
            !LocalDate.parse(end).isBefore(LocalDate.parse(start)),
            "Ngày kết thúc phải từ ngày bắt đầu trở đi.");
        v.put("starts_on", start);
        v.put("ends_on", end);
      }
      case "students" -> {
        long classId = ref(b, "class_id", "classes");
        v.put("class_id", classId);
        if (old == null && (!manualCode || present(b, "admission_year"))) {
          long year = admissionYear(b);
          v.put("admission_year", year);
          if (!manualCode) v.put("code", codes.student(year));
        }
        v.put("status", Input.option(b, "status", "STUDYING", "PAUSED", "LEFT", "GRADUATED"));
        v.put("gender", Input.option(b, "gender", "MALE", "FEMALE", "OTHER"));
        String birth = Input.date(b, "birth_date", false);
        Problem.require(
            birth == null || !LocalDate.parse(birth).isAfter(LocalDate.now()),
            "Ngày sinh không được ở tương lai.");
        v.put("birth_date", birth);
      }
      case "teachers", "advisors" -> {
        v.put("department_id", ref(b, "department_id", "departments"));
        if (kind.equals("advisors")) v.put("degree", Input.text(b, "degree", 100, false));
      }
    }
    if (profile) {
      v.put("email", Input.email(b));
      String phone = Input.text(b, "phone", 20, false);
      Problem.require(
          phone.isEmpty() || phone.matches("[+0-9 ()-]{7,20}"), "Số điện thoại không hợp lệ.");
      v.put("phone", phone);
    }
    if (id == null) {
      if (profile) {
        String username = v.get("code").toString().toLowerCase(Locale.ROOT);
        long uid =
            accounts.create(
                username,
                Input.password(b, "initialPassword"),
                switch (kind) {
                  case "students" -> "STUDENT";
                  case "teachers" -> "TEACHER";
                  default -> "ADVISOR";
                },
                true);
        v.put("user_id", uid);
      }
      String marks = String.join(",", Collections.nCopies(v.size(), "?"));
      id =
          db.insert(
              "INSERT INTO " + t + "(" + String.join(",", v.keySet()) + ") VALUES(" + marks + ")",
              v.values().toArray());
    } else {
      String fields = String.join(",", v.keySet().stream().map(k -> k + "=?").toList());
      var values = new ArrayList<>(v.values());
      values.add(id);
      db.exec("UPDATE " + t + " SET " + fields + " WHERE id=?", values.toArray());
    }
    audit.log("SAVE_" + kind.toUpperCase(Locale.ROOT), "Hồ sơ #" + id + "; mã " + v.get("code"));
    return id;
  }

  private boolean present(Map<String, Object> row, String field) {
    return row.get(field) != null && !row.get(field).toString().isBlank();
  }

  private long admissionYear(Map<String, Object> row) {
    return Input.number(row, "admission_year", 1900, LocalDate.now().getYear() + 1);
  }

  @Transactional
  public void importRows(String kind, Map<String, Object> body) {
    boolean students = kind.equals("students");
    Object source = body.get("rows");
    Problem.require(source instanceof List<?>, "Danh sách nhập không hợp lệ.");
    var rows = (List<?>) source;
    Problem.require(!rows.isEmpty() && rows.size() <= 200, "Nhập từ 1 đến 200 dòng mỗi lần.");
    String password = students ? Input.password(body, "initialPassword") : null;
    for (int i = 0; i < rows.size(); i++) {
      try {
        Problem.require(rows.get(i) instanceof Map<?, ?>, "Dòng dữ liệu không hợp lệ.");
        Map<String, Object> row = new LinkedHashMap<>();
        ((Map<?, ?>) rows.get(i)).forEach((k, v) -> row.put(String.valueOf(k), v));
        if (students) {
          row.put("initialPassword", password);
          if (present(row, "birth_date")) row.put("birth_date", importBirthDate(row));
          if (present(row, "class_code"))
            row.put("class_id", idByCode(row, "class_code", "classes"));
        } else {
          if (present(row, "major_code"))
            row.put("major_id", idByCode(row, "major_code", "majors"));
          if (present(row, "advisor_code"))
            row.put("advisor_id", idByCode(row, "advisor_code", "advisors"));
        }
        save(kind, null, row);
      } catch (org.springframework.dao.DataIntegrityViolationException e) {
        throw new Problem(409, "Dòng " + (i + 2) + ": mã hoặc dữ liệu liên kết bị trùng hoặc không hợp lệ.");
      } catch (Problem e) {
        throw new Problem(e.status, "Dòng " + (i + 2) + ": " + e.getMessage());
      }
    }
    audit.log("IMPORT_" + kind.toUpperCase(Locale.ROOT), "Nhập " + rows.size() + " dòng");
  }

  private String importBirthDate(Map<String, Object> row) {
    String value = Input.text(row, "birth_date", 10, true);
    try {
      if (value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) return LocalDate.parse(value).toString();
      if (value.matches("[0-9]{1,2}/[0-9]{1,2}/[0-9]{4}"))
        return LocalDate.parse(value, IMPORT_DAY_FIRST).toString();
    } catch (DateTimeParseException e) {
      throw new Problem(400, "Ngày sinh không hợp lệ: " + value + ".");
    }
    throw new Problem(400, "Ngày sinh phải theo mẫu yyyy-MM-dd hoặc ngày/tháng/năm (d/M/yyyy).");
  }

  private Object idByCode(Map<String, Object> row, String field, String table) {
    String code = Input.text(row, field, 30, true).toUpperCase(Locale.ROOT);
    return db.one("SELECT id FROM " + table + " WHERE code=?", code).get("id");
  }

  long ref(Map<String, Object> b, String field, String t) {
    long id = Input.number(b, field, 1, Long.MAX_VALUE);
    db.one("SELECT id FROM " + t + " WHERE id=?", id);
    return id;
  }

  @Transactional
  public void delete(String kind, long id) {
    String t = table(kind);
    var row = db.one("SELECT * FROM " + t + " WHERE id=? FOR UPDATE", id);
    if (kind.equals("students")
        && db.count("SELECT COUNT(*) FROM enrollments WHERE student_id=?", id) > 0)
      throw new Problem(
          409,
          "Sinh viên đã có lịch sử đăng ký học phần. Hãy khóa tài khoản hoặc chuyển trạng thái học"
              + " tập; không xóa hồ sơ.");
    if (kind.equals("teachers")
        && db.count("SELECT COUNT(*) FROM sections WHERE teacher_id=?", id) > 0)
      throw new Problem(
          409, "Giảng viên đang được phân công lớp học phần. Hãy chuyển phân công trước khi xóa.");
    db.exec("DELETE FROM " + t + " WHERE id=?", id);
    if (row.get("user_id") != null) db.exec("DELETE FROM users WHERE id=?", row.get("user_id"));
    audit.log(
        "DELETE_" + kind.toUpperCase(Locale.ROOT),
        "Mã " + row.get("code") + "; xóa tài khoản liên kết nếu có");
  }
}
