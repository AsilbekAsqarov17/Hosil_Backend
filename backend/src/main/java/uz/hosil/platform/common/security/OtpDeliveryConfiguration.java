package uz.hosil.platform.common.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Registers the no-op OTP adapter when no real one is active.
 * This has to be a bean method: on a scanned component, ConditionalOnMissingBean finds the
 * component's own definition and removes it, leaving the application without any adapter.
 */
@Configuration(proxyBeanMethods = false)
public class OtpDeliveryConfiguration {

    @Bean
    @ConditionalOnMissingBean(OtpDeliveryPort.class)
    public NoOpSmsProvider noOpSmsProvider(Environment environment) {
        return new NoOpSmsProvider(environment);
    }
}
