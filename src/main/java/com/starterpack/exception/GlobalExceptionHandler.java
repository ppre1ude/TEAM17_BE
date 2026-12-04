package com.starterpack.exception;


import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException e) {
        final ErrorCode errorCode = e.getErrorCode();

        log.warn("Business Exception Occurred: {}", errorCode);

        final ErrorResponse errorResponse = ErrorResponse.of(errorCode);

        return new ResponseEntity<>(errorResponse, errorCode.getHttpStatus());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        final ErrorCode errorCode = ErrorCode.INVALID_INPUT_VALUE;

        List<FieldErrorDetail> fieldErrors = e.getBindingResult().getFieldErrors().stream()
                .map(FieldErrorDetail::from)
                .toList();

        log.warn("MethodArgumentNotValidException Occurred: {}", errorCode);

        final ErrorResponse errorResponse = ErrorResponse.of(errorCode, fieldErrors);

        return new ResponseEntity<>(errorResponse, errorCode.getHttpStatus());
    }

    /** 읽을 수 없는 본문, 형식이 맞지 않는 주소 값. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleUnreadableRequest(Exception e) {
        log.warn("Unreadable Request: {}", e.getMessage());

        return new ResponseEntity<>(ErrorResponse.of(ErrorCode.BAD_REQUEST), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(Exception e) {
        // 스프링 MVC 가 던지는 예외(없는 주소 404, 지원하지 않는 메서드 405 등)는 제 상태 코드를 갖고 있다.
        if (e instanceof org.springframework.web.ErrorResponse mvcError
                && mvcError.getStatusCode().is4xxClientError()) {
            log.warn("Request Rejected: {}", e.getMessage());

            final ErrorCode errorCode = switch (mvcError.getStatusCode().value()) {
                case 404 -> ErrorCode.NOT_FOUND;
                case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
                default -> ErrorCode.BAD_REQUEST;
            };

            return new ResponseEntity<>(ErrorResponse.of(errorCode), mvcError.getStatusCode());
        }

        log.error("Unhandled Exception Occurred", e);

        final ErrorResponse errorResponse = ErrorResponse.of(ErrorCode.INTERNAL_SERVER_ERROR);

        return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
