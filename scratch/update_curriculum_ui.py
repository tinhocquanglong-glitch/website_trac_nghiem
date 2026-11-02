import re

path = r"d:\thuctap\TechByte\GiaoViec\hotrodoan\website_trac_nghiem\src\main\resources\templates\curriculum\index.html"
with open(path, "r", encoding="utf-8") as f:
    content = f.read()

# 1. Update deleteChapter block
old_chapter_del = """                            <th:block th:if="${canDeleteCurriculum}">
                            <form class="inline-form" method="post" th:action="@{/curriculum/chapters/{id}/delete(id=${chapter.id})}"
                                  onsubmit="return confirm('Xóa chủ đề này và các bài trong đó? Chủ đề còn câu hỏi hoặc đề thi sẽ không xóa được.')">
                                <input type="hidden" name="subjectClassId" th:value="${selected.id}">
                                <input type="hidden" name="schoolId" th:value="${schoolId}">
                                <button class="icon-btn danger" title="Xóa chủ đề"><i class="fas fa-trash"></i></button>
                            </form>
                        </th:block>"""

new_chapter_del = """                            <th:block th:if="${canDeleteCurriculum}">
                                <form class="inline-form" method="post" th:action="@{/curriculum/chapters/{id}/delete(id=${chapter.id})}"
                                      onsubmit="return confirm('Xóa chủ đề này và các bài trong đó? Chủ đề còn câu hỏi, đề thi hoặc tài liệu bài giảng sẽ không xóa được.')">
                                    <input type="hidden" name="subjectClassId" th:value="${selected.id}">
                                    <input type="hidden" name="schoolId" th:value="${schoolId}">
                                    <button class="icon-btn danger" title="Xóa chủ đề (Chỉ Admin/Hiệu trưởng)"><i class="fas fa-trash"></i></button>
                                </form>
                            </th:block>
                        </th:block>"""

if old_chapter_del in content:
    content = content.replace(old_chapter_del, new_chapter_del)
    print("Updated chapter delete block")
else:
    print("Warning: old_chapter_del not found directly, checking normalized...")
    content = content.replace(old_chapter_del.replace("\r\n", "\n"), new_chapter_del.replace("\r\n", "\n"))

# 2. Update deleteLesson block
old_lesson_del = """                            <form class="inline-form" method="post" th:action="@{/curriculum/lessons/{id}/delete(id=${lesson.id})}"
                                  onsubmit="return confirm('Xóa bài này?')">
                                <input type="hidden" name="subjectClassId" th:value="${selected.id}">
                                <input type="hidden" name="schoolId" th:value="${schoolId}">
                                <button class="icon-btn danger" title="Xóa bài"
                                        th:disabled="${item.questionCount > 0 or item.examCount > 0}"><i class="fas fa-trash"></i></button>
                            </form>"""

new_lesson_del = """                            <th:block th:if="${canDeleteCurriculum}">
                                <form class="inline-form" method="post" th:action="@{/curriculum/lessons/{id}/delete(id=${lesson.id})}"
                                      onsubmit="return confirm('Xóa bài này?')">
                                    <input type="hidden" name="subjectClassId" th:value="${selected.id}">
                                    <input type="hidden" name="schoolId" th:value="${schoolId}">
                                    <button class="icon-btn danger"
                                            th:title="${item.materialCount > 0 ? 'Không thể xóa: Bài học đang có ' + item.materialCount + ' tài liệu bài giảng' : (item.questionCount > 0 or item.examCount > 0 ? 'Không thể xóa: Bài học đang có câu hỏi/đề thi' : 'Xóa bài học')}"
                                            th:disabled="${item.questionCount > 0 or item.examCount > 0 or item.materialCount > 0}"><i class="fas fa-trash"></i></button>
                                </form>
                            </th:block>"""

if old_lesson_del in content:
    content = content.replace(old_lesson_del, new_lesson_del)
    print("Updated lesson delete block")
else:
    content = content.replace(old_lesson_del.replace("\r\n", "\n"), new_lesson_del.replace("\r\n", "\n"))

