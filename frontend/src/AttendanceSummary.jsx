import React, { useState } from "react";
import { api, exportCsv } from "./api";
import { Confirm, DataTable, Editor } from "./components";
import { State, useData } from "./data";

const labels = {
  ELIGIBLE: "Đủ điều kiện chuyên cần",
  EXCLUDED: "Vắng quá 1/3",
  PENDING: "Chưa đủ dữ liệu",
};
const rosterColumns = [
  { key: "code", label: "Mã sinh viên" },
  { key: "full_name", label: "Họ và tên" },
];
const columns = [
  ...rosterColumns,
  { key: "present", label: "Tiết có mặt" },
  { key: "absent", label: "Tiết vắng không phép" },
  { key: "excused", label: "Tiết vắng có phép" },
  { key: "counted", label: "Tiết nghỉ dùng để xét" },
  { key: "missing", label: "Tiết chưa điểm danh" },
  { key: "result", label: "Kết quả chuyên cần", value: (row) => labels[row.result] },
];

export default function AttendanceSummary({ section, revision, refresh, notice }) {
  const path = "/attendance/sections/" + section.id;
  const result = useData(path + "/summary", revision);
  const [policy, setPolicy] = useState(false);
  const [confirm, setConfirm] = useState(false);
  const [filter, setFilter] = useState("");
  const { data } = result;
  const eligible = data?.rows.filter((row) => row.result === "ELIGIBLE") ?? [];
  async function exportCurrentList() {
    // Recheck after confirmation so edits made elsewhere are reflected in the file.
    const latest = await api(path + "/summary");
    if (!latest.ready) throw new Error("Dữ liệu đã thay đổi. Kiểm tra lại tổng hợp chuyên cần.");
    const rows = latest.rows.filter((row) => row.result === "ELIGIBLE");
    if (!rows.length) throw new Error("Chưa có sinh viên đủ điều kiện chuyên cần.");
    exportCsv("du-thi-" + section.code, rosterColumns, rows);
  }

  return (
    <>
      <State {...result} />
      {data && !result.error && <>
        <p>Tổng tiết theo kế hoạch <strong>{data.planned_periods ?? "Chưa thiết lập"}</strong>
          {" · "}Tiết đã ghi nhận <strong>{data.recorded_periods}</strong>
          {" · "}Nghỉ có phép {data.count_excused ? "được tính vào ngưỡng" : "được thống kê riêng"}</p>
        <p className="muted">Sinh viên vượt ngưỡng khi số tiết nghỉ dùng để xét lớn hơn 1/3 tổng tiết theo kế hoạch.</p>
        {data.unknown_sessions > 0 && <p role="status">
          Có {data.unknown_sessions} buổi chưa khai báo số tiết. Mở thẻ Buổi điểm danh để cập nhật.
        </p>}
        {!data.ready && <p className="muted">Để xuất danh sách dự thi, cần đóng đăng ký,
          nhập đủ số tiết theo kế hoạch và hoàn thành điểm danh cho sinh viên đang đăng ký.</p>}
        <div className="tabs">
          <button className="secondary" onClick={() => setPolicy(true)}>Thiết lập xét dự thi</button>
          <button disabled={!data.ready || !eligible.length} onClick={() => setConfirm(true)}>
            Xuất danh sách dự thi
          </button>
        </div>
        <DataTable
          rows={data.rows.filter((row) => !filter || filter === row.result)}
          columns={columns} exportName={"chuyen-can-" + section.code}
          filters={<select aria-label="Kết quả chuyên cần" value={filter} onChange={(e) => setFilter(e.target.value)}>
            <option value="">Tất cả kết quả</option>
            {Object.entries(labels).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
          </select>}
        />
        {policy && <Editor title="Thiết lập xét dự thi"
          initial={{ planned_periods: data.planned_periods, count_excused: data.count_excused ? "yes" : "no" }}
          fields={[
            { name: "planned_periods", label: "Tổng số tiết theo kế hoạch", type: "number", required: true, min: 1, max: 1000 },
            { name: "count_excused", label: "Tính nghỉ có phép vào ngưỡng", required: true,
              options: [{ value: "no", label: "Không tính" }, { value: "yes", label: "Có tính" }] },
          ]}
          onClose={() => setPolicy(false)}
          onSave={async (body) => {
            await api(path + "/policy", "PUT", { ...body, count_excused: body.count_excused === "yes" });
            refresh();
            notice("Đã lưu thiết lập chuyên cần.");
          }}
        />}
        {confirm && <Confirm title="Xuất danh sách dự thi?"
          description={"Danh sách dự kiến có " + eligible.length + " sinh viên đủ điều kiện chuyên cần."}
          label="Xác nhận và tải CSV" onClose={() => setConfirm(false)} onConfirm={exportCurrentList} />}
      </>}
    </>
  );
}
