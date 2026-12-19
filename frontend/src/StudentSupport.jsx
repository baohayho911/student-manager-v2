import React, { useState } from "react";
import { api } from "./api";
import { labels } from "./config";
import { Badge, DataTable, Editor, Modal, PageTitle } from "./components";
import { State, useData } from "./data";
import AttendanceSummary from "./AttendanceSummary";

const studentColumns = [
  { key: "code", label: "Mã sinh viên" },
  { key: "full_name", label: "Họ và tên" },
];
const subjectColumns = [
  { key: "code", label: "Mã lớp học phần" },
  { key: "subject_name", label: "Môn học" },
  { key: "credits", label: "Tín chỉ" },
];
const planColumns = [
  {
    key: "status",
    label: "Trạng thái",
    render: (row) => <Badge value={row.status} />,
  },
  { key: "student_note", label: "Ghi chú sinh viên" },
  { key: "advisor_note", label: "Phản hồi cố vấn" },
];
const warningColumns = [
  { key: "gpa", label: "GPA học kỳ" },
  { key: "threshold", label: "Ngưỡng cảnh báo" },
  { key: "message", label: "Nội dung" },
  { key: "created_at", label: "Thời điểm gửi" },
];
const noteField = { name: "note", label: "Ghi chú", maxLength: 500 };
const action = (label, onClick) => (
  <button className="small secondary" onClick={onClick}>
    {label}
  </button>
);
const byTerm = (id) => "?semesterId=" + id;
const options = (values) =>
  values.map((value) => ({ value, label: labels[value] || value }));

function Picker({ label, value, rows, onChange }) {
  return (
    <label>
      {label}{" "}
      <select value={value} onChange={(event) => onChange(event.target.value)}>
        {rows.map((row) => (
          <option key={row.id} value={row.id}>
            {row.name}
          </option>
        ))}
      </select>
    </label>
  );
}

function Tabs({ labels, value, onChange }) {
  return (
    <div className="tabs">
      {Object.entries(labels).map(([id, label]) => (
        <button
          key={id}
          className={value === id ? "active" : ""}
          onClick={() => onChange(id)}
        >
          {label}
        </button>
      ))}
    </div>
  );
}

function PlanDetails({ path, plan, revision, onClose, onReview }) {
  const result = useData(path, revision);
  return (
    <Modal
      title="Chi tiết kế hoạch học tập"
      description={plan.full_name}
      onClose={onClose}
    >
      <State {...result} />
      {result.data && !result.error && (
        <>
          <DataTable rows={result.data} columns={subjectColumns} />
          <p>Ghi chú sinh viên: {plan.student_note || "—"}</p>
          <p>Phản hồi cố vấn: {plan.advisor_note || "—"}</p>
          {onReview && plan.status === "PENDING" && (
            <button onClick={onReview}>Duyệt hoặc yêu cầu chỉnh sửa</button>
          )}
        </>
      )}
    </Modal>
  );
}

const advisedClassColumns = [
  { key: "code", label: "Mã lớp" },
  { key: "name", label: "Tên lớp hành chính" },
  { key: "major_name", label: "Ngành đào tạo" },
  { key: "student_count", label: "Sĩ số" },
];

export function Advising(props) {
  const classes = useData("/advising/classes", props.revision);
  const [selectedClassId, setSelectedClassId] = useState(null);
  const selectedClass = classes.data?.find((row) => row.id === selectedClassId);

  return (
    <>
      <div hidden={Boolean(selectedClass)}>
        <PageTitle
          title="Lớp hành chính phụ trách"
          description="Tra cứu các lớp được phân công và mở lớp để theo dõi sinh viên."
        />
        <State {...classes} />
        {classes.data?.length === 0 && !classes.loading && !classes.error && (
          <div className="table-card">
            <div className="empty">
              <h3>Bạn chưa được phân công lớp hành chính.</h3>
            </div>
          </div>
        )}
        {classes.data?.length > 0 && !classes.error && (
          <DataTable
            rows={classes.data}
            columns={advisedClassColumns}
            searchPlaceholder="Tìm mã lớp, tên lớp hoặc ngành..."
            exportName="lop-hanh-chinh-phu-trach"
            actions={(row) => action("Xem lớp", () => setSelectedClassId(row.id))}
          />
        )}
      </div>
      {selectedClass && (
        <AdvisingClassDetail
          key={selectedClass.id}
          {...props}
          assignedClass={selectedClass}
          onBack={() => setSelectedClassId(null)}
        />
      )}
    </>
  );
}

