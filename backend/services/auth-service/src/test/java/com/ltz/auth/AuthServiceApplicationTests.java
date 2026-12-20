package com.ltz.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.userdetails.UserDetailsService;

import com.ltz.auth.application.port.VerificationCodeMailPort;
import com.ltz.auth.infrastructure.client.MailServiceUnavailableAdapter;

/** Uygulama bağlamının ayağa kalktığını ve güvenlik açısından beklenen bean'leri kurduğunu doğrular. */
class AuthServiceApplicationTests extends IntegrationTestSupport {

    @Autowired
    private ApplicationContext applicationContext;

    /** Spring bağlamı hatasız yüklenir. */
    @Test
    void contextLoads() {
        assertThat(applicationContext).isNotNull();
    }

    /** Spring'in varsayılan bellek içi kullanıcısı ve üretilmiş parolası oluşturulmaz. */
    @Test
    void varsayilanBellekIciKullaniciVeUretilmisParolaOlusturulmaz() {
        assertThat(applicationContext.getBeanNamesForType(UserDetailsService.class)).isEmpty();
    }

    /** Üretim mail adaptörü teslimi açıkça reddeden (fail-closed) adaptördür. */
    @Test
    void uretimMailAdaptoruTeslimiAcikcaReddeder() {
        assertThat(applicationContext.getBean(VerificationCodeMailPort.class))
                .isInstanceOf(MailServiceUnavailableAdapter.class);
    }
}
