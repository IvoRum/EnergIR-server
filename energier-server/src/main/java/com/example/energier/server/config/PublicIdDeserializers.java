package com.example.energier.server.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;

/** Request-side counterpart for opaque ids in JSON payloads. */
public final class PublicIdDeserializers {
    private PublicIdDeserializers() {}

    public static class IntId extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_NUMBER_INT) {
                long value = parser.getLongValue();
                if (value <= 0 || value > Integer.MAX_VALUE) throw invalid(context);
                return (int) value;
            }
            if (token == JsonToken.VALUE_STRING) {
                long value = PublicIdCodec.require().decode(parser.getText());
                if (value > Integer.MAX_VALUE) throw invalid(context);
                return (int) value;
            }
            throw invalid(context);
        }

        private static IllegalArgumentException invalid(DeserializationContext context) {
            return new IllegalArgumentException("Invalid identifier", context.getParser().getCurrentLocation().getSourceRef() instanceof Exception e ? e : null);
        }
    }

    public static class LongId extends JsonDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_NUMBER_INT) {
                long value = parser.getLongValue();
                if (value <= 0) throw new IllegalArgumentException("Invalid identifier");
                return value;
            }
            if (token == JsonToken.VALUE_STRING) return PublicIdCodec.require().decode(parser.getText());
            throw new IllegalArgumentException("Invalid identifier");
        }
    }
}
