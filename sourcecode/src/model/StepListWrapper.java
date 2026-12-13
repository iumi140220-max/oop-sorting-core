package model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Danh sách theo thứ tự ghi nhận của một lần sắp xếp. */
public final class StepListWrapper {
    private final List<SortStep> steps = new ArrayList<>();

    public void add(SortStep step) {
        steps.add(Objects.requireNonNull(step, "step"));
    }

    public SortStep get(int index) {
        return steps.get(index);
    }

    public int size() {
        return steps.size();
    }
}