# 3. Replace Modal and Scripts from <!-- Modal Quản lý Bài giảng & Tài liệu --> to end
modal_split = "<!-- Modal Quản lý Bài giảng & Tài liệu -->"
parts = content.split(modal_split)
if len(parts) == 2:
    prefix = parts[0]
    new_suffix = """<!-- Modal Quản lý Bài giảng & Tài liệu -->
        <div class="modal fade" id="materialModal" tabindex="-1" role="dialog" aria-labelledby="materialModalLabel" aria-hidden="true">
            <div class="modal-dialog modal-lg" role="document">
                <div class="modal-content shadow-lg border-0" style="border-radius: 12px; overflow: hidden;">
                    <div class="modal-header bg-light py-3 px-4 d-flex align-items-center justify-content-between">
                        <div class="d-flex align-items-center">
                            <div class="mr-3 text-primary"><i class="fas fa-chalkboard-teacher fa-2x"></i></div>
                            <div>
                                <h5 class="modal-title font-weight-bold text-dark mb-0" id="materialModalLabel">Bài giảng &amp; Tài liệu bài học</h5>
                                <small class="text-muted" id="materialModalSubtitle">Quản lý kho bài giảng slide (.pptx, .ppt) &amp; tài liệu (.pdf)</small>
                            </div>
                        </div>
                        <button type="button" class="close" data-dismiss="modal" aria-label="Close">
                            <span aria-hidden="true">&times;</span>
                        </button>
                    </div>
                    <div class="modal-body p-4">
                        <!-- Navigation Tabs (Trụ cột 1: Tách riêng tài liệu của tôi và tham khảo đồng nghiệp) -->
                        <ul class="nav nav-pills nav-justified mb-3 p-1 bg-light rounded" id="materialTabs" role="tablist">
                            <li class="nav-item">
                                <a class="nav-link active font-weight-bold py-2" id="my-materials-tab" data-toggle="pill" href="#myMaterialsPane" role="tab" aria-controls="myMaterialsPane" aria-selected="true">
                                    <i class="fas fa-user-edit mr-1 text-primary"></i> Tài liệu của tôi
                                    <span class="badge badge-primary ml-1" id="myMaterialCount">0</span>
                                </a>
                            </li>
                            <li class="nav-item">
                                <a class="nav-link font-weight-bold py-2" id="shared-materials-tab" data-toggle="pill" href="#sharedMaterialsPane" role="tab" aria-controls="sharedMaterialsPane" aria-selected="false">
                                    <i class="fas fa-users mr-1 text-info"></i> Tham khảo từ đồng nghiệp
                                    <span class="badge badge-secondary ml-1" id="sharedMaterialCount">0</span>
                                </a>
                            </li>
                        </ul>

                        <div class="tab-content" id="materialTabContent">
                            <!-- TAB 1: TÀI LIỆU CỦA TÔI -->
                            <div class="tab-pane fade show active" id="myMaterialsPane" role="tabpanel" aria-labelledby="my-materials-tab">
                                <div class="alert alert-info py-2 px-3 mb-3 border-0 shadow-sm" id="materialClassInfo" style="display: none; border-radius: 8px;">
                                    <i class="fas fa-check-circle text-success mr-1"></i>
                                    Tài liệu bạn tải lên sẽ tự động chia sẻ cho học sinh các lớp bạn được phân công dạy:
                                    <strong id="assignedClassList" class="text-primary font-weight-bold"></strong>
                                </div>

                                <!-- Form Upload -->
                                <div class="card mb-3 border bg-light shadow-sm" style="border-radius: 8px;">
                                    <div class="card-body p-3">
                                        <h6 class="font-weight-bold mb-2 text-dark">
                                            <i class="fas fa-cloud-upload-alt text-primary mr-1"></i> Tải lên Slide bài giảng (.pptx, .ppt) hoặc Tài liệu (.pdf)
                                        </h6>
                                        <form id="uploadMaterialForm" enctype="multipart/form-data">
                                            <input type="hidden" id="modalLessonId" name="lessonId">
                                            <div class="form-row align-items-center">
                                                <div class="col-md-5 mb-2">
                                                    <div class="custom-file">
                                                        <input type="file" class="custom-file-input" id="materialFiles" name="files" multiple accept=".pptx,.ppt,.pdf" required>
                                                        <label class="custom-file-label text-truncate" for="materialFiles" id="materialFilesLabel">Chọn file (.pptx, .pdf)...</label>
                                                    </div>
                                                    <small class="form-text text-muted">Có thể chọn nhiều file cùng lúc (tối đa 100MB/file)</small>
                                                </div>
                                                <div class="col-md-4 mb-2">
                                                    <input type="text" class="form-control" id="materialTitle" name="title" placeholder="Tiêu đề tài liệu (tùy chọn)">
                                                </div>
                                                <div class="col-md-3 mb-2">
                                                    <button type="submit" class="btn btn-primary btn-block font-weight-bold" id="btnUploadSubmit">
                                                        <i class="fas fa-upload mr-1"></i> Tải lên
                                                    </button>
                                                </div>
                                            </div>
                                            <div id="uploadAlert" class="mt-2" style="display: none;"></div>
                                        </form>
                                    </div>
                                </div>

                                <!-- Danh sách file của tôi -->
                                <h6 class="font-weight-bold text-dark mb-2">
                                    <i class="fas fa-folder-open text-primary mr-1"></i> Tài liệu bạn đã tải lên cho bài này
                                </h6>
                                <div id="myMaterialListContainer" style="max-height: 280px; overflow-y: auto;">
                                    <div class="text-center text-muted py-4" id="myMaterialLoading">
                                        <i class="fas fa-spinner fa-spin fa-2x"></i>
                                        <p class="mt-2 mb-0">Đang tải danh sách tài liệu...</p>
                                    </div>
                                    <ul class="list-group list-group-flush" id="myMaterialListUl"></ul>
                                </div>
                            </div>

                            <!-- TAB 2: THAM KHẢO TỪ ĐỒNG NGHIỆP -->
                            <div class="tab-pane fade" id="sharedMaterialsPane" role="tabpanel" aria-labelledby="shared-materials-tab">
                                <div class="alert alert-secondary py-2 px-3 mb-3 border-0 shadow-sm" style="border-radius: 8px;">
                                    <i class="fas fa-info-circle text-primary mr-1"></i>
                                    Kho bài giảng tham khảo do các thầy cô khác cùng bộ môn/khối đăng tải. Thầy cô có thể <strong>xem trực tiếp</strong> hoặc <strong>tải về</strong> để tham khảo (chỉ xem, không được sửa/xóa tài liệu của đồng nghiệp).
                                </div>
                                <div id="sharedMaterialListContainer" style="max-height: 380px; overflow-y: auto;">
                                    <div class="text-center text-muted py-4" id="sharedMaterialLoading">
                                        <i class="fas fa-spinner fa-spin fa-2x"></i>
                                        <p class="mt-2 mb-0">Đang tải danh sách tài liệu từ đồng nghiệp...</p>
                                    </div>
                                    <ul class="list-group list-group-flush" id="sharedMaterialListUl"></ul>
                                </div>
                            </div>
                        </div>
                    </div>
                    <div class="modal-footer bg-light py-2 px-4">
                        <button type="button" class="btn btn-secondary" data-dismiss="modal">Đóng</button>
                    </div>
                </div>
            </div>
        </div>

        <!-- Modal Xem trước Slide / Tài liệu trực tiếp cho Giáo viên -->
        <div class="modal fade" id="curriculumPreviewModal" tabindex="-1" role="dialog" aria-labelledby="curPreviewModalLabel" aria-hidden="true" style="z-index: 1060;">
            <div class="modal-dialog modal-xl modal-dialog-centered" role="document" style="max-width: 92vw; width: 92vw;">
                <div class="modal-content border-0 shadow-lg" style="height: 90vh; border-radius: 12px; overflow: hidden;">
                    <div class="modal-header bg-dark text-white py-2 px-3 d-flex align-items-center justify-content-between">
                        <div class="d-flex align-items-center text-truncate mr-2" style="max-width: 45%;">
                            <i id="curPreviewIcon" class="fas fa-file-powerpoint text-danger mr-2"></i>
                            <h6 class="modal-title font-weight-bold mb-0 text-white text-truncate" id="curPreviewTitle">Xem tài liệu</h6>
                        </div>
                        <div class="d-flex align-items-center">
                            <div id="curEngineToggle" class="btn-group btn-group-sm mr-2" role="group" style="display: none;">
                                <button type="button" class="btn btn-primary btn-sm" id="btnCurOffice" onclick="switchCurEngine('office')" title="Trình xem gốc PowerPoint của Microsoft">
                                    <i class="fas fa-file-powerpoint text-warning mr-1"></i>MS Office
                                </button>
                                <button type="button" class="btn btn-outline-light btn-sm" id="btnCurGoogle" onclick="switchCurEngine('google')" title="Trình xem Google Docs Viewer dự phòng">
                                    <i class="fab fa-google mr-1"></i>Google Docs
                                </button>
                            </div>
                            <a id="curPreviewNewTab" href="#" target="_blank" class="btn btn-sm btn-outline-light mr-1" title="Mở trong tab mới">
                                <i class="fas fa-external-link-alt mr-1"></i> Tab mới
                            </a>
                            <a id="curPreviewDownloadBtn" href="#" class="btn btn-sm btn-success mr-2" title="Tải file về máy">
                                <i class="fas fa-download mr-1"></i> Tải về
                            </a>
                            <button type="button" class="close text-white" onclick="closeCurPreviewModal()" aria-label="Close">
                                <span aria-hidden="true">&times;</span>
                            </button>
                        </div>
                    </div>
                    <div class="modal-body p-0 position-relative bg-light d-flex flex-column" style="height: calc(100% - 50px);">
                        <div id="curPreviewLoading" class="position-absolute w-100 h-100 d-flex flex-column align-items-center justify-content-center"
                             style="z-index: 5; background: rgba(248, 249, 250, 0.88); backdrop-filter: blur(2px); pointer-events: none; transition: opacity 0.4s ease;">
                            <div class="spinner-border text-primary mb-3" style="width: 3rem; height: 3rem;" role="status"></div>
                            <h6 class="font-weight-bold text-dark mb-1">Đang nạp dữ liệu bài giảng...</h6>
                            <small class="text-muted">Vui lòng chờ trong giây lát (hoặc có thể bấm nút Tab mới / Tải về ở góc phải)</small>
                        </div>
                        <div id="curPreviewAlertNotice" class="alert alert-warning py-2 mb-0 mx-3 mt-2" style="display: none;"></div>
                        <iframe id="curPreviewIframe" src="about:blank" style="width: 100%; height: 100%; border: none; flex: 1;" onload="onCurPreviewLoaded()" onerror="onCurPreviewLoaded()"></iframe>
                    </div>
                </div>
            </div>
        </div>
    </main>
    <div th:insert="~{index.html :: footerAdmin}"></div>
</div></div>
<script th:src="@{/vendors/jquery/dist/jquery.min.js}"></script>
<script th:src="@{/vendors/bootstrap/dist/js/bootstrap.bundle.min.js}"></script>
<script th:src="@{/build/js/custom.min.js}"></script>
<script>
    function toggleRename(button) {
        var form = document.getElementById(button.dataset.target);
        form.classList.toggle('open');
        if (form.classList.contains('open')) {
            form.querySelector('input[name=name]').focus();
        }
    }
</script>
<script>
    var currentModalLessonId = null;

    function openMaterialModal(btn) {
        var lessonId = btn.dataset.lessonId;
        var lessonName = btn.dataset.lessonName;
        currentModalLessonId = lessonId;
        $('#modalLessonId').val(lessonId);
        $('#materialModalLabel').html('<i class="fas fa-file-powerpoint text-danger mr-2"></i>' + escapeHtml(lessonName));
        $('#materialFiles').val('');
        $('#materialFilesLabel').text('Chọn file (.pptx, .pdf)...');
        $('#materialTitle').val('');
        $('#uploadAlert').hide().removeClass('alert-success alert-danger');
        $('#my-materials-tab').tab('show');
        $('#materialModal').modal('show');
        loadLessonMaterials(lessonId);
    }

    function escapeHtml(text) {
        var map = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#039;' };
        return (text || '').replace(/[&<>"']/g, function(m) { return map[m]; });
    }

    $('#materialFiles').on('change', function() {
        var count = this.files.length;
        if (count > 1) {
            $('#materialFilesLabel').text(count + ' file đã chọn');
        } else if (count === 1) {
            $('#materialFilesLabel').text(this.files[0].name);
        } else {
            $('#materialFilesLabel').text('Chọn file (.pptx, .pdf)...');
        }
    });

    function renderMaterialItem(m, isColleague) {
        var isPpt = m.fileType === 'pptx' || m.fileType === 'ppt';
        var iconClass = isPpt ? 'fas fa-file-powerpoint text-danger fa-2x' : 'fas fa-file-pdf text-danger fa-2x';
        var badgeType = isPpt ? '<span class="badge badge-warning text-dark mr-2">Slide PPT</span>' : '<span class="badge badge-danger mr-2">Tài liệu PDF</span>';
        var teacherBadge = m.teacherName ? ('<span class="badge badge-info mr-2"><i class="fas fa-user mr-1"></i>' + escapeHtml(m.teacherName) + '</span>') : '';
        var deleteBtn = m.canDelete ? '<button class="btn btn-sm btn-outline-danger ml-1" onclick="deleteMaterial(' + m.id + ')" title="Xóa tài liệu"><i class="fas fa-trash"></i></button>' : '';

        var downloadUrl = '/lesson-materials/' + m.id + '/download';
        var previewBtn = '<button type="button" class="btn btn-sm btn-outline-success ml-1" '
            + 'data-stored="' + escapeHtml(m.storedFileName) + '" '
            + 'data-type="' + escapeHtml(m.fileType) + '" '
            + 'data-title="' + escapeHtml(m.title) + '" '
            + 'data-download="' + downloadUrl + '" '
            + 'onclick="previewCurMaterial(this)" title="Xem trực tiếp bài giảng">'
            + '<i class="fas fa-eye mr-1"></i>Xem</button>';

        return '<li class="list-group-item d-flex align-items-center justify-content-between p-2 mb-1 border rounded bg-white shadow-sm">'
            + '<div class="d-flex align-items-center" style="min-width: 0; flex: 1;">'
            + '<div class="mr-3 text-center" style="width: 36px;"><i class="' + iconClass + '"></i></div>'
            + '<div style="min-width: 0; flex: 1;">'
            + '<div class="font-weight-bold text-truncate" title="' + escapeHtml(m.title) + '">' + badgeType + (isColleague ? teacherBadge : '') + escapeHtml(m.title) + '</div>'
            + '<small class="text-muted d-block">' + escapeHtml(m.originalFileName) + ' &bull; ' + m.fileSize + (isColleague && m.teacherName ? ' &bull; Tác giả: <strong>' + escapeHtml(m.teacherName) + '</strong>' : '') + ' &bull; Ngày đăng: ' + escapeHtml(m.uploadDate) + '</small>'
            + '</div></div>'
            + '<div class="ml-2 text-nowrap">'
            + previewBtn
            + '<a href="' + downloadUrl + '" class="btn btn-sm btn-outline-primary ml-1" title="Tải về"><i class="fas fa-download mr-1"></i>Tải</a>'
            + deleteBtn
            + '</div></li>';
    }

    function loadLessonMaterials(lessonId) {
        $('#myMaterialLoading').show();
        $('#sharedMaterialLoading').show();
        $('#myMaterialListUl').empty();
        $('#sharedMaterialListUl').empty();

        $.ajax({
            url: '/api/curriculum/lessons/' + lessonId + '/materials',
            type: 'GET',
            success: function(res) {
                $('#myMaterialLoading').hide();
                $('#sharedMaterialLoading').hide();

                var myMaterials = res.myMaterials || [];
                var sharedMaterials = res.sharedMaterials || [];
                var totalCount = (res.materials || []).length;
                var assignedClasses = res.assignedClasses || [];

                $('#myMaterialCount').text(myMaterials.length);
                $('#sharedMaterialCount').text(sharedMaterials.length);

                var badge = $('button[data-lesson-id="' + lessonId + '"] .badge');
                if (badge.length) {
                    badge.text(totalCount);
                }

                if (assignedClasses.length > 0) {
                    $('#assignedClassList').text(assignedClasses.join(', '));
                    $('#materialClassInfo').show();
                } else {
                    $('#materialClassInfo').hide();
                }

                // Render My Materials
                if (myMaterials.length === 0) {
                    $('#myMaterialListUl').html('<li class="list-group-item text-center text-muted py-4"><i class="far fa-folder-open fa-2x mb-2 d-block"></i>Thầy/cô chưa tải lên bài giảng nào cho bài học này. Hãy sử dụng biểu mẫu phía trên để tải lên.</li>');
                } else {
                    myMaterials.forEach(function(m) {
                        $('#myMaterialListUl').append(renderMaterialItem(m, false));
                    });
                }

                // Render Shared Materials
                if (sharedMaterials.length === 0) {
                    $('#sharedMaterialListUl').html('<li class="list-group-item text-center text-muted py-4"><i class="fas fa-users-slash fa-2x mb-2 d-block"></i>Chưa có đồng nghiệp nào chia sẻ bài giảng cho bài học này.</li>');
                } else {
                    sharedMaterials.forEach(function(m) {
                        $('#sharedMaterialListUl').append(renderMaterialItem(m, true));
                    });
                }
            },
            error: function(err) {
                $('#myMaterialLoading').hide();
                $('#sharedMaterialLoading').hide();
                $('#myMaterialListUl').html('<li class="list-group-item text-center text-danger py-3">Lỗi tải danh sách tài liệu.</li>');
                $('#sharedMaterialListUl').html('<li class="list-group-item text-center text-danger py-3">Lỗi tải danh sách tài liệu.</li>');
            }
        });
    }

    $('#uploadMaterialForm').on('submit', function(e) {
        e.preventDefault();
        if (!currentModalLessonId) return;

        var fileInput = document.getElementById('materialFiles');
        if (!fileInput.files || fileInput.files.length === 0) {
            alert('Vui lòng chọn ít nhất một file.');
            return;
        }

        for (var i = 0; i < fileInput.files.length; i++) {
            if (fileInput.files[i].size > 100 * 1024 * 1024) {
                alert('File "' + fileInput.files[i].name + '" vượt quá dung lượng tối đa 100MB.');
                return;
            }
        }

        var formData = new FormData(this);
        var btn = $('#btnUploadSubmit');
        btn.prop('disabled', true).html('<i class="fas fa-spinner fa-spin mr-1"></i> Đang tải lên...');
        $('#uploadAlert').hide();

        $.ajax({
            url: '/curriculum/lessons/' + currentModalLessonId + '/materials',
            type: 'POST',
            data: formData,
            processData: false,
            contentType: false,
            success: function(res) {
                btn.prop('disabled', false).html('<i class="fas fa-upload mr-1"></i> Tải lên');
                $('#materialFiles').val('');
                $('#materialFilesLabel').text('Chọn file (.pptx, .pdf)...');
                $('#materialTitle').val('');
                $('#uploadAlert').removeClass('alert-danger').addClass('alert alert-success').text(res.message).show();
                loadLessonMaterials(currentModalLessonId);
            },
            error: function(xhr) {
                btn.prop('disabled', false).html('<i class="fas fa-upload mr-1"></i> Tải lên');
                var msg = (xhr.responseJSON && xhr.responseJSON.message) ? xhr.responseJSON.message : 'Có lỗi xảy ra khi tải lên file.';
                $('#uploadAlert').removeClass('alert-success').addClass('alert alert-danger').text(msg).show();
            }
        });
    });

    function deleteMaterial(materialId) {
        if (!confirm('Bạn có chắc chắn muốn xóa tài liệu này không? Lưu ý: thao tác này không thể hoàn tác.')) return;
        $.ajax({
            url: '/curriculum/lessons/materials/' + materialId + '/delete',
            type: 'POST',
            success: function(res) {
                loadLessonMaterials(currentModalLessonId);
            },
            error: function(xhr) {
                var msg = (xhr.responseJSON && xhr.responseJSON.message) ? xhr.responseJSON.message : 'Không thể xóa tài liệu.';
                alert(msg);
            }
        });
    }

    // --- CURRICULUM PREVIEW MODAL LOGIC ---
    var curPreviewFileUrl = '';
    var curPreviewFileType = '';
    var curPreviewTimer = null;

    function previewCurMaterial(btn) {
        var stored = btn.getAttribute('data-stored') || '';
        var type = btn.getAttribute('data-type') || '';
        var title = btn.getAttribute('data-title') || 'Xem tài liệu';
        var downloadUrl = btn.getAttribute('data-download') || '';
        var isPpt = (type === 'pptx' || type === 'ppt');

        curPreviewFileType = type;
        var fileUrl = window.location.origin + '/uploads/lectures/' + stored;
        curPreviewFileUrl = fileUrl;

        $('#curPreviewTitle').text(title);
        var iconEl = document.getElementById('curPreviewIcon');
        if (iconEl) {
            iconEl.className = isPpt ? 'fas fa-file-powerpoint text-danger mr-2' : 'fas fa-file-pdf text-danger mr-2';
        }

        $('#curPreviewNewTab').attr('href', fileUrl);
        $('#curPreviewDownloadBtn').attr('href', downloadUrl || fileUrl);

        var toggleGroup = document.getElementById('curEngineToggle');
        var alertNotice = document.getElementById('curPreviewAlertNotice');
        alertNotice.style.display = 'none';

        startCurPreviewLoading();

        if (isPpt) {
            toggleGroup.style.display = 'inline-flex';
            switchCurEngine('office');
        } else {
            toggleGroup.style.display = 'none';
            document.getElementById('curPreviewIframe').src = fileUrl;
        }

        $('#curriculumPreviewModal').modal('show');
    }

    function startCurPreviewLoading() {
        var loader = document.getElementById('curPreviewLoading');
        if (loader) {
            loader.style.display = 'flex';
            loader.style.opacity = '1';
        }
        if (curPreviewTimer) clearTimeout(curPreviewTimer);
        curPreviewTimer = setTimeout(onCurPreviewLoaded, 2500);
    }

    function switchCurEngine(engine) {
        var btnOffice = document.getElementById('btnCurOffice');
        var btnGoogle = document.getElementById('btnCurGoogle');
        var iframe = document.getElementById('curPreviewIframe');
        var alertNotice = document.getElementById('curPreviewAlertNotice');
        startCurPreviewLoading();

        if (engine === 'google') {
            btnGoogle.className = 'btn btn-primary btn-sm';
            btnOffice.className = 'btn btn-outline-light btn-sm';
            alertNotice.style.display = 'none';
            iframe.src = 'https://docs.google.com/viewer?url=' + encodeURIComponent(curPreviewFileUrl) + '&embedded=true';
        } else {
            btnOffice.className = 'btn btn-primary btn-sm';
            btnGoogle.className = 'btn btn-outline-light btn-sm';
            var isLocal = (window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1');
            if (isLocal) {
                alertNotice.style.display = 'block';
                alertNotice.className = 'alert alert-warning py-2 mb-2 mx-3';
                alertNotice.innerHTML = '<i class="fas fa-exclamation-triangle mr-1"></i> MS Office Viewer cần domain công khai để tải file. Trên localhost vui lòng dùng <strong>Google Docs</strong> hoặc <strong>Tải về</strong>.';
            } else {
                alertNotice.style.display = 'none';
            }
            iframe.src = 'https://view.officeapps.live.com/op/embed.aspx?src=' + encodeURIComponent(curPreviewFileUrl);
        }
    }

    function onCurPreviewLoaded() {
        if (curPreviewTimer) clearTimeout(curPreviewTimer);
        var loader = document.getElementById('curPreviewLoading');
        if (loader) {
            loader.style.opacity = '0';
            setTimeout(function() { loader.style.display = 'none'; }, 300);
        }
    }

    function closeCurPreviewModal() {
        if (curPreviewTimer) clearTimeout(curPreviewTimer);
        $('#curriculumPreviewModal').modal('hide');
        var ifr = document.getElementById('curPreviewIframe');
        if (ifr) ifr.src = 'about:blank';
    }
</script>
</body>
</html>"""
    content = prefix + new_suffix
    print("Replaced modal and scripts successfully")
else:
    print("Error: Could not find modal split")

with open(path, "w", encoding="utf-8") as f:
    f.write(content)
print("Saved curriculum/index.html")
