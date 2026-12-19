package vn.studentmanager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class ExtendedDemoData {
  private static final int CLASS_SIZE = 12;
  private static final String EARLIEST_REGISTRATION = "2025-08-18 08:00:00";
  private static final String PREVIOUS_REGISTRATION = "2026-01-16 08:00:00";
  private static final String CURRENT_REGISTRATION = "2026-08-17 08:00:00";
  private static final String[] ADVISORS = {
    "Phạm Thu Hà", "Ngô Hoàng Yến", "Lê Minh Hương", "Đặng Hải Vân"
  };
  private static final String[] LECTURERS = {
    "Nguyễn Minh Anh", "Trần Quang Huy", "Vũ Thảo Linh", "Phan Đức Trung",
    "Bùi Hồng Phúc", "Võ Minh Tâm", "Hoàng Lan Chi", "Đỗ Thu Trang"
  };
  private static final List<Faculty> FACULTIES = List.of(
      new Faculty("CNTT", "Công nghệ thông tin", "KTPM", "Kỹ thuật phần mềm", "HTTT", "Hệ thống thông tin",
          List.of(new Subject("IT101", "Lập trình Java", 3), new Subject("IT102", "Cơ sở dữ liệu", 3),
              new Subject("IT103", "Phân tích và thiết kế hệ thống", 3), new Subject("IT104", "Kiểm thử phần mềm", 2),
              new Subject("IT105", "Nhập môn lập trình", 3))),
      new Faculty("KT", "Kinh tế", "KT", "Kế toán", "QTKD", "Quản trị kinh doanh",
          List.of(new Subject("KT101", "Kinh tế vi mô", 3), new Subject("KT102", "Nguyên lý kế toán", 3),
              new Subject("KT103", "Marketing căn bản", 3), new Subject("KT104", "Quản trị học", 2),
              new Subject("KT105", "Toán kinh tế", 3))),
      new Faculty("DTVT", "Điện tử – Viễn thông", "DTVT", "Kỹ thuật điện tử – viễn thông", "IOT", "Công nghệ Internet vạn vật",
          List.of(new Subject("DT101", "Kỹ thuật số", 3), new Subject("DT102", "Mạch điện tử", 3),
              new Subject("DT103", "Hệ thống nhúng", 3), new Subject("DT104", "Mạng cảm biến", 2),
              new Subject("DT105", "Nhập môn điện tử", 3))),
      new Faculty("NN", "Ngoại ngữ", "NNA", "Ngôn ngữ Anh", "NNT", "Ngôn ngữ Trung Quốc",
          List.of(new Subject("NN101", "Kỹ năng giao tiếp", 3), new Subject("NN102", "Ngôn ngữ học đại cương", 3),
              new Subject("NN103", "Giao tiếp liên văn hóa", 3), new Subject("NN104", "Kỹ năng dịch thuật", 2),
              new Subject("NN105", "Kỹ năng học ngoại ngữ", 3))));

  private static final Grade A = new Grade("A", 4, "9.20");
  private static final Grade B = new Grade("B", 3, "7.80");
  private static final Grade C = new Grade("C", 2, "6.50");
  private static final Grade D = new Grade("D", 1, "4.90");
  private static final Grade F = new Grade("F", 0, "3.10");
  private static final List<Grade> GRADES = List.of(A, D, B, C, F, A, C, B, C, B, D, F);
  private static final String[] PLAN_STATUSES = {"PENDING", "APPROVED", "REJECTED"};
  private static final String[] FAMILY_NAMES = {"Nguyễn", "Trần", "Lê", "Phạm", "Vũ", "Hoàng", "Đỗ", "Bùi"};
  private static final String[] GIVEN_NAMES = {
    "An", "Bình", "Nam", "Linh", "Huy", "Minh", "Mai", "Long", "Yến", "Trang", "Quân", "Thảo"
  };
  private final Db db;
  private final Accounts accounts;

  ExtendedDemoData(Db db, Accounts accounts) {
    this.db = db;
    this.accounts = accounts;
  }

  void seed() {
    accounts.create("admin", "Admin@2026Demo", "ADMIN", false);
    accounts.create("admin02", "Admin@2026Demo", "ADMIN", false);
    long earliest = semester("2025-HK1", "Học kỳ 1 · 2025–2026", "2025-08-15", "2026-01-10");
    long prior = semester("2025-HK2", "Học kỳ 2 · 2025–2026", "2026-01-15", "2026-06-15");
    long current = semester("2026-HK1", "Học kỳ 1 · 2026–2027", "2026-08-15", "2027-01-15");

    for (int i = 0; i < FACULTIES.size(); i++) {
      var faculty = FACULTIES.get(i);
      long department = db.insert("INSERT INTO departments(code,name) VALUES(?,?)", faculty.code(), faculty.name());
      String advisorCode = code("CV", i + 1);
      long advisor = db.insert("INSERT INTO advisors(code,full_name,degree,email,department_id,user_id)"
          + " VALUES(?,?,'Thạc sĩ',?,?,?)", advisorCode, ADVISORS[i], email(advisorCode), department,
          account(advisorCode, "Advisor@2026Demo", "ADVISOR"));
      var subjects = new ArrayList<Long>();
      for (Subject subject : faculty.subjects()) {
        subjects.add(db.insert("INSERT INTO subjects(code,name,credits) VALUES(?,?,?)",
            subject.code(), subject.name(), subject.credits()));
      }
      seedClass(i * 2, faculty.majorCode(), faculty.majorName(), department, advisor, subjects, earliest, prior, current);
      seedClass(i * 2 + 1, faculty.secondCode(), faculty.secondName(), department, advisor, subjects, earliest, prior, current);
    }
    db.exec("INSERT INTO audit_logs(actor,action,detail) VALUES('SYSTEM','DEMO_DATA',?)",
        "Khởi tạo dữ liệu minh họa cho thống kê, đào tạo và hỗ trợ sinh viên");
  }

  private void seedClass(int index, String majorCode, String majorName, long department, long advisor,
      List<Long> subjects, long earliest, long prior, long current) {
    long major = db.insert("INSERT INTO majors(code,name,department_id) VALUES(?,?,?)",
        majorCode, majorName, department);
    String classCode = index == 0 ? "K18KTPM01" : "2024DH" + majorCode + "01";
    long cls = db.insert("INSERT INTO classes(code,name,major_id,advisor_id,admission_year,education_type)"
        + " VALUES(?,?,?,?,2024,'DH')", classCode, majorName + " K2024 - 01", major, advisor);
    String teacherCode = code("GV", index + 1);
    long teacher = db.insert("INSERT INTO teachers(code,full_name,email,department_id,user_id)"
        + " VALUES(?,?,?,?,?)", teacherCode, LECTURERS[index], email(teacherCode), department,
        account(teacherCode, "Teacher@2026Demo", "TEACHER"));

    long introductory = section(majorCode + "-2500", subjects.get(4), earliest, teacher, "COMPLETED", true, 0);
    long previousFirst = section(majorCode + "-2501", subjects.get(0), prior, teacher, "COMPLETED", true, 0);
    long previousSecond = section(majorCode + "-2502", subjects.get(1), prior, teacher, "COMPLETED", true, 1);
    long publishedFirst = section(majorCode + "-2601", subjects.get(2), current, teacher, "COMPLETED", true, 2);
    long publishedSecond = section(majorCode + "-2602", subjects.get(3), current, teacher, "COMPLETED", true, 3);
    long open = section(index == 0 ? "JAVA-2601" : majorCode + "-2603", subjects.get(0),
        current, teacher, "OPEN", false, 0);
    long draft = section(index == 0 ? "CSDL-2601" : majorCode + "-2604", subjects.get(1),
        current, teacher, "CLOSED", false, 1);

    var openEnrollments = new ArrayList<Long>();
    var draftEnrollments = new ArrayList<Long>();
    for (int position = 0; position < CLASS_SIZE; position++) {
      int number = index * CLASS_SIZE + position + 1;
      String status = switch (position) {
        case 9 -> "PAUSED";
        case 10 -> "LEFT";
        case 11 -> "GRADUATED";
        default -> "STUDYING";
      };
      long student = student(number, cls, status);
      enroll(student, introductory, GRADES.get((position * 3 + index) % CLASS_SIZE), EARLIEST_REGISTRATION);
      Grade history = GRADES.get((position + index) % CLASS_SIZE);
      enroll(student, previousFirst, history, PREVIOUS_REGISTRATION);
      enroll(student, previousSecond, GRADES.get((position * 5 + index + 2) % CLASS_SIZE), PREVIOUS_REGISTRATION);
      conduct(student, prior, 47 + (number * 11 % 51), true);
      if (!status.equals("STUDYING")) continue;

      Grade first = GRADES.get((position + index) % CLASS_SIZE);
      Grade second = position == 1 ? F : GRADES.get((position * 7 + 5 + index) % CLASS_SIZE);
      enroll(student, publishedFirst, first, CURRENT_REGISTRATION);
      enroll(student, publishedSecond, second, CURRENT_REGISTRATION);
      if (position != 7) openEnrollments.add(enroll(student, open, null, CURRENT_REGISTRATION));
      draftEnrollments.add(enroll(student, draft,
          position < 5 ? GRADES.get((position + 4) % CLASS_SIZE) : null, CURRENT_REGISTRATION));
      if (position == 7) {
        db.exec("UPDATE enrollments SET status='CANCELLED' WHERE id=?", enroll(student, open, null, CURRENT_REGISTRATION));
      }

      // The two published subjects carry three and two credits respectively.
      BigDecimal gpa = BigDecimal.valueOf(first.points() * 3L + second.points() * 2L)
          .divide(BigDecimal.valueOf(5), 2, RoundingMode.HALF_UP);
      if (gpa.compareTo(BigDecimal.valueOf(2)) < 0) {
        db.exec("INSERT INTO academic_warnings(student_id,semester_id,gpa,threshold,message) VALUES(?,?,?,2,?)",
            student, current, gpa, "GPA học kỳ dưới 2,00. Trao đổi với cố vấn để lập kế hoạch cải thiện.");
      }
      if (position < 8) conduct(student, current, 42 + (number * 17 % 59), position < 6);
      if (position < 6) plan(student, current, PLAN_STATUSES[position % 3],
          List.of(publishedFirst, publishedSecond, open, draft));
    }
    attendance(open, openEnrollments, 1, LocalDate.of(2026, 8, 17), 13, false);
    attendance(draft, draftEnrollments, 4, LocalDate.of(2026, 8, 19), 15, true);
  }

  private long student(int number, long cls, String status) {
    String login = code("SV", number);
    String code = number <= 3 ? login : String.format(Locale.ROOT, "2024%06d", number);
    int index = number - 1;
    String name = switch (number) {
      case 1 -> "Nguyễn Văn An";
      case 2 -> "Trần Thu Bình";
      case 3 -> "Lê Hải Nam";
      default -> FAMILY_NAMES[index / CLASS_SIZE] + (index % 2 == 0 ? " Minh " : " Thanh ")
          + GIVEN_NAMES[index % CLASS_SIZE];
    };
    String gender = switch (index % 12) {
      case 1, 3, 6, 8, 9, 11 -> "FEMALE";
      default -> "MALE";
    };
    return db.insert("INSERT INTO students(code,full_name,email,birth_date,gender,class_id,status,user_id,admission_year)"
        + " VALUES(?,?,?,?,?,?,?,?,2024)", code, name, email(login),
        LocalDate.of(2006, index % 12 + 1, index % 24 + 1).toString(), gender, cls, status,
        account(login, "Student@2026Demo", "STUDENT"));
  }

  private long semester(String code, String name, String start, String end) {
    return db.insert("INSERT INTO semesters(code,name,starts_on,ends_on) VALUES(?,?,?,?)", code, name, start, end);
  }

  private long section(String code, long subject, long term, long teacher, String status,
      boolean locked, int slot) {
    String[] schedules = {"Thứ 2 · Tiết 1–3", "Thứ 4 · Tiết 4–6", "Thứ 5 · Tiết 1–3", "Thứ 6 · Tiết 7–9"};
    return db.insert("INSERT INTO sections(code,subject_id,semester_id,teacher_id,capacity,schedule_text,room,"
        + "status,grade_locked) VALUES(?,?,?,?,?,?,?,?,?)", code, subject, term, teacher, 40, schedules[slot],
        "A" + (slot + 1) + "-30" + ((teacher - 1) % 8 + 1), status, locked);
  }

  private long enroll(long student, long section, Grade grade, String registeredAt) {
    long enrollment = db.insert("INSERT INTO enrollments(student_id,section_id,registered_at) VALUES(?,?,?)",
        student, section, java.sql.Timestamp.valueOf(registeredAt));
    if (grade != null) {
      BigDecimal score = new BigDecimal(grade.score());
      BigDecimal delta = new BigDecimal(enrollment % 2 == 0 ? "0.35" : "-0.25");
      db.exec("INSERT INTO scores(enrollment_id,tx1,tx2,final_score,total,letter,points) VALUES(?,?,?,?,?,?,?)",
          enrollment, score.add(delta), score.subtract(delta), score, score, grade.letter(), grade.points());
    }
    return enrollment;
  }

  private void conduct(long student, long term, int score, boolean confirmed) {
    db.exec("INSERT INTO conduct_results(student_id,semester_id,score,comment_text,confirmed) VALUES(?,?,?,?,?)",
        student, term, score, "Điểm rèn luyện minh họa của học kỳ.", confirmed);
  }

  private void plan(long student, long term, String status, List<Long> sections) {
    String feedback = switch (status) {
      case "APPROVED" -> "Kế hoạch phù hợp với tiến độ học tập.";
      case "REJECTED" -> "Bổ sung phương án học lại rồi gửi lại kế hoạch.";
      default -> null;
    };
    long plan = db.insert("INSERT INTO study_plans(student_id,semester_id,status,student_note,advisor_note)"
        + " VALUES(?,?,?,'Kế hoạch học tập theo các học phần đã đăng ký.',?)", student, term, status, feedback);
    if (feedback != null) db.exec("UPDATE study_plans SET reviewed_at=CURRENT_TIMESTAMP WHERE id=?", plan);
    for (long section : sections)
      db.exec("INSERT INTO study_plan_sections(plan_id,section_id) VALUES(?,?)", plan, section);
  }

  private void attendance(long section, List<Long> enrollments, int slot,
      LocalDate firstDate, int weeks, boolean complete) {
    db.exec("UPDATE sections SET planned_periods=45 WHERE id=?", section);
    for (int week = 0; week < weeks; week++) {
      long session = db.insert(
          "INSERT INTO attendance_sessions(section_id,session_date,slot,period_count) VALUES(?,?,?,3)",
          section, firstDate.plusWeeks(week).toString(), slot);
      for (int position = 0; position < enrollments.size(); position++) {
        String status;
        if (!complete && week == weeks - 1) status = "UNMARKED";
        else if (complete && position == 5 && week < 6) status = "ABSENT";
        else if (complete && position == 6 && week < 5) status = "ABSENT";
        else if (complete && (position == 5 || position == 6)) status = "PRESENT";
        else status = switch ((position * 3 + week) % 13) {
          case 1 -> "ABSENT";
          case 2, 6 -> "EXCUSED";
          default -> "PRESENT";
        };
        db.exec("INSERT INTO attendance_entries(session_id,enrollment_id,status) VALUES(?,?,?)",
            session, enrollments.get(position), status);
      }
    }
  }

  private long account(String code, String password, String role) {
    return accounts.create(code.toLowerCase(Locale.ROOT), password, role, false);
  }

  private static String email(String code) {
    return code.toLowerCase(Locale.ROOT) + "@example.com";
  }

  private static String code(String prefix, int number) {
    return prefix + String.format(Locale.ROOT, "%03d", number);
  }

  private record Grade(String letter, int points, String score) {}
  private record Subject(String code, String name, int credits) {}
  private record Faculty(String code, String name, String majorCode, String majorName,
                         String secondCode, String secondName, List<Subject> subjects) {}
}
