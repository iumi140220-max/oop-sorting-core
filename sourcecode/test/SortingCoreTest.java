import algorithm.Sortable;
import algorithm.SortingAlgorithm;
import controller.SortController;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import model.ArrayWrapper;
import model.InvalidArrayInputException;
import model.SortStep;
import model.SortStep.Type;
import model.StepListWrapper;

/** Chạy bằng JDK 8, độc lập với giao diện và mã của các thành viên khác. */
public final class SortingCoreTest {
    public static void main(String[] args) throws Exception {
        inputValidation();
        snapshots();
        algorithmContract();
        manualPlayback();
        automaticPlayback();
        restartDuringPlayback();
        resetDuringPlayback();
        errorRecovery();
        retryAfterAlgorithmFailure();
        stepListenerFailure();
        System.out.println("PASS: input, snapshots, algorithm contract, manual playback, timer, "
                + "restart, reset, input recovery, algorithm retry, listener recovery");
    }

    private static void inputValidation() throws InvalidArrayInputException {
        double[] parsed = ArrayWrapper.parse("  5\t3.14  -2.5\n0  5 ");
        check(Arrays.equals(parsed, new double[] {5, 3.14, -2.5, 0, 5}), "parse");
        for (String bad : new String[] {null, " \t", "1 abc 3", "1,5", "NaN", "Infinity",
                                       "-Infinity", "1e309", "2f", "0x1p4"}) {
            try {
                ArrayWrapper.parse(bad);
                throw new AssertionError("Accepted invalid input: " + bad);
            } catch (InvalidArrayInputException error) {
                if ("1 abc 3".equals(bad)) {
                    check(error.getCause() instanceof NumberFormatException, "parse cause");
                    check(error.getMessage().contains("2"), "invalid token position");
                }
            }
        }

        String[] items = new String[ArrayWrapper.MAX_SIZE];
        Arrays.fill(items, "1");
        String full = String.join(" ", items);
        check(ArrayWrapper.parse(full).length == items.length, "maximum input");
        try {
            ArrayWrapper.parse(full + " 2");
            throw new AssertionError("Accepted oversized input");
        } catch (InvalidArrayInputException expected) {
            check(expected.getMessage().contains(String.valueOf(items.length)), "size message");
        }

        double[] random = ArrayWrapper.random(ArrayWrapper.MAX_SIZE);
        check(random.length == ArrayWrapper.MAX_SIZE, "random length");
        for (double value : random) {
            check(value >= 0.1 && value <= 100, "random value");
        }
    }

    private static void snapshots() {
        double[] values = {3.5, -2};
        int[] indices = {0, 1};
        SortStep step = new SortStep(Type.COMPARE, values, indices);
        values[0] = 10;
        indices[0] = 1;
        step.getValues()[0] = 40;
        step.getIndices()[1] = 0;
        check(Arrays.equals(step.getValues(), new double[] {3.5, -2}), "values copied");
        check(Arrays.equals(step.getIndices(), new int[] {0, 1}), "indices copied");

        StepListWrapper history = new StepListWrapper();
        history.add(step);
        check(history.size() == 1 && history.get(0) == step, "history");
        try {
            new SortStep(Type.WRITE, values, values.length);
            throw new AssertionError("Accepted invalid highlight");
        } catch (IndexOutOfBoundsException expected) {
            check(history.size() == 1, "invalid step changed history");
        }
    }

    private static void algorithmContract() {
        SortingAlgorithm pair = new PairDemo();
        StepListWrapper first = pair.sort(new TestArray(new double[] {3.5, -2}));
        check(first.size() == 4, "step count");
        check(first.get(0).getType() == Type.INITIAL, "initial");
        check(first.get(1).getType() == Type.COMPARE, "compare");
        check(first.get(2).getType() == Type.SWAP, "swap");
        check(first.get(3).getType() == Type.DONE, "done");
        check(Arrays.equals(first.get(0).getValues(), new double[] {3.5, -2}), "before swap");
        check(Arrays.equals(first.get(2).getValues(), new double[] {-2, 3.5}), "after swap");
        check(pair.sort(new TestArray(new double[] {1, 1})).size() == 3, "equal pair");
        check(pair.sort(new TestArray(new double[] {5})).size() == 2, "single value");
        check(first.size() == 4, "independent histories");

        TestArray array = new TestArray(new double[] {3.5, -2, 0, 1.25, 3.5});
        StepListWrapper written = new WriteDemo().sort(array);
        check(written.get(1).getType() == Type.WRITE, "write event");
        check(written.get(1).getValues()[0] == -2, "write recorded after change");
        check(Arrays.equals(array.toArray(), new double[] {-2, 0, 1.25, 3.5, 3.5}), "write");
    }

