package controller;

import algorithm.Sortable;
import java.util.Objects;
import java.util.Timer;
import java.util.TimerTask;
import java.util.function.Consumer;
import java.util.function.Function;
import model.ArrayWrapper;
import model.InvalidArrayInputException;
import model.SortStep;
import model.StepListWrapper;

/**
 * Điều khiển phát lại bằng Java thuần. Bước tự động được gửi trên luồng Timer.
 * Hàm nhận bước nên trả về ngay, chuyển việc vẽ cho luồng giao diện khi cần.
 */
public final class SortController {
    public enum State {
        IDLE, RUNNING, PAUSED, FINISHED
    }

    private final Function<double[], ArrayWrapper> wrap;
    private final Consumer<SortStep> onStep;
    private final Consumer<String> onError;
    private final int delayMillis;

    private StepListWrapper steps;
    private int currentIndex;
    private State state = State.IDLE;
    private Timer timer;

    public SortController(Function<double[], ArrayWrapper> wrap, Consumer<SortStep> onStep,
                          Consumer<String> onError, int delayMillis) {
        this.wrap = Objects.requireNonNull(wrap, "wrap");
        this.onStep = Objects.requireNonNull(onStep, "onStep");
        this.onError = Objects.requireNonNull(onError, "onError");
        if (delayMillis <= 0) {
            throw new IllegalArgumentException("Thời gian giữa hai bước phải lớn hơn 0 ms.");
        }
        this.delayMillis = delayMillis;
    }

    public synchronized State getState() {
        return state;
    }

    public synchronized void startManual(Sortable algorithm, String text) {
        reset();
        try {
            start(algorithm, ArrayWrapper.parse(text));
        } catch (InvalidArrayInputException error) {
            onError.accept(error.getMessage());
        }
    }

    public synchronized void startRandom(Sortable algorithm, int size) {
        reset();
        try {
            start(algorithm, ArrayWrapper.random(size));
        } catch (InvalidArrayInputException error) {
            onError.accept(error.getMessage());
        }
    }

    private void start(Sortable algorithm, double[] values) {
        if (algorithm == null) {
            onError.accept("Hãy chọn thuật toán sắp xếp.");
            return;
        }
        StepListWrapper result = algorithm.sort(wrap.apply(values));
        if (result.size() == 0) {
            throw new IllegalStateException("Thuật toán phải trả về các bước trình diễn.");
        }
        steps = result;
        state = State.RUNNING;
        emitCurrentStep();
        if (state == State.RUNNING && timer == null) {
            startTimer();
        }
    }

    public synchronized void pause() {
        if (state == State.RUNNING) {
            stopTimer();
            state = State.PAUSED;
        }
    }

    public synchronized void resume() {
        if (state == State.PAUSED) {
            state = State.RUNNING;
            startTimer();
        }
    }

    /** Tiến đúng một bước. Nếu đang chạy tự động thì dừng ở bước mới. */
    public synchronized void step() {
        pause();
        if (state == State.PAUSED) {
            currentIndex++;
            emitCurrentStep();
        }
    }

    public synchronized void reset() {
        stopTimer();
        steps = null;
        currentIndex = 0;
        state = State.IDLE;
    }

    private void startTimer() {
        Timer source = new Timer("sort-playback", true);
        timer = source;
        source.schedule(new TimerTask() {
            @Override
            public void run() {
                tick(source);
            }
        }, delayMillis, delayMillis);
    }

    private synchronized void tick(Timer source) {
        // Một tác vụ của lần chạy cũ có thể đang chờ khóa khi người dùng bấm chạy lại.
        if (timer == source) {
            currentIndex++;
            emitCurrentStep();
        }
    }

    private void emitCurrentStep() {
        if (currentIndex == steps.size() - 1) {
            stopTimer();
            state = State.FINISHED;
        }
        try {
            onStep.accept(steps.get(currentIndex));
        } catch (RuntimeException error) {
            reset();
            throw error;
        }
    }

    private void stopTimer() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }
}
