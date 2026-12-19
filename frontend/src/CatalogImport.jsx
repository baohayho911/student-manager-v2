import React, { useState } from "react";
import { api, exportCsv, parseCsv, tabularRows } from "./api";
import { Modal } from "./components";

const maxRows = 200;
const studentColumns = ["code", "full_name", "admission_year", "class_code", "email", "phone",
  "birth_date", "gender", "status"];
const classColumns = ["code", "name", "admission_year", "education_type", "major_code", "advisor_code"];

function cellText(value) {
  if (value instanceof Date) return value.toISOString().slice(0, 10);
  return String(value ?? "").trim();
}

async function readRows(file) {
  if (file.size > 1024 * 1024) throw new Error("Tệp tối đa 1 MB.");
  const extension = file.name.split(".").pop().toLowerCase();
  if (extension === "xlsx") {
    const { default: readXlsxFile } = await import("read-excel-file");
    return tabularRows((await readXlsxFile(file)).map((row) => row.map(cellText)), "Excel");
  }
  if (extension === "csv" || extension === "txt") {
    const text = new TextDecoder("utf-8", { fatal: true }).decode(await file.arrayBuffer());
    const header = text.split(/\r?\n/, 1)[0];
    const delimiter = header.includes("\t") ? "\t" : !header.includes(",") && header.includes(";") ? ";" : ",";
    return parseCsv(text, delimiter);
  }
  throw new Error("Chọn tệp .xlsx, .csv hoặc .txt.");
}

export default function CatalogImport({ kind, lookups, onClose, refresh, notice }) {
  const students = kind === "students";
  const title = students ? "sinh viên" : "lớp hành chính";
  const [rows, setRows] = useState([]);
  const [error, setError] = useState("");
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);

  async function read(file) {
    setRows([]);
    setError("");
    if (!file) return;
    setBusy(true);
    try {
      const next = await readRows(file);
      if (next.length > maxRows) throw new Error("Mỗi lần nhập tối đa 200 dòng.");
      setRows(next);
    } catch (e) {
      setError(e instanceof TypeError ? "Không đọc được tệp. Hãy kiểm tra tệp và định dạng UTF-8." : e.message);
    } finally {
      setBusy(false);
    }
  }

  function downloadTemplate() {
    const year = new Date().getFullYear();
    const columns = students ? studentColumns : classColumns;
    const example = students
      ? { full_name: "Sinh viên mẫu", admission_year: year, class_code: lookups.classes?.[0]?.code,
          birth_date: "2005-01-01", status: "STUDYING", gender: "OTHER" }
      : { name: "Lớp mẫu", admission_year: year, education_type: "DH", major_code: lookups.majors?.[0]?.code };
    exportCsv("mau-" + kind, columns.map((key) => ({ key, label: key })), [example]);
  }

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      const body = students ? { rows, initialPassword: password } : { rows };
      await api("/admin/import/" + kind, "POST", body);
      refresh();
      notice("Đã nhập " + rows.length + " " + title + ".");
      onClose();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal title={"Nhập danh sách " + title} onClose={onClose} busy={busy}
      description="Dùng trang tính đầu tiên của tệp Excel .xlsx, hoặc tệp CSV/TXT UTF-8 có hàng tiêu đề. Tối đa 200 dòng.">
      <button className="secondary" onClick={downloadTemplate} disabled={busy}>↓ Tải CSV mẫu</button>
      <p className="muted">Để trống cột code để hệ thống tự sinh mã. Giữ nguyên hàng tiêu đề của tệp mẫu.</p>
      {students ? (
        <p className="muted">Điền mã lớp hiện có, năm nhập học, ngày sinh dạng yyyy-MM-dd hoặc ngày/tháng/năm (vd. 14/2/2005), giới tính
          MALE/FEMALE/OTHER và trạng thái STUDYING/PAUSED/LEFT/GRADUATED.
          Nhập số điện thoại và mã có số 0 ở đầu dưới dạng văn bản khi dùng Excel.</p>
      ) : (
        <p className="muted">Điền năm nhập học, mã ngành hiện có và hệ đào tạo (DH, CD, LT hoặc VB2).
          Có thể để trống mã cố vấn.</p>
      )}
      <form onSubmit={submit}>
        <label>Chọn tệp
          <input type="file" accept=".xlsx,.csv,.txt" disabled={busy} onChange={(e) => read(e.target.files[0])} />
        </label>
        <p>Đã đọc <strong>{rows.length}</strong> dòng{rows.length > 0 && ": " +
          rows.slice(0, 3).map((r) => r.full_name || r.name || r.code || "Dòng chưa có tên").join(", ")}.</p>
        {students && <label>Mật khẩu ban đầu cho các tài khoản
          <input type="password" required minLength={12} maxLength={72} value={password}
            disabled={busy} onChange={(e) => setPassword(e.target.value)} />
        </label>}
        {error && <div role="alert" className="alert error">{error}</div>}
        <div className="modal-footer">
          <button type="button" className="secondary" disabled={busy} onClick={onClose}>Hủy</button>
          <button disabled={busy || !rows.length}>{busy ? "Đang xử lý…" : "Nhập " + rows.length + " dòng"}</button>
        </div>
      </form>
    </Modal>
  );
}
