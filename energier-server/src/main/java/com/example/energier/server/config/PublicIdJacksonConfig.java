package com.example.energier.server.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.BeanPropertyWriter;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.List;

/** Applies opaque serialization to every response property named id or *Id. */
@Configuration
public class PublicIdJacksonConfig {

    @Bean
    Jackson2ObjectMapperBuilderCustomizer publicIdJacksonCustomizer(PublicIdCodec codec) {
        return builder -> {
            SimpleModule module = new SimpleModule("public-id-writer");
            module.setSerializerModifier(new BeanSerializerModifier() {
                @Override
                public List<BeanPropertyWriter> changeProperties(
                        SerializationConfig config, BeanDescription beanDesc, List<BeanPropertyWriter> properties) {
                    for (int i = 0; i < properties.size(); i++) {
                        BeanPropertyWriter property = properties.get(i);
                        if (isIdProperty(property.getName(), property.getType().getRawClass())) {
                            // A single opaque namespace lets clients compare a token from
                            // one DTO (e.g. group.id) with a foreign key in another.
                            properties.set(i, new OpaqueIdWriter(property, codec, "entity-id"));
                        }
                    }
                    return properties;
                }
            });
            builder.modulesToInstall(module);
        };
    }

    private static boolean isIdProperty(String name, Class<?> rawType) {
        // edgeMeterId is the Modbus address, not a database primary/foreign key.
        return ("id".equals(name) || name.length() > 2 && name.endsWith("Id"))
                && !"edgeMeterId".equals(name)
                && (rawType == Integer.class || rawType == int.class
                || rawType == Long.class || rawType == long.class);
    }

    private static final class OpaqueIdWriter extends BeanPropertyWriter {
        private final PublicIdCodec codec;
        private final String context;

        private OpaqueIdWriter(BeanPropertyWriter base, PublicIdCodec codec, String context) {
            super(base);
            this.codec = codec;
            this.context = context;
        }

        @Override
        public void serializeAsField(Object bean, JsonGenerator gen, SerializerProvider prov) throws Exception {
            Object value = get(bean);
            if (value instanceof Number number && number.longValue() > 0) {
                gen.writeStringField(getName(), codec.encode(context, number.longValue()));
            } else {
                super.serializeAsField(bean, gen, prov);
            }
        }
    }
}
