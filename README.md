# Xây dựng ứng dụng web quản lý sinh viên

Ứng dụng web phục vụ đề tài Thực tập cơ sở ngành của Nhóm 10 tại Đại học Công nghiệp Hà Nội. Hệ thống hỗ trợ quản lý hồ sơ, tổ chức lớp học phần, theo dõi kết quả học tập và hỗ trợ sinh viên theo bốn vai trò: **quản trị viên, giảng viên, sinh viên và cố vấn học tập**.

## Chạy thử trên Windows

Yêu cầu **JDK 21** và **Node.js 22**. Có thể kiểm tra cài đặt bằng `java -version` và `node -v` trong terminal.

1. Clone repo hoặc chọn **Code → Download ZIP**, sau đó mở thư mục dự án chứa `BUILD-LAI.cmd`.
2. Chạy **`BUILD-LAI.cmd`**. Script biên dịch giao diện, chạy kiểm thử backend và tạo tệp `release/student-manager-2.0.0.jar`. Lần build đầu cần kết nối Internet để tải thư viện.
3. Khi build thành công, chạy **`CHAY-UNG-DUNG.cmd`** rồi mở [http://localhost:8081](http://localhost:8081). Giữ cửa sổ chạy ứng dụng mở trong lúc sử dụng.

Nếu đã có tệp JAR của bản demo tương ứng, có thể bắt đầu từ bước 3. Sau khi sửa mã nguồn, dừng ứng dụng và chạy lại bước 2 để tạo JAR mới.

Chế độ demo dùng H2 và lưu dữ liệu tại `backend/data/`. Script chạy Windows bật bộ dữ liệu mở rộng. Ứng dụng tạo dữ liệu mẫu khi bảng tài khoản còn trống. Để xem bộ dữ liệu đầy đủ khi đang có dữ liệu demo cũ, có thể chạy bản mới trong một thư mục riêng.

## Tài khoản demo

Bộ dữ liệu mở rộng gồm **110 tài khoản mẫu**, **8 lớp hành chính**, **56 lớp học phần** và **3 học kỳ**. Các tài khoản dưới đây dùng trong môi trường demo.

| Vai trò | Tên đăng nhập | Mật khẩu demo |
| --- | --- | --- |
| Quản trị viên | `admin`, `admin02` | `Admin@2026Demo` |
| Giảng viên | `gv001` đến `gv008` | `Teacher@2026Demo` |
| Sinh viên | `sv001` đến `sv096` | `Student@2026Demo` |
| Cố vấn học tập | `cv001` đến `cv004` | `Advisor@2026Demo` |

**Gợi ý trải nghiệm**

- **`admin`** mở **Thống kê → Kết quả học tập** rồi chọn **Học kỳ 1 · 2026–2027** để xem phân bố điểm và tỷ lệ đạt, trượt.
- **`gv001`** mở **Lớp phụ trách**. Lớp `JAVA-2601` có dữ liệu điểm danh. Lớp `CSDL-2601` có bảng điểm đang nhập.
- **`sv001`** mở **Kết quả học tập** để xem điểm đã công bố. **`sv002`** có cảnh báo trong mục **Hỗ trợ học tập**.
- **`cv001`** mở **Lớp hành chính phụ trách** rồi chọn `K18KTPM01` để xem sinh viên, cảnh báo, kế hoạch học tập và điểm rèn luyện.

## Chức năng theo vai trò

| Vai trò | Chức năng chính |
| --- | --- |
| Quản trị viên | Quản lý hồ sơ và tài khoản. Quản lý khoa, ngành, lớp hành chính, môn học, học kỳ và lớp học phần. Phân công cố vấn, quản lý đăng ký, quản lý bảng điểm, xem thống kê và nhật ký thao tác. |
| Giảng viên | Xem lớp học phần được phân công, điểm danh, nhập và cập nhật điểm, chốt và công bố bảng điểm, xuất bảng điểm lớp. |
| Sinh viên | Đăng ký hoặc hủy đăng ký học phần theo điều kiện, xem kết quả đã công bố, tra cứu GPA và tín chỉ, gửi kế hoạch học tập, xem cảnh báo và điểm rèn luyện đã xác nhận. |
| Cố vấn học tập | Xem danh sách sinh viên thuộc lớp phụ trách, theo dõi GPA học kỳ, gửi cảnh báo, duyệt hoặc yêu cầu chỉnh sửa kế hoạch học tập và xác nhận điểm rèn luyện. |

Người dùng có thể đăng nhập, đăng xuất, đổi mật khẩu và xem thông tin tài khoản. Quyền thao tác được kiểm tra ở máy chủ.

### Tra cứu bảng điểm và thống kê

- **Bảng điểm sinh viên** hỗ trợ tìm theo mã hoặc họ tên, lọc theo lớp hành chính và áp dụng điều kiện GPA học kỳ hoặc GPA tích lũy.
- **Thống kê** tổng hợp số lượng sinh viên theo khoa, ngành, lớp hành chính và trạng thái học tập. Quản trị viên có thể xem phân bố điểm chữ, tỷ lệ đạt và trượt học phần, phân bố GPA, cảnh báo học vụ và điểm rèn luyện đã xác nhận.
- Kết quả học tập và tỷ lệ đạt, trượt sử dụng các lượt đăng ký còn hiệu lực có điểm đã công bố. Thang điểm chữ của đề tài gồm **A, B, C, D, F**.

## Công nghệ và cấu trúc mã nguồn

| Thành phần | Công nghệ và đường dẫn |
| --- | --- |
| Giao diện | React 19, JavaScript và Vite 6 trong `frontend/` |
| Máy chủ | Java, Spring Boot 3.5, Spring Security và Spring JDBC trong `backend/` |
| Cơ sở dữ liệu | H2 cho demo, MySQL cho cấu hình MySQL và Render. Các migration Flyway nằm trong `backend/src/main/resources/db/migration/`. |
| Build và kiểm thử | npm cho giao diện. Maven Wrapper, Spring Boot Test và Spring Security Test cho backend. |
| Đóng gói và triển khai | `Dockerfile`, `render.yaml` và script trong `deploy/` |

## Phát triển và kiểm thử

Mở hai terminal tại thư mục gốc. Trong terminal thứ nhất, chạy backend:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Trong terminal thứ hai, chạy frontend:

```powershell
cd frontend
npm ci
npm run dev
```

Mở [http://127.0.0.1:5173](http://127.0.0.1:5173). Vite chuyển các yêu cầu `/api` tới backend ở cổng `8080`.

Chạy `.\mvnw.cmd clean verify` tại `backend/` để kiểm thử backend hoặc `npm run build` tại `frontend/` để kiểm tra bản build giao diện. Trên Linux và macOS có thể dùng `./mvnw` cho backend và `sh build.sh` tại thư mục gốc để tạo JAR hoàn chỉnh.

## Triển khai và tài liệu

Dự án có cấu hình chạy giao diện và máy chủ trong cùng một dịch vụ Docker trên Render. Profile `render` sử dụng MySQL, đọc cấu hình kết nối từ biến môi trường và cần tệp chứng chỉ CA `mysql-ca.pem`. Tài khoản quản trị của môi trường triển khai được thiết lập bằng cấu hình riêng.

- [Hướng dẫn sử dụng](docs/HUONG-DAN.md)
- [Chức năng và quy tắc nghiệp vụ](docs/CHUC-NANG-VA-QUY-TAC.md)
- [Tài liệu API](docs/API.md)
- [Kịch bản kiểm thử](docs/KIEM-THU.md)
- [Hướng dẫn triển khai trên Render](docs/TRIEN-KHAI-RENDER.md)

Các nghiệp vụ quản lý khung chương trình, kiểm tra môn tiên quyết, phát hiện trùng lịch và xét tốt nghiệp tự động thuộc hướng mở rộng của đề tài.
