package model;

public class InvalidArrayInputException extends Exception {
    private static final long serialVersionUID = 1L;

    public InvalidArrayInputException(String message) {
        super(message);
    }

    public InvalidArrayInputException(String message, Throwable cause) {
        super(message, cause);
    }
}