function AdvisingClassDetail({ assignedClass, onBack, ...props }) {
  const terms = useData("/advising/terms", props.revision);
  const [selectedTerm, setTerm] = useState("");
  const [tab, setTab] = useState("students");
  const term = terms.data?.find((row) => String(row.id) === selectedTerm)?.id
    ?? terms.data?.[0]?.id;

  return (
    <>
      <button type="button" className="back-button" onClick={onBack}>
        ← Quay lại danh sách lớp
      </button>
      <PageTitle
        title={assignedClass.name}
        description={[
          "Mã lớp " + assignedClass.code,
          assignedClass.major_name,
          assignedClass.student_count + " sinh viên",
        ].filter(Boolean).join(" · ")}
      />
      <State {...terms} />
      {!terms.error && terms.data?.length === 0 && (
        <p className="muted">Hệ thống chưa có học kỳ.</p>
      )}
      {!terms.error && term != null && (
        <>
          <div className="tabs">
            <Picker label="Học kỳ" value={term} rows={terms.data} onChange={setTerm} />
          </div>
          <Tabs
            labels={{
              students: "Sinh viên",
              warnings: "Cảnh báo học vụ",
              plans: "Duyệt kế hoạch",
              conduct: "Điểm rèn luyện",
            }}
            value={tab}
            onChange={setTab}
          />
          <AdvisingClass
            key={term}
            {...props}
            classId={assignedClass.id}
            term={term}
            tab={tab}
          />
        </>
      )}
    </>
  );
}

