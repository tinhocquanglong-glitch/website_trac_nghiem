# Triển khai tự động lên VPS

Đẩy thay đổi lên nhánh `codex/vps-release-2026-12-24` bằng tài khoản GitHub được cấu hình trên VPS. GitHub Actions chạy các kiểm thử của sổ theo dõi, chấm điểm và thư viện, đóng gói ứng dụng rồi phát hành `app.jar` cùng mã SHA-256 và chứng thực nguồn gốc. VPS kiểm tra nhánh này khoảng mỗi 75 giây và chỉ cài bản khớp commit mới nhất sau khi xác minh tài khoản đẩy, kết quả kiểm thử và chữ ký chứng thực.

Máy chủ cần `git`, `curl`, `python3`, `flock`, `mysqldump`, `gzip`, GitHub CLI có lệnh `gh attestation verify` và quyền kết nối HTTPS tới GitHub và Sigstore. Tác vụ không cần mật khẩu SSH hay token GitHub. Cài nhị phân GitHub CLI đã xác minh tại `/usr/local/lib/webtn-github-release/gh`. Quản trị viên tạo tệp `/etc/webtn-github-release.conf` với nội dung `WEBTN_RELEASE_ACTOR=<tài khoản được phép đẩy bản phát hành>` và cài các tệp dưới đây.

```sh
sudo install -m 0755 github-release-pull.sh /usr/local/sbin/webtn-github-release-pull
sudo install -m 0644 webtn-github-release.service webtn-github-release.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now webtn-github-release.timer
```

Kiểm tra hoạt động bằng `systemctl list-timers webtn-github-release.timer` và `journalctl -u webtn-github-release.service`. Có thể dừng triển khai tự động bằng `systemctl disable --now webtn-github-release.timer`.

Trước mỗi lần cập nhật, VPS giữ JAR và một bản sao cơ sở dữ liệu ở `/var/lib/webtn-github-release/backup`. Nếu kiểm tra sau khởi động thất bại, VPS khôi phục JAR và chờ commit mới. Bản sao cơ sở dữ liệu được giữ để xử lý thủ công khi cần, vì tự động nạp lại bản sao có thể ghi đè thay đổi phát sinh trong lúc triển khai.
