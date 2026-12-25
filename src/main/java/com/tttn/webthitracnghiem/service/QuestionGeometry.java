package com.tttn.webthitracnghiem.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Builds a fixed SVG vocabulary from checked geometric data. */
public final class QuestionGeometry {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final double EPSILON = 1e-7;

    private QuestionGeometry() { }

    public static String render(JsonNode data, int view) {
        if (data == null || !data.isObject() || data.toString().length() > 14000 || view < 0 || view > 3) {
            throw invalid("Dữ kiện hoặc góc nhìn không hợp lệ.");
        }
        Geometry spec;
        try {
            spec = JSON.treeToValue(data, Geometry.class);
        } catch (Exception invalidData) {
            throw invalid("Dữ kiện hình chưa đúng định dạng.");
        }
        return new Drawing(spec, view).render();
    }

    private static final class Drawing {
        private final Geometry spec;
        private final Map<String, Vector> points = new LinkedHashMap<>();
        private final List<List<String>> faces = new ArrayList<>();
        private final List<Line> lines = new ArrayList<>();
        private final List<Circle> circles;
        private final List<List<String>> angles;
        private final Map<String, String> labels;
        private final boolean flat;
        private final Vector camera;
        private final Vector u;
        private final Vector v;

        Drawing(Geometry spec, int view) {
            this.spec = spec;
            flat = "PLANE".equals(spec.kind());
            double direction = Math.PI * (0.25 + view * 0.5);
            camera = flat ? new Vector(0, 0, 1) : new Vector(Math.cos(direction), Math.sin(direction), 0.68).unit();
            u = flat ? new Vector(1, 0, 0) : new Vector(-camera.y(), camera.x(), 0).unit();
            v = camera.cross(u);
            circles = list(spec.circles(), 5);
            angles = list(spec.rightAngles(), 8);
            labels = spec.labels() == null ? Map.of() : spec.labels();
            if (flat) {
                for (Point point : list(spec.points(), 24)) {
                    put(point.name(), new Vector(number(point.x()), number(point.y()), 0));
                }
            } else {
                if (!list(spec.points(), 24).isEmpty() || !circles.isEmpty() || Boolean.TRUE.equals(spec.axes())) {
                    throw invalid("Hình khối dùng kích thước và các điểm thuộc cạnh.");
                }
                solid();
            }
            for (EdgePoint point : list(spec.edgePoints(), 12)) {
                double ratio = number(point.ratio());
                if (ratio <= 0 || ratio >= 1) throw invalid("Điểm chia phải nằm giữa hai đầu đoạn.");
                Vector start = point(point.from());
                Vector end = point(point.to());
                if (start.minus(end).norm() < EPSILON) throw invalid("Đoạn dựng điểm phải có hai đầu khác nhau.");
                put(point.name(), start.plus(end.minus(start).scale(ratio)));
            }
            for (Intersection point : list(spec.intersections(), 8)) {
                if (!flat) throw invalid("Bản này hỗ trợ dựng giao điểm trong hình phẳng.");
                Vector start = point(point.a());
                Vector along = point(point.b()).minus(start);
                Vector other = point(point.c());
                Vector across = point(point.d()).minus(other);
                double divisor = along.cross(across).z();
                if (along.norm() < EPSILON || across.norm() < EPSILON
                        || Math.abs(divisor) <= EPSILON * along.norm() * across.norm()) {
                    throw invalid("Hai đường dựng giao điểm phải cắt nhau.");
                }
                Vector intersection = start.plus(along.scale(other.minus(start).cross(across).z() / divisor));
                put(point.name(), new Vector(number(intersection.x()), number(intersection.y()), 0));
            }
            if (labels.size() > points.size()) throw invalid("Hình có nhãn không thuộc điểm nào.");
            labels.forEach((name, label) -> {
                point(name);
                checkedName(label);
            });
            for (Edge edge : list(spec.edges(), 32)) addLine(edge);
            if (points.isEmpty() || (lines.isEmpty() && circles.isEmpty() && !Boolean.TRUE.equals(spec.axes()))) {
                throw invalid("Hình chưa có đủ điểm và nét vẽ.");
            }
            validateMarks();
        }

