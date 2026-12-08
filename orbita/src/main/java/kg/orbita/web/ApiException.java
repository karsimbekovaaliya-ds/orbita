package kg.orbita.web;

import org.springframework.http.HttpStatus;

/** Ошибка бизнес-логики с HTTP-статусом. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }
}
