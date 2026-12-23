# website_trac_nghiem

## Chon moi truong chay

Ung dung co ba Spring profile: `local`, `docker` va `deploy`. Neu khong khai
bao `SPRING_PROFILES_ACTIVE`, profile `local` se duoc su dung.

### Local

Yeu cau JDK 17, MySQL o cong `3306` va database `web_tn_v1`.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:DB_PASSWORD = 'mat-khau-mysql-cua-ban'
.\mvnw.cmd spring-boot:run
```

### Docker Compose

Chay ca ung dung va MySQL:

```powershell
docker compose up --build
```

Hoac chi chay MySQL bang Docker, sau do chay ung dung tu IDE/terminal voi
profile `docker`:

```powershell
docker compose up -d mysql
$env:SPRING_PROFILES_ACTIVE = 'docker'
.\mvnw.cmd spring-boot:run
```

MySQL Docker duoc mo tai `localhost:3307`. Mat khau mac dinh la `root`; co the
ghi de bang bien `MYSQL_ROOT_PASSWORD` truoc khi chay Compose.

### Deploy

Dat `SPRING_PROFILES_ACTIVE=deploy` cung cac bien `MYSQLHOST`, `MYSQLPORT`,
`MYSQLDATABASE`, `MYSQLUSER` va `MYSQLPASSWORD` tren he thong trien khai.

Ung dung mo tai http://localhost:8095/ khi chay local hoac Docker Compose.

## Tài liệu chia sẻ

Docker Compose chạy ứng dụng cùng dịch vụ `document-converter`. Dịch vụ chuyển Word và PowerPoint sang PDF trong container tách mạng. PDF tải lên dùng ngay làm bản xem. Cả hai đường dẫn xem và tải đều qua kiểm tra quyền trên ứng dụng.

Sao lưu cơ sở dữ liệu MySQL và volume `shared_document_files` cùng nhau. Volume `document_conversion` chỉ chứa tệp đang chờ chuyển đổi. Nếu triển khai ngoài Compose, cấu hình `APP_SHARED_DOCUMENTS_STORAGE` tới thư mục riêng bền vững và `APP_SHARED_DOCUMENTS_SPOOL` tới thư mục công việc dùng chung với container chuyển đổi. Cấu hình `APP_SHARED_DOCUMENTS_SPOOL_GROUP=10001` trên Linux khi dùng UID/GID mặc định của container. Giữ thư mục công việc ngoài đường dẫn tệp tĩnh của máy chủ web.

Giới hạn riêng của tính năng có thể đổi bằng `APP_SHARED_DOCUMENTS_MAX_BYTES`, mặc định là `52428800` byte. Khi chạy Java riêng trong môi trường local, Word và PowerPoint cần một dịch vụ chuyển đổi dùng chung thư mục công việc. Chạy toàn bộ bằng Docker Compose là cách thiết lập đủ các thành phần.
