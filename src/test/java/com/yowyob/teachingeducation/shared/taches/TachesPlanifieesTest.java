package com.yowyob.teachingeducation.shared.taches;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Avec la configuration réelle ({@code application.yml}), une tâche planifiée lente (appel au Kernel
 * qui ne répond pas) ne doit pas retarder les autres, en particulier le relais des événements.
 */
class TachesPlanifieesTest {

    @Test
    void uneTacheLenteNeBloquePasLesAutres() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(TaskSchedulingAutoConfiguration.class))
                .withUserConfiguration(DeuxTaches.class)
                .run(contexte -> {
                    DeuxTaches taches = contexte.getBean(DeuxTaches.class);
                    try {
                        assertThat(taches.lenteDemarree.await(5, TimeUnit.SECONDS)).isTrue();
                        assertThat(taches.rapideExecutee.await(5, TimeUnit.SECONDS))
                                .as("la tâche rapide s'exécute pendant que la tâche lente attend")
                                .isTrue();
                    } finally {
                        taches.finLente.countDown();
                    }
                });
    }

    @Configuration
    @EnableScheduling
    static class DeuxTaches {
        final CountDownLatch lenteDemarree = new CountDownLatch(1);
        final CountDownLatch finLente = new CountDownLatch(1);
        final CountDownLatch rapideExecutee = new CountDownLatch(1);

        @Scheduled(fixedDelay = 60_000)
        void lente() throws InterruptedException {
            lenteDemarree.countDown();
            finLente.await(30, TimeUnit.SECONDS);
        }

        /** Démarre après la tâche lente. */
        @Scheduled(fixedDelay = 100, initialDelay = 500)
        void rapide() {
            rapideExecutee.countDown();
        }
    }
}
