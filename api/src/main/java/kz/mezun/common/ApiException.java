package kz.mezun.common;

import java.time.Duration;
import org.springframework.http.HttpStatus;

/** Ожидаемая ошибка. {@code code} попадает в Problem Details, по нему web выбирает текст. */
public class ApiException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final HttpStatus status;
  private final String code;
  private final long retryAfterSeconds;

  private ApiException(HttpStatus status, String code, long retryAfterSeconds) {
    super(code);
    this.status = status;
    this.code = code;
    this.retryAfterSeconds = retryAfterSeconds;
  }

  public static ApiException badRequest(String code) {
    return new ApiException(HttpStatus.BAD_REQUEST, code, 0);
  }

  public static ApiException unauthorized(String code) {
    return new ApiException(HttpStatus.UNAUTHORIZED, code, 0);
  }

  public static ApiException forbidden(String code) {
    return new ApiException(HttpStatus.FORBIDDEN, code, 0);
  }

  /** И для чужих объектов: ответ не раскрывает, что объект существует. */
  public static ApiException notFound() {
    return new ApiException(HttpStatus.NOT_FOUND, "not_found", 0);
  }

  public static ApiException conflict(String code) {
    return new ApiException(HttpStatus.CONFLICT, code, 0);
  }

  public static ApiException tooManyRequests(Duration retryAfter) {
    return new ApiException(
        HttpStatus.TOO_MANY_REQUESTS, "too_many_requests", retryAfter.toSeconds());
  }

  HttpStatus status() {
    return status;
  }

  String code() {
    return code;
  }

  long retryAfterSeconds() {
    return retryAfterSeconds;
  }
}