        private void solid() {
            double w = dimension(spec.width());
            double d = dimension(spec.depth());
            double h = dimension(spec.height());
            boolean triangle = "TRIANGULAR_PRISM".equals(spec.kind());
            boolean pyramid = "PYRAMID".equals(spec.kind());
            if (!triangle && !pyramid && !"BOX".equals(spec.kind())) throw invalid("Loại hình chưa được hỗ trợ.");
            put("A", new Vector(0, 0, 0));
            put("B", new Vector(w, 0, 0));
            put("C", new Vector(triangle ? 0 : w, d, 0));
            if (!triangle) put("D", new Vector(0, d, 0));
            List<String> base = List.copyOf(points.keySet());
            faces.add(base);
            if (pyramid) {
                Vector foot = "CENTER".equals(spec.apexAt()) || spec.apexAt() == null
                        ? new Vector(w / 2, d / 2, 0) : point(spec.apexAt());
                put("S", foot.plus(new Vector(0, 0, h)));
                if (spec.footName() != null && base.stream().noneMatch(name -> point(name).minus(foot).norm() < EPSILON)) {
                    put(spec.footName(), foot);
                }
            } else {
                for (String name : base) put(name + "1", point(name).plus(new Vector(0, 0, h)));
                faces.add(base.stream().map(name -> name + "1").toList());
            }
            for (int i = 0; i < base.size(); i++) {
                String a = base.get(i);
                String b = base.get((i + 1) % base.size());
                faces.add(pyramid ? List.of(a, b, "S") : List.of(a, b, b + "1", a + "1"));
            }
            Set<Set<String>> seen = new LinkedHashSet<>();
            for (List<String> face : faces) {
                for (int i = 0; i < face.size(); i++) {
                    String a = face.get(i);
                    String b = face.get((i + 1) % face.size());
                    if (seen.add(Set.of(a, b))) addLine(new Edge(a, b, false, null, null));
                }
            }
        }

        private void addLine(Edge edge) {
            Vector a = point(edge.from());
            Vector b = point(edge.to());
            if (a.minus(b).norm() < EPSILON) throw invalid("Hai đầu của một đoạn phải khác nhau.");
            lines.removeIf(line -> (line.a().equals(edge.from()) && line.b().equals(edge.to()))
                    || (line.a().equals(edge.to()) && line.b().equals(edge.from())));
            lines.add(new Line(edge.from(), edge.to(), Boolean.TRUE.equals(edge.length()), edge.equal(), edge.parallel()));
        }

        private void validateMarks() {
            var equal = new LinkedHashMap<Integer, Double>();
            var parallel = new LinkedHashMap<Integer, Vector>();
            for (Line line : lines) {
                Vector direction = point(line.b()).minus(point(line.a()));
                if (line.equal() != null) {
                    group(line.equal());
                    Double previous = equal.putIfAbsent(line.equal(), direction.norm());
                    if (previous != null && Math.abs(previous - direction.norm()) > EPSILON * Math.max(previous, direction.norm())) {
                        throw invalid("Các đoạn cùng ký hiệu phải bằng nhau.");
                    }
                }
                if (line.parallel() != null) {
                    group(line.parallel());
                    Vector previous = parallel.putIfAbsent(line.parallel(), direction.unit());
                    if (previous != null && previous.cross(direction.unit()).norm() > EPSILON) {
                        throw invalid("Các đoạn cùng ký hiệu phải song song.");
                    }
                }
            }
            for (List<String> angle : angles) {
                if (angle == null || angle.size() != 3) throw invalid("Góc vuông cần ba điểm.");
                Vector corner = point(angle.get(1));
                Vector a = point(angle.get(0)).minus(corner).unit();
                Vector b = point(angle.get(2)).minus(corner).unit();
                if (Math.abs(a.dot(b)) > EPSILON) throw invalid("Dữ kiện góc vuông mâu thuẫn với vị trí các điểm.");
            }
        }

