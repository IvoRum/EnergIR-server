package com.example.energier.server.config;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import org.springframework.web.server.ResponseStatusException;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;

/** Enforces the same bound on declared-length and chunked JSON request bodies. */
@ControllerAdvice
public class JsonBodyLimitAdvice extends RequestBodyAdviceAdapter {
    static final long MAX_BYTES = 1_048_576;

    @Override
    public boolean supports(MethodParameter parameter, Type type,
                            Class<? extends HttpMessageConverter<?>> converter) {
        return true;
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage input, MethodParameter parameter,
                                          Type type, Class<? extends HttpMessageConverter<?>> converter) throws IOException {
        if (input.getHeaders().getContentLength() > MAX_BYTES) throw tooLarge();
        InputStream limited = new FilterInputStream(input.getBody()) {
            private long count;

            @Override
            public int read() throws IOException {
                int value = in.read();
                if (value != -1 && ++count > MAX_BYTES) throw tooLarge();
                return value;
            }

            @Override
            public int read(byte[] bytes, int offset, int length) throws IOException {
                int read = in.read(bytes, offset, (int) Math.min(length, MAX_BYTES - count + 1));
                if (read > 0 && (count += read) > MAX_BYTES) throw tooLarge();
                return read;
            }
        };
        return new HttpInputMessage() {
            public InputStream getBody() { return limited; }
            public HttpHeaders getHeaders() { return input.getHeaders(); }
        };
    }

    private static ResponseStatusException tooLarge() {
        return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Request body exceeds 1 MiB");
    }
}