function AdvisingClass({ classId, term, tab, revision, refresh, notice }) {
  const result = useData(
    "/advising/classes/" + classId + byTerm(term),
    revision,
  );
  const [threshold, setThreshold] = useState("2");
  const [dialog, setDialog] = useState(null);
  const close = () => setDialog(null);
  const validThreshold = Number(threshold) >= 0.01 && Number(threshold) <= 4;
  const warningRows = result.data?.students.filter(
    (row) =>
      validThreshold && row.gpa != null && Number(row.gpa) < Number(threshold),
  );
  const save = async (url, method, body, message) => {
    await api(url, method, body);
    refresh();
    notice(message);
  };
  const studentPath = (operation) =>
    "/advising/students/" + dialog.row.id + "/" + operation + byTerm(term);
  return (
    <>
      <State {...result} />
      {result.data && !result.error && tab === "students" && (
        <DataTable
          rows={result.data.students}
          exportName="sinh-vien-lop-hanh-chinh"
          columns={[
            ...studentColumns,
            { key: "email", label: "Email" },
            {
              key: "status",
              label: "Trạng thái",
              render: (r) => <Badge value={r.status} />,
            },
            { key: "gpa", label: "GPA học kỳ" },
          ]}
        />
      )}
      {result.data && !result.error && tab === "warnings" && (
        <>
          <DataTable
            rows={warningRows}
            columns={[
              ...studentColumns,
              { key: "gpa", label: "GPA học kỳ" },
              { key: "warning_count", label: "Số cảnh báo" },
            ]}
            filters={
              <label>
                Ngưỡng GPA{" "}
                <input
                  type="number"
                  min="0.01"
                  max="4"
                  step="0.01"
                  value={threshold}
                  onChange={(e) => setThreshold(e.target.value)}
                />
              </label>
            }
            actions={(row) =>
              action("Gửi cảnh báo", () => setDialog({ kind: "warning", row }))
            }
          />
          <h3>Cảnh báo đã gửi</h3>
          <DataTable
            rows={result.data.warnings}
            columns={[...studentColumns, ...warningColumns]}
          />
        </>
      )}
      {result.data && !result.error && tab === "plans" && (
        <DataTable
          rows={result.data.plans}
          columns={[...studentColumns, ...planColumns]}
          actions={(row) =>
            action("Xem kế hoạch", () => setDialog({ kind: "plan", row }))
          }
        />
      )}
      {result.data && !result.error && tab === "conduct" && (
        <DataTable
          rows={result.data.students}
          columns={[
            ...studentColumns,
            { key: "score", label: "Điểm / 100" },
            {
              key: "confirmed",
              label: "Trạng thái",
              value: (r) =>
                r.score == null
                  ? "Chưa có"
                  : r.confirmed
                    ? "Đã xác nhận"
                    : "Bản nháp",
            },
            { key: "comment_text", label: "Nhận xét" },
          ]}
          actions={(row) =>
            action("Xét điểm", () => setDialog({ kind: "conduct", row }))
          }
        />
      )}
      {dialog?.kind === "warning" && (
        <Editor
          title={"Gửi cảnh báo cho " + dialog.row.full_name}
          description={
            "GPA học kỳ " +
            dialog.row.gpa +
            ", ngưỡng cảnh báo " +
            threshold +
            "."
          }
          fields={[
            {
              name: "message",
              label: "Nội dung",
              maxLength: 500,
              required: true,
            },
          ]}
          onClose={close}
          saveLabel="Gửi cảnh báo"
          onSave={(body) =>
            save(
              studentPath("warnings"),
              "POST",
              {
                ...body,
                threshold: Math.round(Number(threshold) * 100),
              },
              "Đã gửi cảnh báo học vụ.",
            )
          }
        />
      )}
      {dialog?.kind === "plan" && (
        <PlanDetails
          path={"/advising/plans/" + dialog.row.id}
          plan={dialog.row}
          revision={revision}
          onClose={close}
          onReview={() => setDialog({ ...dialog, kind: "review" })}
        />
      )}
      {dialog?.kind === "review" && (
        <Editor
          title={"Duyệt kế hoạch của " + dialog.row.full_name}
          fields={[
            {
              name: "status",
              label: "Kết quả",
              options: options(["APPROVED", "REJECTED"]),
              required: true,
            },
            {
              ...noteField,
              label: "Phản hồi (bắt buộc khi yêu cầu chỉnh sửa)",
            },
          ]}
          onClose={close}
          onSave={(body) =>
            save(
              "/advising/plans/" + dialog.row.id,
              "PUT",
              body,
              "Đã cập nhật kế hoạch.",
            )
          }
        />
      )}
      {dialog?.kind === "conduct" && (
        <Editor
          title={"Điểm rèn luyện của " + dialog.row.full_name}
          initial={{
            score: dialog.row.score,
            note: dialog.row.comment_text,
            status: dialog.row.confirmed ? "CONFIRMED" : "DRAFT",
          }}
          fields={[
            {
              name: "score",
              label: "Điểm / 100",
              type: "number",
              min: 0,
              max: 100,
              required: true,
            },
            { ...noteField, label: "Nhận xét" },
            {
              name: "status",
              label: "Kết quả",
              options: [
                { value: "DRAFT", label: "Lưu bản nháp" },
                { value: "CONFIRMED", label: "Xác nhận cho sinh viên xem" },
              ],
            },
          ]}
          onClose={close}
          onSave={(body) =>
            save(studentPath("conduct"), "PUT", body, "Đã lưu điểm rèn luyện.")
          }
        />
      )}
    </>
  );
}

export function StudentSupport(props) {
  const terms = useData("/student-support/terms", props.revision);
  const [selected, setSelected] = useState("");
  const term = selected || terms.data?.[0]?.id;
  return (
    <>
      <PageTitle
        title="Hỗ trợ học tập"
        description="Gửi kế hoạch và xem phản hồi, cảnh báo học vụ, điểm rèn luyện theo học kỳ."
      />
      <State {...terms} />
      {terms.data?.length === 0 && (
        <p className="muted">Hệ thống chưa có học kỳ.</p>
      )}
      {term && (
        <>
          <Picker
            label="Học kỳ"
            value={term}
            rows={terms.data}
            onChange={setSelected}
          />
          <StudentTerm key={term} term={term} {...props} />
        </>
      )}
    </>
  );
}

