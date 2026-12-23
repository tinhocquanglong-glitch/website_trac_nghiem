# Phương án chia sẻ tài liệu theo môn, lớp và khối

## Kết quả cần đạt

Giáo viên đăng PDF, Word hoặc PowerPoint từ mục **Tài liệu**, theo môn được phân công. Học sinh nhìn thấy tài liệu đúng phạm vi, xem được ngay trên web và tải được tệp gốc. Khi tài liệu mới được đăng cho lớp hoặc khối, học sinh thuộc phạm vi nhận một thông báo trong web dẫn đến trang chi tiết tài liệu.

### Luồng tạo và quản lý thống nhất

- Giáo viên mở **Thư viện tài liệu** để tạo, sửa, xem và quản lý trạng thái. Các bài viết đã có xuất hiện cùng thư viện và giữ đường dẫn chi tiết.
- Cùng một form hỗ trợ soạn nội dung, đính kèm tệp hoặc kết hợp cả hai. Tệp chọn trong form được lưu vào bản nháp để chuẩn bị bản xem. Giáo viên kiểm tra bản xem ngay trong form rồi quyết định lưu nháp hay đăng.
- Học sinh chỉ đọc được tài liệu đã đăng trong phạm vi được cấp. Nút tải ghi định dạng và trả tệp gốc. Bản PDF tạo từ Word và PowerPoint được dùng để xem trực tiếp.
- Sau khi ẩn, giáo viên có thể hoàn tác hoặc khôi phục từ tab **Đã ẩn**. Khôi phục tài liệu từng đăng giữ thời điểm đăng ban đầu và không tạo thông báo mới. Bản nháp được khôi phục về luồng soạn thảo.

## Quyền đăng và quyền xem

| Phạm vi | Giáo viên được đăng khi | Học sinh được xem khi | Thông báo |
| --- | --- | --- | --- |
| Tự do trong trường | Có phân công dạy môn đã chọn tại trường | Có tài khoản học sinh đang hoạt động thuộc trường, kể cả khi chưa vào lớp hoặc không học môn đó | Không gửi |
| Một hoặc nhiều lớp | Được phân công đúng môn ở từng lớp đã chọn trong cùng trường và năm học | Đang thuộc một trong các lớp đã chọn | Gửi cho học sinh đang thuộc các lớp đó khi đăng |
| Cả khối | Được phân công đúng môn ở mọi lớp đang hoạt động của khối trong trường và năm học đã chọn | Đang thuộc khối đó, đúng trường và năm học | Gửi cho học sinh đang thuộc khối khi đăng |

- Dùng `ClassSubjectAssignment` làm nguồn phân công và `StudentTrackingClass` làm nguồn lớp, khối và năm học. Với học sinh đã có lớp, lấy trường theo lớp. Với học sinh chưa có lớp, lấy trường theo tài khoản để xét quyền xem tài liệu tự do.
- Form chỉ hiện các môn, lớp và khối hợp lệ. Máy chủ kiểm tra lại phân công và phạm vi trước khi công bố. Đăng cả khối cần ít nhất một lớp đang hoạt động và mọi lớp của khối phải có cùng giáo viên dạy môn đã chọn.
- Ví dụ giáo viên dạy Toán 8A và 8B, còn 8C do giáo viên khác dạy, thì có thể chọn 8A và 8B trong cùng lượt đăng. Nếu cả ba lớp đều do giáo viên đó dạy Toán, phạm vi **Cả khối 8** mới khả dụng.
- Dùng chung quy tắc quyền xem cho danh sách, trang chi tiết, bản xem PDF, tải tệp gốc và liên kết thông báo. Kiểm tra theo lớp hiện tại của học sinh mỗi lần truy cập. Tài liệu theo khối dùng trường, khối và năm học đã ghi lúc đăng.

## Luồng sử dụng

1. **Giáo viên** mở **Tài liệu → Đăng tài liệu**, nhập tiêu đề, mô tả tùy chọn, chọn môn, phạm vi và tệp. Với phạm vi theo lớp, chọn một hoặc nhiều lớp. Với phạm vi cả khối, chọn khối và năm học hợp lệ.
2. Khi chọn tệp, form lưu bản nháp và chuẩn bị bản xem. Giáo viên có thể đóng form rồi tiếp tục từ tab **Bản nháp**. Khi nội dung và bản xem đã sẵn sàng, nút **Đăng tài liệu** kiểm tra lại phạm vi và công bố. Nếu lỗi, giáo viên có thể thử lại hoặc chọn tệp khác.
3. **Học sinh** mở **Tài liệu**, lọc theo môn và phạm vi **Lớp của em**, **Khối của em**, **Tự do trong trường**. Danh sách xếp tài liệu mới trước, hiển thị môn, phạm vi, giáo viên và ngày đăng. Trang chi tiết có **Xem trực tiếp** và **Tải tệp gốc**.
4. Thông báo có tên tài liệu, môn, người đăng và liên kết chi tiết. Học sinh mới chuyển vào lớp có thể xem tài liệu đã đăng nếu hiện có quyền. Thông báo được tính theo học sinh đủ điều kiện tại thời điểm công bố.