        String render() {
            boolean axes = Boolean.TRUE.equals(spec.axes());
            List<XY> bounds = new ArrayList<>(points.values().stream().map(this::project).toList());
            if (axes) bounds.addAll(List.of(new XY(-1, -1), new XY(1, 1)));
            for (Circle circle : circles) {
                XY center = project(point(circle.center()));
                double radius = dimension(circle.radius());
                bounds.add(new XY(center.x() - radius, center.y() - radius));
                bounds.add(new XY(center.x() + radius, center.y() + radius));
            }
            double minX = bounds.stream().mapToDouble(XY::x).min().orElseThrow();
            double maxX = bounds.stream().mapToDouble(XY::x).max().orElseThrow();
            double minY = bounds.stream().mapToDouble(XY::y).min().orElseThrow();
            double maxY = bounds.stream().mapToDouble(XY::y).max().orElseThrow();
            if (Math.max(maxX - minX, maxY - minY) < EPSILON) throw invalid("Hình có kích thước quá nhỏ.");
            Frame frame = new Frame((minX + maxX) / 2, (minY + maxY) / 2,
                    Math.min(300 / Math.max(maxX - minX, EPSILON), 192 / Math.max(maxY - minY, EPSILON)));
            StringBuilder svg = new StringBuilder("""
                    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 384 264" role="img">
                    <title>Hình minh họa câu hỏi</title><rect width="384" height="264" fill="white"/>
                    <g fill="none" stroke="#182839" stroke-width="2" stroke-linejoin="round" stroke-linecap="round">
                    """);
            if (axes) {
                XY origin = frame.map(new XY(0, 0));
                line(svg, new XY(27, origin.y()), new XY(357, origin.y()), "", "#64748b");
                line(svg, new XY(origin.x(), 235), new XY(origin.x(), 29), "", "#64748b");
                line(svg, new XY(351, origin.y() - 4), new XY(357, origin.y()), "", "#64748b");
                line(svg, new XY(351, origin.y() + 4), new XY(357, origin.y()), "", "#64748b");
                line(svg, new XY(origin.x() - 4, 35), new XY(origin.x(), 29), "", "#64748b");
                line(svg, new XY(origin.x() + 4, 35), new XY(origin.x(), 29), "", "#64748b");
                label(svg, new XY(362, origin.y() - 5), "x");
                label(svg, new XY(origin.x() + 7, 27), "y");
            }
            for (Circle circle : circles) {
                XY center = frame.map(project(point(circle.center())));
                svg.append(format("<circle cx=\"%.2f\" cy=\"%.2f\" r=\"%.2f\"/>",
                        center.x(), center.y(), circle.radius() * frame.scale()));
            }
            for (Line edge : lines) drawLine(svg, frame, edge);
            for (List<String> angle : angles) {
                XY origin = frame.map(project(point(angle.get(1))));
                XY a = frame.map(project(point(angle.get(0)))).minus(origin);
                XY b = frame.map(project(point(angle.get(2)))).minus(origin);
                if (a.norm() < 6 || b.norm() < 6) continue;
                a = a.scale(Math.min(10 / a.norm(), 0.28));
                b = b.scale(Math.min(10 / b.norm(), 0.28));
                line(svg, origin.plus(a), origin.plus(a).plus(b), " data-mark=\"right-angle\"", "");
                line(svg, origin.plus(a).plus(b), origin.plus(b), "", "");
            }
            svg.append("</g>");
            points.forEach((name, point) -> {
                XY xy = frame.map(project(point));
                svg.append(format("<circle cx=\"%.2f\" cy=\"%.2f\" r=\"2.5\" fill=\"#182839\"/>", xy.x(), xy.y()));
                double shiftX = xy.x() >= 192 ? 7 : -13;
                double shiftY = xy.y() >= 132 ? 17 : -8;
                label(svg, new XY(xy.x() + shiftX, xy.y() + shiftY), labels.getOrDefault(name, name));
            });
            return svg.append("</svg>").toString();
        }

        private void drawLine(StringBuilder svg, Frame frame, Line edge) {
            Vector a = point(edge.a());
            Vector b = point(edge.b());
            XY start = frame.map(project(a));
            XY end = frame.map(project(b));
            XY direction = end.minus(start);
            if (direction.norm() < 0.5) return;
            boolean hidden = !flat && faces.stream().noneMatch(face -> front(face) && onFace(a, face) && onFace(b, face));
            line(svg, start, end, hidden ? " stroke-dasharray=\"5 4\"" : "", hidden ? "#64748b" : "");
            XY middle = start.plus(direction.scale(0.5));
            XY unit = direction.scale(1 / direction.norm());
            XY normal = new XY(-unit.y(), unit.x());
            if (edge.equal() != null) {
                for (int i = 0; i < edge.equal(); i++) {
                    XY p = middle.plus(unit.scale((i - (edge.equal() - 1) / 2.0) * 4));
                    line(svg, p.minus(normal.scale(5)), p.plus(normal.scale(5)), "", "");
                }
            }
            if (edge.parallel() != null) {
                for (int i = 0; i < edge.parallel(); i++) {
                    XY p = middle.plus(unit.scale(5 + i * 5));
                    line(svg, p.minus(unit.scale(4)).plus(normal.scale(4)), p, "", "");
                    line(svg, p, p.minus(unit.scale(4)).minus(normal.scale(4)), "", "");
                }
            }
            if (edge.length()) {
                String value = java.math.BigDecimal.valueOf(a.minus(b).norm())
                        .setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
                label(svg, middle.plus(normal.scale(13)), value);
            }
        }

        private boolean front(List<String> face) {
            Vector origin = point(face.get(0));
            Vector normal = normal(face);
            Vector center = points.values().stream().reduce(new Vector(0, 0, 0), Vector::plus).scale(1.0 / points.size());
            if (normal.dot(center.minus(origin)) > 0) normal = normal.scale(-1);
            return normal.dot(camera) > EPSILON;
        }