function StudentTerm({ term, revision, refresh, notice }) {
  const result = useData("/student-support" + byTerm(term), revision);
  const [tab, setTab] = useState("plans");
  const [dialog, setDialog] = useState("");
  const plan = result.data?.plans[0];
  return (
    <>
      <Tabs
        labels={{
          plans: "Kế hoạch học tập",
          warnings: "Cảnh báo học vụ",
          conduct: "Điểm rèn luyện",
        }}
        value={tab}
        onChange={setTab}
      />
      <State {...result} />
      {result.data && !result.error && tab === "plans" && (
        <>
          {plan && (
            <DataTable
              rows={[plan]}
              columns={planColumns}
              actions={() =>
                action("Xem kế hoạch đã gửi", () => setDialog("details"))
              }
            />
          )}
          <h3>Học phần đang đăng ký</h3>
          <DataTable rows={result.data.sections} columns={subjectColumns} />
          {result.data.sections.length > 0 &&
            (!plan || plan.status === "REJECTED") && (
              <button onClick={() => setDialog("submit")}>
                {plan ? "Gửi lại kế hoạch" : "Gửi kế hoạch"}
              </button>
            )}
        </>
      )}
      {result.data && !result.error && tab === "warnings" && (
        <DataTable rows={result.data.warnings} columns={warningColumns} />
      )}
      {result.data && !result.error && tab === "conduct" && (
        <DataTable
          rows={result.data.conduct}
          columns={[
            { key: "score", label: "Điểm / 100" },
            { key: "comment_text", label: "Nhận xét" },
            { key: "updated_at", label: "Cập nhật" },
          ]}
        />
      )}
      {dialog === "details" && (
        <PlanDetails
          path={"/student-support/plans/" + plan.id}
          plan={plan}
          revision={revision}
          onClose={() => setDialog("")}
        />
      )}
      {dialog === "submit" && (
        <Editor
          title="Gửi kế hoạch học tập"
          description="Hệ thống gửi danh sách học phần đang đăng ký trong học kỳ này cho cố vấn."
          fields={[noteField]}
          initial={{ note: plan?.student_note }}
          saveLabel="Gửi kế hoạch"
          onClose={() => setDialog("")}
          onSave={async (body) => {
            await api("/student-support/plans" + byTerm(term), "POST", body);
            refresh();
            notice("Đã gửi kế hoạch cho cố vấn.");
          }}
        />
      )}
    </>
  );
}

