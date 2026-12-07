import React, { useState } from "react";
import { DataTable, Icon, PageTitle } from "./components";
import { labels } from "./config";
import { State, useData } from "./data";

const tabs = [
  ["students", "Sinh viên"],
  ["grades", "Kết quả học tập"],
  ["gpa", "GPA và tích lũy"],
  ["support", "Cảnh báo và rèn luyện"],
];
const grouping = [
  { id: "department", name: "Khoa" },
  { id: "major", name: "Ngành đào tạo" },
  { id: "class", name: "Lớp hành chính" },
];
const statuses = ["STUDYING", "PAUSED", "LEFT", "GRADUATED"];
const letters = ["A", "B", "C", "D", "F"];
const gpaBands = ["Chưa có điểm", "0–<1,0", "1,0–<2,0", "2,0–<3,0", "3,0–<3,6", "3,6–4,0"];
const conductBands = ["0–49", "50–64", "65–79", "80–89", "90–100"];
const groupColumns = [
  { key: "code", label: "Mã" },
  { key: "name", label: "Tên" },
  { key: "qty", label: "Số sinh viên" },
];
const warningColumns = [
  { key: "code", label: "Mã sinh viên" },
  { key: "full_name", label: "Họ và tên" },
  { key: "class_name", label: "Lớp hành chính" },
  { key: "semester_name", label: "Học kỳ" },
  { key: "qty", label: "Số lần cảnh báo" },
];

const count = (rows) => rows.reduce((total, row) => total + row.qty, 0);
const format = (value) => value.toLocaleString("vi-VN", { maximumFractionDigits: 2 });
const percent = (amount, total) => total ? format(amount * 100 / total) + "%" : "—";
const sameId = (value, id) => !value || String(id) === value;

function Filter({ label, value, change, options = [], empty }) {
  return (
    <label>
      {label}
      <select value={value} onChange={(event) => change(event.target.value)}>
        {empty && <option value="">{empty}</option>}
        {options.map((row) => (
          <option key={row.id} value={row.id}>
            {[row.code, row.name || row.full_name || row.subject_name].filter(Boolean).join(" · ")}
          </option>
        ))}
      </select>
    </label>
  );
}

function Metrics({ items }) {
  return (
    <div className="stats">
      {items.map(([name, value]) => (
        <div className="stat" key={name}>
          <div className="stat-top">{name}<span className="stat-icon"><Icon name="chart" size={17} /></span></div>
          <strong>{typeof value === "number" ? format(value) : value}</strong>
        </div>
      ))}
    </div>
  );
}

