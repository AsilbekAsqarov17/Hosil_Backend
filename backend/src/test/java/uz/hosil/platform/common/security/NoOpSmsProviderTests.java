package uz.hosil.platform.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;
import uz.hosil.platform.logistics.service.MockSandboxLeasingPartnerGateway;
import uz.hosil.platform.marketplace.service.MockSandboxPaymentGateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Guards that development-only adapters cannot silently serve production. */
class NoOpSmsProviderTests {

    @Test
    @DisplayName("Production refuses to start without a real OTP delivery provider")
    void productionRequiresOtpDelivery() {
        for (String profile : new String[]{"prod", "production"}) {
            MockEnvironment environment = new MockEnvironment();
            environment.setActiveProfiles(profile);
            assertThrows(IllegalStateException.class, () -> new NoOpSmsProvider(environment));
        }
        assertDoesNotThrow(() -> new NoOpSmsProvider(new MockEnvironment()));
    }

    @Test
    @DisplayName("Sandbox adapters are not registered when their enabled flag is false")
    void sandboxFlagsAreHonoured() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(MockSandboxPaymentGateway.class, MockSandboxLeasingPartnerGateway.class);

        runner.run(context -> assertThat(context)
                .hasSingleBean(MockSandboxPaymentGateway.class)
                .hasSingleBean(MockSandboxLeasingPartnerGateway.class));
        runner.withPropertyValues("hosil.payment.sandbox.enabled=false", "hosil.logistics.leasing.sandbox.enabled=false")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(MockSandboxPaymentGateway.class)
                        .doesNotHaveBean(MockSandboxLeasingPartnerGateway.class));
    }
}
