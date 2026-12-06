import React, { useState } from "react";
import { Icon, PageTitle } from "./components";
import { State, useData } from "./data";

const defaults = {
  q: "", classId: "", semesterId: "", comparison: "", gpa: "", gpaTo: "",
  sort: "code", page: 1, size: 10,
};

export default function TranscriptLookup({ lookups, revision, onView }) {
  const [draft, setDraft] = useState(defaults);
  const [applied, setApplied] = useState(defaults);
  const [validation, setValidation] = useState("");
  const bind = (key) => ({
    value: draft[key],
    onChange: (event) => setDraft((current) => ({ ...current, [key]: event.target.value })),
  });

  function submit(event) {
    event.preventDefault();
    if (draft.comparison === "between" && Number(draft.gpa) > Number(draft.gpaTo)) {
      setValidation("GPA thấp nhất phải nhỏ hơn hoặc bằng GPA cao nhất.");
      return;
    }
    setValidation("");
    setApplied({ ...draft, sort: applied.sort, size: applied.size, page: 1 });
  }

  function reset() {
    setDraft(defaults);
    setApplied(defaults);
    setValidation("");
  }

  const params = new URLSearchParams(Object.entries(applied).filter(([key, value]) =>
    value !== "" && (key !== "gpa" || applied.comparison)
      && (key !== "gpaTo" || applied.comparison === "between")));
  const path = "/admin/transcripts?" + params.toString();
  return (
    <>
      <PageTitle title="Bảng điểm sinh viên" description="Tìm sinh viên và tra cứu kết quả đã công bố." />
      <div className="table-card">
        <form className="table-toolbar" onSubmit={submit}>
          <div className="search-box">
            <Icon name="search" size={18} />
            <input type="search" maxLength={150} aria-label="Mã hoặc họ tên sinh viên"
              placeholder="Nhập mã hoặc họ tên sinh viên" {...bind("q")} />
          </div>
          <select aria-label="Lớp hành chính" {...bind("classId")}>
            <option value="">Tất cả lớp hành chính</option>
            {(lookups.classes || []).map((row) => (
              <option key={row.id} value={row.id}>{row.code} · {row.name}</option>
            ))}
          </select>
          <select aria-label="Phạm vi GPA" {...bind("semesterId")}>
            <option value="">GPA tích lũy</option>
            {(lookups.semesters || []).map((row) => (
              <option key={row.id} value={row.id}>{row.name}</option>
            ))}
          </select>
          <select aria-label="Điều kiện GPA" {...bind("comparison")}>
            <option value="">Mọi mức GPA</option>
            <option value="gt">GPA lớn hơn</option>
            <option value="gte">GPA lớn hơn hoặc bằng</option>
            <option value="lt">GPA nhỏ hơn</option>
            <option value="between">GPA trong khoảng</option>
          </select>
          {draft.comparison && (
            <input type="number" className="gpa-limit" min={0} max={4} step={0.01} required
              aria-label={draft.comparison === "between" ? "GPA thấp nhất" : "Ngưỡng GPA"}
              placeholder={draft.comparison === "between" ? "Từ GPA" : "VD: 3,60"} {...bind("gpa")} />
          )}
          {draft.comparison === "between" && (
            <input type="number" className="gpa-limit" min={0} max={4} step={0.01} required
              aria-label="GPA cao nhất" placeholder="Đến GPA" {...bind("gpaTo")} />
          )}
          <div className="row-actions">
            <button type="submit">Lọc kết quả</button>
            <button type="button" className="secondary" onClick={reset}>Xóa bộ lọc</button>
          </div>
        </form>
        <State error={validation} />
        <TranscriptResults key={path} path={path} revision={revision} applied={applied}
          setApplied={setApplied} onView={onView} />
      </div>
    </>
  );
}

function TranscriptResults({ path, revision, applied, setApplied, onView }) {
  const { data, error, loading } = useData(path, revision);
  if (error || loading || !data) return <State error={error} loading={loading} />;

  const gpaTitle = applied.semesterId ? "GPA học kỳ" : "GPA tích lũy";
  const changePage = (page) => setApplied((current) => ({ ...current, page }));
  function sortGpa() {
    setApplied((current) => ({
      ...current, page: 1, sort: current.sort === "gpa-desc" ? "gpa-asc" : "gpa-desc",
    }));
  }
  return (
    <>
      <div className="table-scroll">
        <table>
          <thead>
            <tr>
              <th>Mã sinh viên</th><th>Họ và tên</th><th>Lớp hành chính</th>
              <th aria-sort={applied.sort === "gpa-desc" ? "descending" : applied.sort === "gpa-asc" ? "ascending" : "none"}>
                <button type="button" className="sort" onClick={sortGpa}>
                  {gpaTitle}{applied.sort === "gpa-desc" ? " ↓" : applied.sort === "gpa-asc" ? " ↑" : ""}
                </button>
              </th>
              <th>Tín chỉ đạt</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {data.rows.map((row) => (
              <tr key={row.id}>
                <td>{row.code}</td><td>{row.full_name}</td><td>{row.class_name || "—"}</td>
                <td>{row.gpa == null ? "—" : Number(row.gpa).toFixed(2)}</td>
                <td>{row.earned_credits}</td>
                <td><button type="button" className="small secondary"
                  onClick={() => onView(row, applied.semesterId)}>Xem bảng điểm</button></td>
              </tr>
            ))}
          </tbody>
        </table>
        {!data.total && <div className="empty"><h3>Không tìm thấy sinh viên phù hợp</h3></div>}
      </div>
      <div className="table-footer">
        <span>Tổng cộng <strong>{data.total}</strong> sinh viên</span>
        <div>
          <select aria-label="Số dòng mỗi trang" value={applied.size}
            onChange={(event) => setApplied((current) => ({ ...current, size: Number(event.target.value), page: 1 }))}>
            {[10, 20, 50].map((size) => <option key={size} value={size}>{size} / trang</option>)}
          </select>
          <button type="button" className="secondary" aria-label="Trang trước"
            disabled={data.page <= 1} onClick={() => changePage(data.page - 1)}>‹</button>
          <span>{data.page} / {data.pages}</span>
          <button type="button" className="secondary" aria-label="Trang sau"
            disabled={data.page >= data.pages} onClick={() => changePage(data.page + 1)}>›</button>
        </div>
      </div>
    </>
  );
}
