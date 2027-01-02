package com.example.energier.server.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Decodes opaque ids in path/query variables while keeping legacy numeric requests working. */
@Configuration
public class PublicIdConverters implements WebMvcConfigurer {

    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(new Converter<String, Integer>() {
            @Override
            public Integer convert(String source) {
                long id = PublicIdCodec.require().decode(source);
                if (id > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid identifier");
                return (int) id;
            }
        });
        registry.addConverter(new Converter<String, Long>() {
            @Override
            public Long convert(String source) {
                return PublicIdCodec.require().decode(source);
            }
        });
    }
}
