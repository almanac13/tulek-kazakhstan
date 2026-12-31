package kz.mezun.common;

import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Все ошибки контроллеров уходят как Problem Details, без внутренних подробностей. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  /** Ошибки доступа обрабатывает Spring Security: 401 или 403. */
  @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
  void passToSecurity(RuntimeException e) {
    throw e;
  }

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ProblemDetail> expected(ApiException e) {
    ProblemDetail problem = ProblemDetail.forStatus(e.status());
    problem.setProperty("code", e.code());
    var response = ResponseEntity.status(e.status());
    if (e.retryAfterSeconds() > 0) {
      response.header(HttpHeaders.RETRY_AFTER, Long.toString(e.retryAfterSeconds()));
    }
    return response.body(problem);
  }

  /**
   * Одновременные запросы, которые остановило ограничение базы. Класс 22 это недопустимое значение,
   * например нулевой символ в тексте: ошибка того, кто отправил запрос.
   */
  @ExceptionHandler(DataIntegrityViolationException.class)
  ProblemDetail conflict(DataIntegrityViolationException e) {
    if (e.getMostSpecificCause() instanceof SQLException sql
        && sql.getSQLState() != null
        && sql.getSQLState().startsWith("22")) {
      return ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
    }
    log.warn("Data integrity violation");
    ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
    problem.setProperty("code", "conflict");
    return problem;
  }

  @Override
  protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
      MaxUploadSizeExceededException e, HttpHeaders headers, HttpStatusCode status, WebRequest r) {
    ProblemDetail problem = ProblemDetail.forStatus(status);
    problem.setProperty("code", "photo_too_large");
    return ResponseEntity.status(status).headers(headers).body(problem);
  }

  @ExceptionHandler(Exception.class)
  ProblemDetail unexpected(Exception e) {
    log.error("Unhandled exception", e);
    return ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
  }
}