function Distribution({ title, rows, empty }) {
  const total = count(rows);
  return (
    <section className="stat report-chart">
      <h2>{title}</h2>
      {total === 0 ? <p>{empty}</p> : (
        <ul>
          {rows.map(({ name, qty }) => (
            <li key={name}>
              <span>{name}</span>
              <progress max={total} value={qty} aria-label={name} />
              <strong>{format(qty)} <small>({percent(qty, total)})</small></strong>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function ReportResults({ report, path, revision, semesterId, groupBy }) {
  const { data, error, loading } = useData(path, revision);
  if (error || loading || !data) return <State loading={loading} error={error} />;

  if (report === "students") {
    const totals = new Map(data.statuses.map((row) => [row.status, row.qty]));
    const rows = [...new Set([...statuses, ...totals.keys()])]
      .map((status) => ({ name: labels[status] || status, qty: totals.get(status) ?? 0 }));
    return (
      <>
        <Metrics items={[["Tổng số sinh viên", count(rows)]]} />
        <Distribution title="Trạng thái học tập" rows={rows} empty="Không có sinh viên trong phạm vi đã chọn." />
        <h2 className="report-heading">Số sinh viên theo {grouping.find((item) => item.id === groupBy).name.toLowerCase()}</h2>
        <DataTable columns={groupColumns} rows={data.groups.map((row) => ({ ...row, id: row.code }))}
          exportName={"thong-ke-sinh-vien-" + groupBy} searchPlaceholder="Tìm theo mã hoặc tên…" />
      </>
    );
  }
  if (report === "grades") {
    const total = count(data);
    const passed = data.reduce((sum, row) => sum + row.passed, 0);
    const totals = new Map(data.map((row) => [row.letter, row.qty]));
    return (
      <>
        <Metrics items={[
          ["Lượt đăng ký có điểm", total],
          ["Đạt", percent(passed, total)],
          ["Không đạt", percent(total - passed, total)],
        ]} />
        <p className="report-note">
          Đạt {format(passed)} lượt, không đạt {format(total - passed)} lượt. Chỉ tính đăng ký còn hiệu lực có điểm đã công bố.
        </p>
        <Distribution title="Phân bố điểm chữ" empty="Chưa có điểm đã công bố trong phạm vi đã chọn."
          rows={[...new Set([...letters, ...totals.keys()])].map((name) => ({ name, qty: totals.get(name) ?? 0 }))} />
      </>
    );
  }
  if (report === "gpa") {
    const totals = new Map(data.map((row) => [row.band, row.qty]));
    const missing = totals.get(0) ?? 0;
    return (
      <>
        <Metrics items={[["Sinh viên đã có điểm", count(data) - missing], ["Sinh viên chưa có điểm", missing]]} />
        <Distribution title={semesterId ? "Phân bố GPA học kỳ (hệ 4)" : "Phân bố điểm trung bình tích lũy (hệ 4)"}
          empty="Không có sinh viên trong phạm vi đã chọn."
          rows={gpaBands.map((name, band) => ({ name, qty: totals.get(band) ?? 0 }))} />
      </>
    );
  }
  const warned = new Set(data.warnings.map((row) => row.student_id)).size;
  const conductCount = count(data.conduct);
  const scoreSum = data.conduct.reduce((sum, row) => sum + row.score_sum, 0);
  const totals = new Map(data.conduct.map((row) => [row.band, row.qty]));
  return (
    <>
      <Metrics items={[
        ["Sinh viên đã được cảnh báo", warned],
        ["Lượt điểm rèn luyện đã xác nhận", conductCount],
        ["Điểm rèn luyện trung bình", conductCount ? format(scoreSum / conductCount) + " / 100" : "—"],
      ]} />
      <Distribution title="Phân bố điểm rèn luyện đã xác nhận"
        empty="Chưa có điểm rèn luyện đã xác nhận trong phạm vi đã chọn."
        rows={conductBands.map((name, i) => ({ name, qty: totals.get(i + 1) ?? 0 }))} />
      <h2 className="report-heading">Danh sách cảnh báo học vụ theo học kỳ</h2>
      <DataTable columns={warningColumns}
        rows={data.warnings.map((row) => ({ ...row, id: row.student_id + "-" + row.semester_id }))}
        exportName="thong-ke-canh-bao-hoc-vu" searchPlaceholder="Tìm mã, họ tên hoặc lớp…" />
    </>
  );
}

export default function AdminStatistics({ lookups, revision }) {
  const [report, setReport] = useState("students");
  const [filters, setFilters] = useState({
    departmentId: "", majorId: "", classId: "", semesterId: "",
    subjectId: "", teacherId: "", sectionId: "", groupBy: "department",
  });
  const { data: sections, error: sectionError, loading: sectionsLoading } = useData("/sections", revision);
  const { departmentId, majorId, classId, semesterId, subjectId, teacherId, sectionId, groupBy } = filters;
  function change(patch) {
    setFilters((current) => ({ ...current, ...patch }));
  }

  const majors = (lookups.majors || []).filter((row) => sameId(departmentId, row.department_id));
  const majorIds = new Set(majors.map((row) => row.id));
  const classes = (lookups.classes || [])
    .filter((row) => (!departmentId || majorIds.has(row.major_id)) && sameId(majorId, row.major_id));
  const sectionOptions = (sections || []).filter((row) =>
    sameId(semesterId, row.semester_id) && sameId(subjectId, row.subject_id) && sameId(teacherId, row.teacher_id));

  const params = new URLSearchParams();
  const keys = ["departmentId", "majorId", "classId"];
  if (report !== "students") keys.push("semesterId");
  if (report === "students") keys.push("groupBy");
  if (report === "grades") keys.push("subjectId", "teacherId", "sectionId");
  keys.forEach((key) => {
    if (filters[key]) params.set(key, filters[key]);
  });
  const path = "/admin/statistics/" + report + "?" + params;

  return (
    <>
      <PageTitle title="Thống kê" description="Tổng hợp dữ liệu sinh viên, kết quả học tập và rèn luyện." />
      <div className="tabs" aria-label="Nhóm thống kê" role="group">
        {tabs.map(([key, name]) => (
          <button key={key} className={key === report ? "active" : ""}
            aria-pressed={key === report} onClick={() => setReport(key)}>{name}</button>
        ))}
      </div>
      <div className="stat report-filters">
        <Filter label="Khoa của sinh viên" empty="Tất cả khoa" options={lookups.departments}
          value={departmentId} change={(id) => change({ departmentId: id, majorId: "", classId: "" })} />
        <Filter label="Ngành đào tạo" empty="Tất cả ngành" options={majors}
          value={majorId} change={(id) => change({ majorId: id, classId: "" })} />
        <Filter label="Lớp hành chính" empty="Tất cả lớp" options={classes}
          value={classId} change={(id) => change({ classId: id })} />
        {report === "students" ? (
          <Filter label="Nhóm theo" options={grouping} value={groupBy} change={(id) => change({ groupBy: id })} />
        ) : (
          <Filter label={report === "gpa" ? "Phạm vi tính điểm" : "Học kỳ"}
            empty={report === "gpa" ? "Tích lũy" : "Tất cả học kỳ"} options={lookups.semesters}
            value={semesterId} change={(id) => change({ semesterId: id, sectionId: "" })} />
        )}
        {report === "grades" && (
          <>
            <Filter label="Môn học" empty="Tất cả môn" options={lookups.subjects}
              value={subjectId} change={(id) => change({ subjectId: id, sectionId: "" })} />
            <Filter label="Giảng viên" empty="Tất cả giảng viên" options={lookups.teachers}
              value={teacherId} change={(id) => change({ teacherId: id, sectionId: "" })} />
            <Filter label="Lớp học phần" empty="Tất cả lớp học phần" options={sectionOptions}
              value={sectionId} change={(id) => change({ sectionId: id })} />
          </>
        )}
      </div>
      {report === "grades" && <State error={sectionError} loading={sectionsLoading} />}
      <ReportResults key={path} {...{ path, report, revision, semesterId, groupBy }} />
    </>
  );
}
