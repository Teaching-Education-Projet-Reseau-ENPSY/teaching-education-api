package com.yowyob.teachingeducation.shared.isolation;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Garde-fou RNF-06 : toute table appartient à une institution (champ {@code institutionId}), sauf
 * déclaration explicite {@link PorteeGlobale}. Un module qui ajoute une entité sans institution
 * fait échouer ce test, donc la CI.
 */
class IsolationDesEntitesTest {

    @Test
    void chaqueEntiteEstRattacheeAUneInstitutionOuDeclareeGlobale() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(
                    org.springframework.beans.factory.annotation.AnnotatedBeanDefinition definition) {
                return true;
            }
        };
        scanner.addIncludeFilter(new AnnotationTypeFilter(Table.class));

        List<String> fautives = new ArrayList<>();
        int verifiees = 0;
        for (BeanDefinition definition : scanner.findCandidateComponents("com.yowyob.teachingeducation")) {
            Class<?> entite = Class.forName(definition.getBeanClassName());
            verifiees++;
            boolean globale = entite.isAnnotationPresent(PorteeGlobale.class);
            boolean rattachee = Arrays.stream(entite.getDeclaredFields()).map(Field::getName)
                    .anyMatch("institutionId"::equals);
            if (!globale && !rattachee) {
                fautives.add(entite.getName());
            }
        }

        assertThat(verifiees).as("entités trouvées").isPositive();
        assertThat(fautives)
                .as("Entités sans institutionId ni @PorteeGlobale (voir docs/CONVENTIONS.md, isolation)")
                .isEmpty();
    }
}
