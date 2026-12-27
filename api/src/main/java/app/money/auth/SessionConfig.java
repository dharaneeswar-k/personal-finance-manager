package app.money.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.core.serializer.support.DeserializingConverter;
import org.springframework.core.serializer.support.SerializationFailedException;
import org.springframework.core.serializer.support.SerializingConverter;

@Configuration
class SessionConfig {
    private static final Logger log = LoggerFactory.getLogger(SessionConfig.class);

    /** After a library update an old saved login may not be readable. Then he logs in again, instead of seeing errors. */
    @Bean
    @Qualifier("springSessionConversionService")
    ConversionService springSessionConversionService() {
        var service = new GenericConversionService();
        var read = new DeserializingConverter(SessionConfig.class.getClassLoader());
        service.addConverter(Object.class, byte[].class, new SerializingConverter());
        service.addConverter(byte[].class, Object.class, bytes -> {
            try {
                return read.convert(bytes);
            } catch (SerializationFailedException e) {
                log.warn("An old login could not be read. It has to log in again.");
                return null;
            }
        });
        return service;
    }
}