    private static void manualPlayback() {
        List<Type> events = new ArrayList<>();
        SortController controller = new SortController(TestArray::new,
                step -> events.add(step.getType()), SortingCoreTest::unexpectedError, 60000);
        controller.step();
        controller.resume();
        check(events.isEmpty(), "idle controls");
        controller.startManual(new PairDemo(), "3.5 -2");
        check(controller.getState() == SortController.State.RUNNING, "start");
        controller.step();
        check(controller.getState() == SortController.State.PAUSED, "step pauses");
        for (int i = 0; i < 3; i++) {
            controller.resume();
            controller.resume();
            check(controller.getState() == SortController.State.RUNNING, "resume twice");
            controller.pause();
            controller.pause();
            check(controller.getState() == SortController.State.PAUSED, "pause twice");
        }
        check(events.equals(Arrays.asList(Type.INITIAL, Type.COMPARE)), "controls skipped a step");
        controller.step();
        controller.step();
        controller.step();
        controller.resume();
        check(controller.getState() == SortController.State.FINISHED, "finish");
        check(events.equals(Arrays.asList(Type.INITIAL, Type.COMPARE, Type.SWAP, Type.DONE)),
                "manual order");
        controller.startRandom(new PairDemo(), 1);
        controller.reset();
        controller.step();
        check(controller.getState() == SortController.State.IDLE && events.size() == 5, "reset");
    }

