package vn.studentmanager;

import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
class CatalogCodes {
  private final Db db;

  CatalogCodes(Db db) {
    this.db = db;
  }

  void lock() {
    db.one("SELECT id FROM catalog_code_lock WHERE id=1 FOR UPDATE");
  }

  String student(long year) {
    return next("students", Long.toString(year), 6);
  }

  String administrativeClass(long year, String educationType, long majorId) {
    String major = db.one("SELECT code FROM majors WHERE id=?", majorId)
        .get("code").toString().replaceAll("[^A-Z0-9]", "");
    Problem.require(!major.isEmpty() && major.length() <= 20,
        "Mã ngành dùng để sinh mã lớp cần từ 1 đến 20 chữ hoặc số.");
    return next("classes", year + educationType + major, 2);
  }

  private String next(String table, String prefix, int digits) {
    String key = table + ":" + prefix;
    var counters = db.list("SELECT last_number FROM catalog_code_sequences WHERE prefix_key=?", key);
    int previous = counters.isEmpty() ? 0 : Db.num(counters.get(0).get("last_number"));
    for (var row : db.list("SELECT code FROM " + table + " WHERE code LIKE ?", prefix + "%")) {
      String code = row.get("code").toString();
      if (code.length() != prefix.length() + digits) continue;
      String suffix = code.substring(prefix.length());
      if (suffix.matches("[0-9]+")) previous = Math.max(previous, Integer.parseInt(suffix));
    }
    int next = previous + 1;
    int max = digits == 2 ? 99 : 999999;
    String code;
    while (true) {
      Problem.require(next <= max, "Đã hết số thứ tự cho nhóm mã " + prefix + ".");
      code = prefix + String.format(Locale.ROOT, "%0" + digits + "d", next);
      if (!table.equals("students") || db.count("SELECT COUNT(*) FROM users WHERE username=?", code) == 0)
        break;
      next++;
    }
    if (counters.isEmpty())
      db.exec("INSERT INTO catalog_code_sequences(prefix_key,last_number) VALUES(?,?)", key, next);
    else
      db.exec("UPDATE catalog_code_sequences SET last_number=? WHERE prefix_key=?", next, key);
    return code;
  }
}
