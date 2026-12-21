package com.hrm.payroll.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final HttpServletRequest request = mock(HttpServletRequest.class);

    @Test
    void missingRequiredParameterReturns400() {
        MissingServletRequestParameterException ex =
                new MissingServletRequestParameterException("year", "int");

        ResponseEntity<ErrorResponse> response = handler.handleMissingParameter(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getError()).isEqualTo("MISSING_PARAMETER");
        assertThat(response.getBody().getMessage()).contains("'year'");
    }

    @Test
    void unconvertibleParameterReturns400() throws NoSuchMethodException {
        MethodParameter param = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("dummy", int.class), 0);
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "abc", int.class, "year", param, null);

        ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getError()).isEqualTo("INVALID_PARAMETER");
        assertThat(response.getBody().getMessage()).contains("'year'");
    }

    @Test
    void wrongHttpMethodReturns405NotA500() {
        ResponseEntity<ErrorResponse> response = handler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("POST"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(response.getBody().getError()).isEqualTo("METHOD_NOT_ALLOWED");
        assertThat(response.getBody().getMessage()).contains("'POST'");
    }

    @Test
    void unknownPathReturns404NotA500() {
        ResponseEntity<ErrorResponse> response = handler.handleNoResource(
                new NoResourceFoundException(HttpMethod.GET, "/api/nothing", "api/nothing"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().getError()).isEqualTo("NOT_FOUND");
    }

    @Test
    void unsupportedContentTypeReturns415() {
        ResponseEntity<ErrorResponse> response = handler.handleMediaTypeNotSupported(
                new HttpMediaTypeNotSupportedException("text/plain not supported"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        assertThat(response.getBody().getError()).isEqualTo("UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void anUnexpectedErrorOnAnEventStreamWritesNothing() {
        HttpServletResponse stream = mock(HttpServletResponse.class);
        when(stream.getContentType()).thenReturn("text/event-stream");

        ResponseEntity<ErrorResponse> response =
                handler.handleAll(new IllegalStateException("client went away"), request, stream);

        // A JSON body cannot be written to an event stream, so none is returned.
        assertThat(response).isNull();
    }

    @Test
    void anUnexpectedErrorElsewhereStaysAnInternalServerError() {
        ResponseEntity<ErrorResponse> response = handler.handleAll(
                new IllegalStateException("boom"), request, mock(HttpServletResponse.class));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().getMessage()).isEqualTo("Something went wrong");
    }

    @SuppressWarnings("unused")
    private void dummy(int year) {
    }
}
