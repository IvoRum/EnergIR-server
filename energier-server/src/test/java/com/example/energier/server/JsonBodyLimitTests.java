package com.example.energier.server;

import com.example.energier.server.config.JsonBodyLimitAdvice;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.web.server.ResponseStatusException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import static org.junit.jupiter.api.Assertions.*;

class JsonBodyLimitTests {
    @Test
    void chunkedBodiesAreLimitedEvenWhenLengthHeaderIsMissing() throws Exception {
        HttpInputMessage input = new HttpInputMessage() {
            public InputStream getBody() { return new ByteArrayInputStream(new byte[1_048_577]); }
            public HttpHeaders getHeaders() { return new HttpHeaders(); }
        };
        var stream = new JsonBodyLimitAdvice().beforeBodyRead(input, null, null, null).getBody();
        assertEquals(413, assertThrows(ResponseStatusException.class, stream::readAllBytes).getStatusCode().value());
    }

    @Test
    void normalBodiesRemainReadable() throws Exception {
        HttpInputMessage input = new HttpInputMessage() {
            public InputStream getBody() { return new ByteArrayInputStream("{}".getBytes()); }
            public HttpHeaders getHeaders() { return new HttpHeaders(); }
        };
        assertEquals("{}", new String(new JsonBodyLimitAdvice().beforeBodyRead(input, null, null, null).getBody().readAllBytes()));
    }
}
