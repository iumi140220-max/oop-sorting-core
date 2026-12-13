package algorithm;

import java.util.Objects;
import model.ArrayWrapper;
import model.SortStep;
import model.StepListWrapper;

public abstract class SortingAlgorithm implements Sortable {
    private ArrayWrapper array;
    private StepListWrapper steps;

    @Override
    public final synchronized StepListWrapper sort(ArrayWrapper input) {
        if (array != null) {
            throw new IllegalStateException("Hãy gọi hàm đệ quy riêng bên trong doSort().");
        }
        array = Objects.requireNonNull(input, "input");
        steps = new StepListWrapper();
        try {
            recordStep(SortStep.Type.INITIAL);
            doSort();
            recordStep(SortStep.Type.DONE);
            return steps;
        } finally {
            // Lần chạy kế tiếp có danh sách riêng, kể cả khi thuật toán gặp lỗi.
            array = null;
            steps = null;
        }
    }

    /** Mỗi lớp con chỉ cần triển khai thuật toán sắp xếp tăng dần ở đây. */
    protected abstract void doSort();

    protected final int size() {
        return array.size();
    }

    protected final double get(int index) {
        return array.get(index);
    }

    protected final int compare(int first, int second) {
        recordStep(SortStep.Type.COMPARE, first, second);
        return Double.compare(get(first), get(second));
    }

    protected final void swap(int first, int second) {
        array.swap(first, second);
        recordStep(SortStep.Type.SWAP, first, second);
    }

    protected final void write(int index, double value) {
        array.set(index, value);
        recordStep(SortStep.Type.WRITE, index);
    }

    /** Dùng trực tiếp khi so sánh với giá trị tạm trong Shell Sort hoặc Merge Sort. */
    protected final void recordStep(SortStep.Type type, int... indices) {
        steps.add(new SortStep(type, array.toArray(), indices));
    }
}
