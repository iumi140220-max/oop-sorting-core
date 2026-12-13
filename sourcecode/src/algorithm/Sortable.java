package algorithm;

import model.ArrayWrapper;
import model.StepListWrapper;

public interface Sortable {
    /** Sắp xếp trực tiếp trên mảng được truyền vào và trả về các bước theo thứ tự. */
    StepListWrapper sort(ArrayWrapper array);
}
