package com.ltz.lfp.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ProfanityTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "siktir git", "SİKTİR", "amk ya", "tam bir orospu çocuğu", "ananı sikeyim", "piç kurusu", "göt herif",
            "siiiiktir", "s.i.k", "s i k t i r", "5ik", "fuck this", "SHIT team", "you b1tch", "yavşaklar gelmesin"
    })
    void kufurKelimeleriYakalanir(String text) {
        assertThat(Profanity.containedIn(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Akşam ranked için iki oyuncu arıyorum", "klasik mod oynarız", "sık sık giriyorum", "SIK SIK OYNARIM",
            "ışık hızında tepki", "amacımız eğlenmek", "Amina adlı haritayı seviyorum", "pic atarım", "götürürüm seni lobiye",
            "1v1 atalım, saat 21:00", "got good aim", "class ve assassin oynarım", "sikke toplarız"
    })
    void masumMetinYakalanmaz(String text) {
        assertThat(Profanity.containedIn(text)).isFalse();
    }
}