export function AttendancePage({ section, revision, refresh, notice, onBack }) {
  const result = useData("/attendance/sections/" + section.id, revision);
  const [creating, setCreating] = useState(false);
  const [session, setSession] = useState(null);
  const [periods, setPeriods] = useState(null);
  const [tab, setTab] = useState("sessions");
  const periodField = { name: "period_count", label: "Số tiết của buổi", type: "number",
    min: 1, max: 20, required: true };
  return (
    <>
      <PageTitle
        title={"Điểm danh · " + section.code}
        description={section.subject_name}
      >
        <button className="secondary" onClick={onBack}>
          Về lớp phụ trách
        </button>
        {tab === "sessions" && <button onClick={() => setCreating(true)}>+ Tạo buổi học</button>}
      </PageTitle>
      <Tabs labels={{ sessions: "Buổi điểm danh", summary: "Tổng hợp chuyên cần" }} value={tab} onChange={setTab} />
      {tab === "summary" ? (
        <AttendanceSummary section={section} revision={revision} refresh={refresh} notice={notice} />
      ) : <>
      <State {...result} />
      {result.data && !result.error && (
        <DataTable
          rows={result.data}
          columns={[
            { key: "session_date", label: "Ngày học" },
            { key: "slot", label: "Tiết bắt đầu" },
            { key: "period_count", label: "Số tiết" },
            { key: "student_count", label: "Sĩ số" },
            { key: "present_count", label: "Có mặt" },
            { key: "unmarked_count", label: "Chưa điểm danh" },
          ]}
          actions={(row) => <>
            {action("Điểm danh", () => setSession(row))}
            {action("Sửa số tiết", () => setPeriods(row))}
          </>}
        />
      )}
      {creating && (
        <Editor
          title="Tạo buổi học"
          fields={[
            {
              name: "session_date",
              label: "Ngày học",
              type: "date",
              required: true,
            },
            {
              name: "slot",
              label: "Tiết bắt đầu",
              type: "number",
              min: 1,
              max: 20,
              default: 1,
              required: true,
            },
            { ...periodField, default: 1 },
          ]}
          onClose={() => setCreating(false)}
          onSave={async (body) => {
            const { id } = await api(
              "/attendance/sections/" + section.id,
              "POST",
              body,
            );
            setSession({ id, ...body });
            refresh();
          }}
        />
      )}
      {periods && <Editor title="Cập nhật số tiết" initial={periods} fields={[periodField]}
        onClose={() => setPeriods(null)}
        onSave={async (body) => {
          await api("/attendance/sessions/" + periods.id + "/periods", "PUT", body);
          refresh();
          notice("Đã cập nhật số tiết.");
        }} />}
      </>}
      {session && (
        <AttendanceSession
          key={session.id}
          session={session}
          revision={revision}
          onClose={() => setSession(null)}
          onSaved={() => {
            refresh();
            notice("Đã lưu điểm danh.");
          }}
        />
      )}
    </>
  );
}

function AttendanceSession({ session, revision, onClose, onSaved }) {
  const path = "/attendance/sessions/" + session.id;
  const result = useData(path, revision);
  return (
    <Modal
      title={"Điểm danh ngày " + session.session_date}
      description={"Tiết bắt đầu: " + session.slot}
      onClose={onClose}
    >
      <State {...result} />
      {result.data && !result.error && (
        <AttendanceForm
          initial={result.data}
          onSave={async (entries) => {
            await api(path, "PUT", entries);
            onSaved();
            onClose();
          }}
        />
      )}
    </Modal>
  );
}

function AttendanceForm({ initial, onSave }) {
  const [entries, setEntries] = useState(initial);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const statuses = ["PRESENT", "ABSENT", "EXCUSED"];
  const change = (id, status) =>
    setEntries((rows) =>
      rows.map((row) => (row.enrollment_id === id ? { ...row, status } : row)),
    );
  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setError("");
    setBusy(true);
    try {
      await onSave(
        entries.map(({ enrollment_id, status }) => ({ enrollment_id, status })),
      );
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <form onSubmit={submit}>
      <State error={error} />
      <DataTable
        rows={entries}
        columns={[
          ...studentColumns,
          {
            key: "status",
            label: "Trạng thái",
            render: (row) => (
              <select
                aria-label={"Điểm danh " + row.full_name}
                value={row.status}
                disabled={busy}
                onChange={(event) =>
                  change(row.enrollment_id, event.target.value)
                }
              >
                <option value="UNMARKED" disabled>
                  Chưa điểm danh
                </option>
                {statuses.map((status) => (
                  <option key={status} value={status}>
                    {labels[status]}
                  </option>
                ))}
              </select>
            ),
          },
        ]}
      />
      <div className="modal-footer">
        <button
          type="button"
          className="secondary"
          disabled={busy}
          onClick={() =>
            setEntries((rows) =>
              rows.map((row) =>
                row.status === "UNMARKED" ? { ...row, status: "PRESENT" } : row,
              ),
            )
          }
        >
          Đánh dấu dòng còn trống là có mặt
        </button>
        <button
          disabled={busy || entries.some((row) => row.status === "UNMARKED")}
        >
          {busy ? "Đang lưu…" : "Lưu điểm danh"}
        </button>
      </div>
    </form>
  );
}