## Dữ liệu, tệp và thông báo

- **Dữ liệu.** Thêm dữ liệu tài liệu chia sẻ và các lớp đích, nối với trường, môn và người đăng hiện tại. Mỗi bản đăng lưu tiêu đề, mô tả, phạm vi, khối và năm học khi áp dụng, trạng thái xử lý, tên tệp gốc, vị trí lưu tệp và thời điểm công bố. Thư viện tài liệu chia sẻ vào cùng mục **Tài liệu**. Bài viết từ mô hình `Document` và học liệu gắn với từng bài học tiếp tục dùng dữ liệu riêng. Tránh tự gán phạm vi cho dữ liệu cũ thiếu thông tin.
- **Bản xem.** PDF dùng chính tệp đã kiểm tra. Word (`.doc`, `.docx`) và PowerPoint (`.ppt`, `.pptx`) được chuyển một lần sang PDF bằng LibreOffice trên máy chủ. Trình xem hiển thị bản PDF, nút tải trả đúng tệp gốc. Bản xem PowerPoint trình bày nội dung slide tĩnh. Chuyển động và video nhúng được xem trong tệp gốc bằng phần mềm phù hợp. [Tài liệu chuyển đổi của LibreOffice](https://help.libreoffice.org/latest/en-US/text/shared/guide/convertfilters.html)
- **Lưu và chuyển đổi.** Tệp gốc, bản xem và tệp tạm nằm ngoài thư mục phục vụ công khai. Ứng dụng trả tệp qua phiên đăng nhập sau khi kiểm tra quyền. Kiểm tra định dạng thực tế trước khi xử lý, giới hạn dung lượng và từ chối tệp lỗi hoặc khóa bằng mật khẩu. Chạy chuyển đổi nền trong môi trường tách biệt, tắt macro và mạng, giới hạn thời gian và tài nguyên. Triển khai kèm bộ chuyển đổi và volume bền vững cho tệp gốc và bản xem. Kiểm tra lại sau khi khởi động lại ứng dụng.
- **Thông báo.** Dùng chung khu vực thông báo hiện tại và bổ sung thông báo loại tài liệu. Mở rộng dữ liệu để mỗi thông báo trỏ đến đúng một loại nội dung, giữ được thông báo đề thi hiện có và bảo đảm duy nhất theo cặp học sinh–tài liệu. Công bố tài liệu và lưu thông báo cùng giao dịch. Sử dụng cùng quy tắc trường, lớp, khối và năm học để chọn người nhận và xác thực khi mở thông báo.
- **Xử lý lỗi.** Tệp chỉ xuất hiện với học sinh sau khi bản xem sẵn sàng. Tác vụ xử lý dở có thể chạy lại, giữ nguyên kết quả đã công bố và tránh sinh thông báo trùng. Sau khi tài liệu được ẩn, các liên kết cũ phải kiểm tra lại quyền và trạng thái.

## Mặc định đề xuất cho bản đầu

- Một tệp gốc cho mỗi tài liệu. Giáo viên có thể chọn nhiều lớp cho một lần đăng.
- Giới hạn đề xuất **50 MB/tệp**, đặt trong cấu hình riêng của tính năng. Kiểm tra giới hạn của ứng dụng và cấu hình triển khai khi nghiệm thu.
- Tác giả được sửa tiêu đề, mô tả và ẩn tài liệu của mình. Khi cần đổi tệp gốc, môn hoặc nhóm nhận sau lúc đăng, tác giả đăng bản mới. Sửa tiêu đề hoặc mô tả không tạo thông báo mới.
- Phạm vi cả khối được xác lập theo phân công tại lúc công bố và áp dụng cho khối trong năm học đã chọn. Thay đổi phân công về sau chỉ ảnh hưởng quyền đăng tài liệu mới. Quyền xem tài liệu đã đăng phụ thuộc trường và lớp hiện tại của học sinh.

## Thứ tự thực hiện và nghiệm thu

Các hạng mục và điều kiện kiểm tra nằm trong [checklist triển khai](teacher-document-sharing-todo.md). Bắt đầu bằng kiểm tra khả năng chuyển đổi trên môi trường chạy thật, sau đó hoàn thành từng luồng PDF theo phạm vi, Word và PowerPoint, thông báo, rồi kiểm tra hồi quy khi triển khai.

Phương án này dựa trên việc đối chiếu mã hiện tại ở `HomeController`, `ClassSubjectAssignmentRepository`, `StudentTrackingClassRepository`, `UserRepository`, `Notification`, cùng Dockerfile và Compose. Codebase Memory mất kết nối ở lần rà soát này. Bộ chuyển đổi và lưu trữ bền vững cần được kiểm chứng ở bước triển khai.