        private boolean onFace(Vector p, List<String> face) {
            return Math.abs(normal(face).unit().dot(p.minus(point(face.get(0))))) < EPSILON;
        }

        private Vector normal(List<String> face) {
            Vector origin = point(face.get(0));
            return point(face.get(1)).minus(origin).cross(point(face.get(2)).minus(origin));
        }

        private XY project(Vector point) { return new XY(point.dot(u), point.dot(v)); }

        private void put(String name, Vector point) {
            checkedName(name);
            if (points.putIfAbsent(name, point) != null) throw invalid("Tên điểm bị trùng: " + name);
        }

        private Vector point(String name) {
            if (name == null || !points.containsKey(name)) throw invalid("Hình có điểm chưa được khai báo.");
            return points.get(name);
        }
    }

    private static void line(StringBuilder svg, XY a, XY b, String extra, String color) {
        String stroke = color.isEmpty() ? "" : " stroke=\"" + color + "\"";
        svg.append(format("<line x1=\"%.2f\" y1=\"%.2f\" x2=\"%.2f\" y2=\"%.2f\"%s%s/>",
                a.x(), a.y(), b.x(), b.y(), extra, stroke));
    }

    private static void label(StringBuilder svg, XY p, String text) {
        svg.append(format("<text x=\"%.2f\" y=\"%.2f\" fill=\"#182839\" stroke=\"none\" font-family=\"sans-serif\" font-size=\"14\">%s</text>",
                p.x(), p.y(), text));
    }

    private static String format(String format, Object... args) { return String.format(Locale.ROOT, format, args); }

    private static <T> List<T> list(List<T> items, int limit) {
        if (items == null) return List.of();
        if (items.size() > limit || items.stream().anyMatch(java.util.Objects::isNull)) throw invalid("Hình có quá nhiều chi tiết hoặc thiếu dữ kiện.");
        return items;
    }

    private static void checkedName(String name) {
        if (name == null || !name.matches("[\\p{L}][\\p{L}\\p{N}′']{0,5}")) throw invalid("Nhãn điểm phải là chữ hoặc chữ kèm số.");
    }

    private static void group(int value) {
        if (value < 1 || value > 3) throw invalid("Ký hiệu nhóm chỉ nhận giá trị 1–3.");
    }

    private static double number(Double value) {
        if (value == null || !Double.isFinite(value) || Math.abs(value) > 10000) throw invalid("Tọa độ hoặc kích thước vượt ngoài phạm vi.");
        return value;
    }

    private static double dimension(Double value) {
        double size = number(value);
        if (size < 0.001) throw invalid("Kích thước phải lớn hơn không.");
        return size;
    }

    private static IllegalArgumentException invalid(String text) { return new IllegalArgumentException(text); }

    private record Geometry(String kind, List<Point> points, List<Edge> edges, List<EdgePoint> edgePoints, List<Intersection> intersections,
                            List<Circle> circles, List<List<String>> rightAngles, Boolean axes, Double width,
                            Double depth, Double height, String apexAt, String footName, Map<String, String> labels) { }
    private record Point(String name, Double x, Double y) { }
    private record Edge(String from, String to, Boolean length, Integer equal, Integer parallel) { }
    private record EdgePoint(String name, String from, String to, Double ratio) { }
    private record Intersection(String name, String a, String b, String c, String d) { }
    private record Circle(String center, Double radius) { }
    private record Line(String a, String b, boolean length, Integer equal, Integer parallel) { }
    private record Frame(double x, double y, double scale) {
        XY map(XY p) { return new XY(192 + (p.x() - x) * scale, 132 - (p.y() - y) * scale); }
    }
    private record XY(double x, double y) {
        XY plus(XY b) { return new XY(x + b.x, y + b.y); }
        XY minus(XY b) { return new XY(x - b.x, y - b.y); }
        XY scale(double value) { return new XY(x * value, y * value); }
        double norm() { return Math.hypot(x, y); }
    }
    private record Vector(double x, double y, double z) {
        Vector plus(Vector b) { return new Vector(x + b.x, y + b.y, z + b.z); }
        Vector minus(Vector b) { return new Vector(x - b.x, y - b.y, z - b.z); }
        Vector scale(double value) { return new Vector(x * value, y * value, z * value); }
        double norm() { return Math.sqrt(dot(this)); }
        double dot(Vector b) { return x * b.x + y * b.y + z * b.z; }
        Vector cross(Vector b) { return new Vector(y * b.z - z * b.y, z * b.x - x * b.z, x * b.y - y * b.x); }
        Vector unit() {
            double length = norm();
            if (length < EPSILON) throw invalid("Hình chứa điểm hoặc hướng bị trùng.");
            return scale(1 / length);
        }
    }
}
