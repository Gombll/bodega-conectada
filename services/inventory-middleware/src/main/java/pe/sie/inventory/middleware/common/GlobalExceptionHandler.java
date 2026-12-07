package pe.sie.inventory.middleware.common;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        pd.setProperty("code", "VALIDATION_ERROR");
        return pd;
    }

    /** pos-api respondió con error (4xx de validación, etc.): se propaga el estado. */
    @ExceptionHandler(RestClientResponseException.class)
    ProblemDetail upstream(RestClientResponseException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == null || status.is5xxServerError()) status = HttpStatus.BAD_GATEWAY;
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, "pos-api rechazó la solicitud");
        pd.setProperty("code", "UPSTREAM_ERROR");
        pd.setProperty("upstreamStatus", ex.getStatusCode().value());
        return pd;
    }

    @ExceptionHandler(ResourceAccessException.class)
    ProblemDetail unavailable(ResourceAccessException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "pos-api no disponible; reintente con el mismo externalOrderId");
        pd.setProperty("code", "UPSTREAM_UNAVAILABLE");
        return pd;
    }
}
