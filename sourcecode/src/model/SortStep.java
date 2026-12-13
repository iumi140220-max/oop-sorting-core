package model;

import java.util.Objects;

/** Ảnh chụp mảng và các vị trí cần đánh dấu ở một thời điểm. */
public final class SortStep {
    public enum Type {
        INITIAL, COMPARE, SWAP, WRITE, DONE
    }

    private final Type type;
    private final double[] values;
    private final int[] indices;

    public SortStep(Type type, double[] values, int... indices) {
        this.type = Objects.requireNonNull(type, "type");
        this.values = values.clone();
        this.indices = indices.clone();
        for (int index : this.indices) {
            if (index < 0 || index >= this.values.length) {
                throw new IndexOutOfBoundsException("Chỉ số cần đánh dấu ngoài mảng: " + index);
            }
        }
    }

    public Type getType() {
        return type;
    }

    public double[] getValues() {
        return values.clone();
    }

    public int[] getIndices() {
        return indices.clone();
    }
}
