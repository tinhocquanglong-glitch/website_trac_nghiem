# Checklist triển khai tài liệu chia sẻ

Triển khai theo [phương án đã duyệt](teacher-document-sharing-plan.md).

## 1. Kiểm tra chuyển đổi trên môi trường chạy

- [x] Thử chuyển `.doc`, `.docx`, `.ppt`, `.pptx` bằng image LibreOffice dùng để triển khai. Kiểm tra bản xem chứa nội dung tiếng Việt của tệp mẫu và tệp tải về khớp bản gốc.
- [ ] Khi chuẩn bị dữ liệu thật, kiểm tra thêm các biểu mẫu dùng font riêng, công thức, ảnh và tệp nặng. Đánh giá thông báo lỗi khi chuyển đổi quá thời gian trên máy triển khai.

## 2. Đăng, xem và tải PDF cho các lớp được chọn

- [x] Cho phép giáo viên chọn đúng môn và một hoặc nhiều lớp được phân công. Đăng PDF, lưu tệp riêng và hiện trên trang Tài liệu của học sinh có quyền. Dùng chung quy tắc từ danh sách đến khi trả tệp.
- Kiểm tra giáo viên được phân công Toán 8A, 8B chỉ có thể đăng Toán cho hai lớp đó. Học sinh 8C, trường khác và người chưa đăng nhập bị từ chối khi mở chi tiết, bản xem hoặc tệp tải. Thử cả trường hợp học sinh chuyển sang lớp ngoài phạm vi.

## 3. Mở rộng phạm vi cả khối và tự do trong trường

- [x] Bổ sung cả khối theo năm học, tài liệu tự do theo trường và bộ lọc môn, phạm vi cho học sinh.
- Kiểm tra từ chối cả khối khi thiếu phân công một lớp đang hoạt động, khối rỗng, khác năm học hoặc khác trường. Tài liệu tự do đọc được bởi học sinh trong trường chưa có lớp hoặc không học môn đó. Tài khoản trường khác không tìm, xem hoặc tải được.

## 4. Xem Word và PowerPoint trong web

- [x] Tích hợp xử lý nền, trạng thái đang chuẩn bị, đã đăng và lỗi. Cung cấp bản xem PDF và nguyên bản để tải. Chặn công bố khi việc chuyển đổi thất bại hoặc giáo viên đã mất quyền đăng trong lúc chờ xử lý.
- Kiểm tra toàn bộ năm định dạng. Tệp sai định dạng, vượt giới hạn hoặc lỗi chuyển đổi không xuất hiện với học sinh. Chạy lại tác vụ sau lỗi hoặc khởi động lại để kiểm tra trạng thái và bản xem vẫn nhất quán.

## 5. Thông báo khi công bố theo lớp hoặc khối

- [x] Hiển thị thông báo tài liệu trong web, mở đúng trang chi tiết, chống trùng khi xử lý lại và giữ hoạt động của thông báo đề thi.
- Kiểm tra lớp và khối nhận đúng người, tách theo trường và năm học. Tài liệu tự do, tệp lỗi và sửa mô tả không tạo thông báo. Kiểm tra liên kết khi học sinh đổi lớp hoặc tác giả ẩn tài liệu.

## 6. Kiểm tra trước khi triển khai

- [x] Chạy test liên quan và Maven package. Kiểm tra luồng trên ứng dụng local và MySQL riêng, gồm phân quyền theo lớp, khối, năm học, trường, link trực tiếp, đổi lớp, ẩn tài liệu và thông báo. Trên Chrome đã kiểm tra form đăng, thông báo, bản xem và tải tệp gốc ở giao diện học sinh trên màn hình nhỏ.
- [ ] Mở lại kiểm thử toàn dự án trước khi triển khai rộng. Lần chạy toàn bộ trên MySQL kiểm thử có 288 test, 8 assertion thất bại và 2 lỗi ở các phần đề thi, giáo án, thống kê, sổ theo dõi và MVC.
- [ ] Kiểm tra thư mục lưu tệp sau khi tạo lại container và quy trình sao lưu cả cơ sở dữ liệu lẫn tệp. Kiểm tra khi người chưa đăng nhập hoặc tài khoản ngoài phạm vi mở liên kết trực tiếp.
