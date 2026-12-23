package com.tttn.webthitracnghiem.service.ai;

/**
 * Danh mục nhận xét học sinh theo chuẩn Bộ Giáo dục & Đào tạo (Thông tư 22/2016 và 27/2020)
 * và phân loại từ công cụ SMAS AI.
 */
public enum StudentAiCommentCategory {
    SUBJECT("Nhận xét Môn học", "Kiến thức, kỹ năng môn học, ý thức học tập và kết quả bài tập/thực hành"),
    CORE_COMPETENCIES("Năng lực chung", "Tự chủ và tự học, giao tiếp và hợp tác, giải quyết vấn đề và sáng tạo"),
    SPECIFIC_COMPETENCIES("Năng lực đặc thù", "Năng lực ngôn ngữ, tính toán, khoa học, tin học, thẩm mỹ, thể chất"),
    QUALITIES("Phẩm chất chủ yếu", "Yêu nước, nhân ái, chăm chỉ, trung thực, trách nhiệm"),
    OVERALL("Đánh giá toàn diện", "Tổng hợp học lực, sự tiến bộ nổi bật, nề nếp và rèn luyện trong kỳ/tháng");

    private final String displayName;
    private final String description;

    StudentAiCommentCategory(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }
}
