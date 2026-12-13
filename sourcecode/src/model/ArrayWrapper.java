package model;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Hợp đồng chung cho lớp bọc double[] do thành viên phụ trách mảng triển khai.
 * Các chỉ số bắt đầu từ 0.
 */
public interface ArrayWrapper {
    // Mỗi bước lưu cả mảng. Giới hạn này dành cho chế độ trình diễn.
    int MAX_SIZE = 100;

    int size();

    double get(int index);

    void set(int index, double value);

    void swap(int first, int second);

    /** Trả về bản sao độc lập để lưu một bước trình diễn. */
    double[] toArray();

    static double[] parse(String text) throws InvalidArrayInputException {
        if (text == null || text.trim().isEmpty()) {
            throw new InvalidArrayInputException("Hãy nhập ít nhất một số.");
        }

        String[] tokens = text.trim().split("\\s+", MAX_SIZE + 1);
        checkSize(tokens.length);
        double[] values = new double[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            try {
                values[i] = Double.parseDouble(token);
            } catch (NumberFormatException cause) {
                throw new InvalidArrayInputException("Phần tử thứ " + (i + 1)
                        + " không hợp lệ. Dùng dấu chấm cho phần thập phân.", cause);
            }
            if (!Double.isFinite(values[i])) {
                throw new InvalidArrayInputException("Phần tử thứ " + (i + 1)
                        + " phải là số hữu hạn.");
            }
            // parseDouble còn chấp nhận số hệ 16 và hậu tố kiểu Java như 2f, 3d.
            if (!token.matches("[-+0-9.eE]+")) {
                throw new InvalidArrayInputException("Phần tử thứ " + (i + 1)
                        + " phải viết ở hệ thập phân.");
            }
        }
        return values;
    }

    static double[] random(int size) throws InvalidArrayInputException {
        checkSize(size);
        double[] values = new double[size];
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < size; i++) {
            values[i] = random.nextInt(1, 1001) / 10.0;
        }
        return values;
    }

    static void checkSize(int size) throws InvalidArrayInputException {
        if (size < 1 || size > MAX_SIZE) {
            throw new InvalidArrayInputException(
                    "Số phần tử phải nằm trong khoảng từ 1 đến " + MAX_SIZE + ".");
        }
    }
}