    private static void automaticPlayback() throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        List<Type> events = new ArrayList<>();
        SortController controller = new SortController(TestArray::new, step -> {
            events.add(step.getType());
            if (step.getType() == Type.DONE) {
                done.countDown();
            }
        }, SortingCoreTest::unexpectedError, 30);
        try {
            synchronized (controller) {
                controller.startManual(new PairDemo(), "9 2");
                controller.pause();
            }
            check(!done.await(160, TimeUnit.MILLISECONDS), "timer continued while paused");
            check(controller.getState() == SortController.State.PAUSED && events.size() == 1,
                    "pause keeps current step");
            controller.resume();
            controller.resume();
            check(done.await(3, TimeUnit.SECONDS), "timer timeout");
            check(controller.getState() == SortController.State.FINISHED, "timer finish");
            check(events.equals(Arrays.asList(Type.INITIAL, Type.COMPARE, Type.SWAP, Type.DONE)),
                    "timer order");
        } finally {
            controller.reset();
        }
    }

    private static void restartDuringPlayback() throws InterruptedException {
        BlockingQueue<SortStep> events = new LinkedBlockingQueue<>();
        SortController controller = new SortController(TestArray::new, events::add,
                SortingCoreTest::unexpectedError, 30);
        try {
            // Giữ khóa trong lúc đổi lượt để bộ hẹn giờ không vượt qua điểm kiểm tra.
            synchronized (controller) {
                controller.startManual(new PairDemo(), "9 1");
                controller.step();
                check(events.remove().getType() == Type.INITIAL, "first run initial");
                check(events.remove().getType() == Type.COMPARE, "first run comparison");
                controller.resume();
                check(controller.getState() == SortController.State.RUNNING, "restart while running");
                controller.startManual(new WriteDemo(), "4.5 -2");
            }

            expectStep(events, Type.INITIAL, 4.5, -2);
            expectStep(events, Type.WRITE, -2, -2);
            expectStep(events, Type.WRITE, -2, 4.5);
            expectStep(events, Type.DONE, -2, 4.5);
            check(controller.getState() == SortController.State.FINISHED, "restart finish");
            check(events.poll(150, TimeUnit.MILLISECONDS) == null, "extra step after restart");
        } finally {
            controller.reset();
        }
    }

    private static void expectStep(BlockingQueue<SortStep> events, Type type, double... values)
            throws InterruptedException {
        SortStep step = events.poll(3, TimeUnit.SECONDS);
        check(step != null && step.getType() == type, "expected step: " + type);
        check(Arrays.equals(step.getValues(), values), "unexpected values at " + type);
    }

    private static void resetDuringPlayback() throws InterruptedException {
        BlockingQueue<Type> events = new LinkedBlockingQueue<>();
        SortController controller = new SortController(TestArray::new,
                step -> events.add(step.getType()), SortingCoreTest::unexpectedError, 30);
        try {
            synchronized (controller) {
                controller.startManual(new PairDemo(), "9 2");
                check(events.remove() == Type.INITIAL, "reset initial");
                check(controller.getState() == SortController.State.RUNNING, "reset while running");
                controller.reset();
            }
            controller.resume();
            controller.step();
            check(events.poll(150, TimeUnit.MILLISECONDS) == null, "timer emitted after reset");
            check(controller.getState() == SortController.State.IDLE, "reset stays idle");
        } finally {
            controller.reset();
        }
    }

    private static void errorRecovery() {
        List<String> errors = new ArrayList<>();
        List<Type> events = new ArrayList<>();
        SortController controller = new SortController(TestArray::new,
                step -> events.add(step.getType()), errors::add, 60000);
        Sortable algorithm = new PairDemo();
        controller.startManual(null, "1 2");
        controller.startRandom(algorithm, 0);
        controller.startRandom(algorithm, Integer.MAX_VALUE);
        controller.startManual(algorithm, "1 NaN");
        check(errors.size() == 4 && events.isEmpty(), "invalid requests");
        controller.startManual(algorithm, "1");
        controller.startManual(algorithm, "x");
        controller.resume();
        controller.step();
        check(controller.getState() == SortController.State.IDLE, "error cancels old run");
        check(events.size() == 1 && errors.size() == 5, "stale results");
        controller.startManual(algorithm, "1");
        controller.step();
        check(controller.getState() == SortController.State.FINISHED, "valid retry");
    }

    private static void retryAfterAlgorithmFailure() throws InterruptedException {
        IllegalStateException failure = new IllegalStateException("doSort failed after a write");
        SortingAlgorithm algorithm = new SortingAlgorithm() {
            private boolean firstRun = true;

            @Override
            protected void doSort() {
                if (firstRun) {
                    firstRun = false;
                    write(0, -100);
                    throw failure;
                }
                if (compare(0, 1) > 0) {
                    swap(0, 1);
                }
            }
        };
        BlockingQueue<SortStep> events = new LinkedBlockingQueue<>();
        SortController controller = new SortController(TestArray::new, events::add,
                SortingCoreTest::unexpectedError, 60000);
        try {
            controller.startManual(algorithm, "3 8");
            throw new AssertionError("algorithm failure was swallowed");
        } catch (IllegalStateException error) {
            check(error == failure, "original algorithm failure");
        }
        check(controller.getState() == SortController.State.IDLE, "idle after algorithm failure");
        check(events.isEmpty(), "partial history emitted");

        controller.startManual(algorithm, "7 -1");
        controller.step();
        controller.step();
        controller.step();
        check(controller.getState() == SortController.State.FINISHED, "same algorithm can retry");
        expectStep(events, Type.INITIAL, 7, -1);
        expectStep(events, Type.COMPARE, 7, -1);
        expectStep(events, Type.SWAP, -1, 7);
        expectStep(events, Type.DONE, -1, 7);
        check(events.isEmpty(), "extra step after retry");
    }

    private static void stepListenerFailure() throws InterruptedException {
        RuntimeException failure = new RuntimeException("onStep failed during playback");
        BlockingQueue<Throwable> failures = new LinkedBlockingQueue<>();
        BlockingQueue<Type> events = new LinkedBlockingQueue<>();
        SortController controller = new SortController(TestArray::new, step -> {
            if (step.getType() == Type.COMPARE) {
                // Chỉ bắt lỗi trên luồng Timer của lượt thử này.
                Thread.currentThread().setUncaughtExceptionHandler(
                        (thread, error) -> failures.add(error));
                throw failure;
            }
            events.add(step.getType());
        }, SortingCoreTest::unexpectedError, 30);
        try {
            controller.startManual(new PairDemo(), "2 1");
            check(events.remove() == Type.INITIAL, "listener initial");
            check(failures.poll(3, TimeUnit.SECONDS) == failure, "original listener failure");
            check(controller.getState() == SortController.State.IDLE, "idle after listener failure");
            check(events.poll(150, TimeUnit.MILLISECONDS) == null, "step after listener failure");

            controller.startManual(new PairDemo(), "8");
            check(events.remove() == Type.INITIAL, "listener retry initial");
            check(events.poll(3, TimeUnit.SECONDS) == Type.DONE, "listener retry done");
            check(controller.getState() == SortController.State.FINISHED, "listener recovered");
        } finally {
            controller.reset();
        }
    }

    private static void unexpectedError(String message) {
        throw new AssertionError(message);
    }

    private static void check(boolean passed, String name) {
        if (!passed) {
            throw new AssertionError(name);
        }
    }

    /** Chỉ dùng hai phần tử để kiểm tra cách lớp con gọi các thao tác chung. */
    private static final class PairDemo extends SortingAlgorithm {
        @Override
        protected void doSort() {
            if (size() == 2 && compare(0, 1) > 0) {
                swap(0, 1);
            }
        }
    }

    /** Dùng kết quả tham chiếu để kiểm tra từng lần ghi vào mảng. */
    private static final class WriteDemo extends SortingAlgorithm {
        @Override
        protected void doSort() {
            double[] expected = new double[size()];
            for (int i = 0; i < size(); i++) {
                expected[i] = get(i);
            }
            Arrays.sort(expected);
            for (int i = 0; i < size(); i++) {
                write(i, expected[i]);
            }
        }
    }

    /** Đối tượng thử thay cho lớp bọc mảng của nhóm. */
    private static final class TestArray implements ArrayWrapper {
        private final double[] data;

        TestArray(double[] data) {
            this.data = data;
        }

        @Override
        public int size() {
            return data.length;
        }

        @Override
        public double get(int index) {
            return data[index];
        }

        @Override
        public void set(int index, double value) {
            data[index] = value;
        }

        @Override
        public void swap(int first, int second) {
            double temp = data[first];
            data[first] = data[second];
            data[second] = temp;
        }

        @Override
        public double[] toArray() {
            return data.clone();
        }
    }
}
