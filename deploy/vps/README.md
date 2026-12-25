# Triển khai tự động lên VPS

Đẩy thay đổi lên nhánh `codex/vps-release-2026-12-24` để GitHub Actions chạy các kiểm thử của sổ theo dõi, chấm điểm và thư viện, đóng gói ứng dụng rồi phát hành `app.jar` cùng mã SHA-256. VPS kiểm tra nhánh này khoảng mỗi 75 giây và chỉ cài bản phát hành khớp commit mới nhất. Những nhánh khác có thể dùng để chuẩn bị và rà soát thay đổi. Chỉ cấp quyền ghi nhánh phát hành cho người được phép triển khai.

Máy chủ cần `git`, `curl`, `python3`, `flock`, `mysqldump`, `gzip` và quyền kết nối GitHub qua HTTPS. Tác vụ không cần mật khẩu SSH hay token GitHub. Kịch bản và các unit được cài bởi quản trị viên VPS. Khi sửa các tệp dưới đây, quản trị viên cài lại bản đã kiểm tra.

```sh
sudo install -m 0755 github-release-pull.sh /usr/local/sbin/webtn-github-release-pull
sudo install -m 0644 webtn-github-release.service webtn-github-release.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now webtn-github-release.timer
```

Kiểm tra hoạt động bằng `systemctl list-timers webtn-github-release.timer` và `journalctl -u webtn-github-release.service`. Có thể dừng triển khai tự động bằng `systemctl disable --now webtn-github-release.timer`.

Trước mỗi lần cập nhật, VPS giữ JAR và một bản sao cơ sở dữ liệu ở `/var/lib/webtn-github-release/backup`. Nếu kiểm tra sau khởi động thất bại, VPS khôi phục JAR và chờ commit mới. Bản sao cơ sở dữ liệu được giữ để xử lý thủ công khi cần, vì tự động nạp lại bản sao có thể ghi đè thay đổi phát sinh trong lúc triển khai.
