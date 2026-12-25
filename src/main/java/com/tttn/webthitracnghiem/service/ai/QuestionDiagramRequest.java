package com.tttn.webthitracnghiem.service.ai;

import com.fasterxml.jackson.databind.JsonNode;

public record QuestionDiagramRequest(Mode mode, int count) {
    public enum Mode { PLANE, SOLID }

    public static QuestionDiagramRequest of(Mode mode, int requested, int total) {
        if (mode == null) return null;
        if (requested < 1 || requested > total) {
            throw new IllegalArgumentException("Số câu có hình phải nằm trong tổng số câu cần tạo.");
        }
        return new QuestionDiagramRequest(mode, requested);
    }

    public boolean matches(JsonNode diagram) {
        if (diagram == null || !diagram.isObject()) return false;
        String kind = diagram.path("kind").asText();
        return mode == Mode.PLANE ? kind.equals("PLANE")
                : kind.equals("BOX") || kind.equals("PYRAMID") || kind.equals("TRIANGULAR_PRISM");
    }

    String prompt() {
        String formats = mode == Mode.PLANE ? """
                Hình phẳng: kind="PLANE", points=[{"name":"A","x":0,"y":0},...],
                edges=[{"from":"A","to":"B","length":true},...], circles=[{"center":"O","radius":3}],
                axes=true nếu cần trục tọa độ. Khai báo các điểm được dùng và các cạnh/đoạn cần vẽ.
                Có thể dựng giao điểm của đường AB và CD bằng intersections=[{"name":"I","a":"A","b":"B","c":"C","d":"D"}].
                """ : """
                Hình khối có kind="BOX", "PYRAMID" hoặc "TRIANGULAR_PRISM", width, depth, height đều dương.
                Đáy hộp/chóp là A(0,0), B(width,0), C(width,depth), D(0,depth).
                Lăng trụ tam giác có đáy A(0,0), B(width,0), C(0,depth). Đỉnh mặt trên là A1, B1, C1 và D1 nếu có.
                Chóp có đỉnh S, apexAt nhận A/B/C/D/CENTER. Với CENTER có thể đặt footName="H" cho chân đường cao.
                Không gửi danh sách points cho hình khối. Các cạnh bao đã có sẵn, edges dùng thêm đường cao,
                đường chéo, hoặc đánh dấu một cạnh như {"from":"A","to":"B","length":true}.
                """;
        return """

                YÊU CẦU THÊM VỀ HÌNH: Đúng %d câu đầu tiên trong mảng phải có trường geometry là object;
                các câu còn lại không có trường này. Viết đề phù hợp với các mẫu dựng dưới đây.
                %s
                Tùy chọn: edgePoints=[{"name":"M","from":"B","to":"C","ratio":0.5}]
                cho điểm chia đoạn và rightAngles=[["B","A","C"]] cho góc vuông tại A.
                Trong edges, equal và parallel là mã nhóm 1–3 cho đoạn bằng nhau và song song.
                Chỉ dùng length=true nếu độ dài đã được cho trong đề. Không vẽ đáp số cần tìm.
                Các tọa độ và kích thước phải nhất quán với bài toán và đáp án. Trả JSON thuần.
                Trong chuỗi JSON, viết hai dấu gạch chéo ngược cho mỗi dấu gạch chéo ngược của LaTeX.
                """.formatted(count, formats);
    }
}
