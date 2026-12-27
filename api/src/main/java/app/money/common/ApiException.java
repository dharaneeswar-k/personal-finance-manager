package app.money.common;

import org.springframework.http.HttpStatus;

/** An error with plain words he can read. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static ApiException notFound(String what) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "This " + what + " no longer exists. Go back and refresh.");
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
