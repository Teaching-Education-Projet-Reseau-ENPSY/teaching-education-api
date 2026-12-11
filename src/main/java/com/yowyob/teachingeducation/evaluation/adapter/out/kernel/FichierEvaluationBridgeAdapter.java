package com.yowyob.teachingeducation.evaluation.adapter.out.kernel;

import com.yowyob.teachingeducation.evaluation.application.port.out.FichierEvaluationPort;
import com.yowyob.teachingeducation.kernel.FileKernelClient;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase.RattacherFichierCommande;
import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.plateforme.domain.LienSigne;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Archivage des bulletins dans le core FILE.
 *
 * <p>La façade M9 ne sait que rattacher un fichier déjà présent dans FILE ; elle n'a pas de dépôt d'un
 * document produit par l'API. Le PDF est donc envoyé ici au core FILE ({@code POST /api/files}, champ
 * multipart {@code file}, réponse enveloppée dans {@code data}), puis enregistré par la façade
 * ({@code rattacher}) ; la lecture passe par {@code ouvrirApresControle}. À remplacer par un dépôt M9
 * dès qu'il existera.
 */
@Component
class FichierEvaluationBridgeAdapter implements FichierEvaluationPort {

    private static final String TYPE_PDF = "application/pdf";
    private static final Duration DUREE_LIEN = Duration.ofMinutes(5);

    private final FileKernelClient kernel;
    private final GererFichiersUseCase fichiers;
    private final ContexteRequete contexte;

    FichierEvaluationBridgeAdapter(FileKernelClient kernel, GererFichiersUseCase fichiers, ContexteRequete contexte) {
        this.kernel = kernel;
        this.fichiers = fichiers;
        this.contexte = contexte;
    }

    @Override
    public Mono<UUID> enregistrerBulletinPdf(UUID institutionId, String generePar, String nomFichier, byte[] contenu) {
        MultipartBodyBuilder corps = new MultipartBodyBuilder();
        corps.part("file", new ByteArrayResource(contenu)).filename(nomFichier)
                .contentType(MediaType.APPLICATION_PDF);
        return contexte.appelKernel()
                .flatMap(appel -> kernel.post("", corps.build(), Map.class, appel))
                .map(FichierEvaluationBridgeAdapter::identifiantDepuis)
                .flatMap(kernelFileId -> fichiers.rattacher(new RattacherFichierCommande(
                        kernelFileId, UsageFichier.RESSOURCE_CAMPUS, nomFichier, TYPE_PDF, contenu.length)))
                .map(Fichier::id);
    }

    @Override
    public Mono<LienBulletin> ouvrirBulletin(UUID fichierId, UUID institutionId) {
        return fichiers.ouvrirApresControle(fichierId, institutionId, DUREE_LIEN)
                .map((LienSigne lien) -> new LienBulletin(lien.url(), lien.expireLe()));
    }

    /** Réponse du core FILE : {@code {success, data: {id, ...}, errorCode}}. */
    static String identifiantDepuis(Map<?, ?> reponse) {
        if (Boolean.FALSE.equals(reponse.get("success"))) {
            throw new IllegalStateException("Le core FILE a refusé le bulletin : " + reponse.get("errorCode"));
        }
        Map<?, ?> donnees = reponse.get("data") instanceof Map<?, ?> data ? data : reponse;
        Object id = donnees.get("id");
        if (id == null || String.valueOf(id).isBlank()) {
            throw new IllegalStateException("Le core FILE n'a pas renvoyé d'identifiant de fichier.");
        }
        return String.valueOf(id);
    }
}
